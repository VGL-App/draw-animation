package com.vgl.draw.animation.feature.editor.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.io.Closeable
import java.io.IOException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The frames of a video, decoded once from its start, in the order they show (plan T-069). Not thread safe. */
internal interface VideoFrames : Closeable {
    /** How far to turn a frame clockwise to stand upright. */
    val degrees: Int

    /** The time of every frame up to [untilMicros], sorted. Call once, before the first [read]. */
    suspend fun times(untilMicros: Long): List<Long>

    /** The next frame; gives back the one before. Waits a few milliseconds at most. */
    fun read(): VideoStep

    /** The frame just [read], as stored (not turned); a frame much larger than [maxSide] is brought down. */
    fun image(maxSide: Int): Bitmap
}

internal sealed interface VideoStep {
    data class Frame(val timeMicros: Long) : VideoStep

    /** The decoder has nothing ready. */
    data object NotYet : VideoStep

    data object End : VideoStep
}

/** Why a video is left to the slow way. [reason] is ours, never a name or an address: it goes into the log (ADR-0019). */
internal class VideoNotRead(val reason: String) : IOException(reason)

/** [VideoFrames] of the device. Every call may throw [IOException] or any [RuntimeException] of the decoder. */
internal class AndroidVideoFrames private constructor(
    private val extractor: MediaExtractor,
    private val decoder: MediaCodec,
    override val degrees: Int,
) : VideoFrames {
    private val info = MediaCodec.BufferInfo()
    private var held = NONE
    private var inputEnded = false
    private var outputEnded = false

    override suspend fun times(untilMicros: Long): List<Long> {
        val first = extractor.sampleTime
        val times = mutableListOf<Long>()
        // Samples come in decoding order: one shown earlier may follow. The first time may be negative, so the end of
        // the file is told by the track, not by the time.
        while (extractor.sampleTrackIndex >= 0) {
            currentCoroutineContext().ensureActive()
            val time = extractor.sampleTime
            if (time > untilMicros + REORDER_MICROS) break
            times += time
            if (!extractor.advance()) break
        }
        extractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
        if (extractor.sampleTrackIndex < 0 || extractor.sampleTime != first) {
            throw VideoNotRead("no way back to the start")
        }
        return times.sorted()
    }

    override fun read(): VideoStep {
        giveBack()
        if (outputEnded) return VideoStep.End
        feed()
        val index = decoder.dequeueOutputBuffer(info, WAIT_MICROS)
        if (index < 0) return VideoStep.NotYet
        held = index
        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        // The last frame may carry the end flag itself.
        if (info.size == 0) {
            giveBack()
            return if (outputEnded) VideoStep.End else VideoStep.NotYet
        }
        return VideoStep.Frame(info.presentationTimeUs)
    }

    private fun feed() {
        while (!inputEnded) {
            val index = decoder.dequeueInputBuffer(0L)
            if (index < 0) return
            val buffer = decoder.getInputBuffer(index) ?: throw VideoNotRead("no input buffer")
            val size = extractor.readSampleData(buffer, 0)
            if (size < 0) {
                inputEnded = true
                decoder.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
            } else {
                decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                extractor.advance()
            }
        }
    }

    override fun image(maxSide: Int): Bitmap {
        check(held != NONE) { "No frame" }
        val format = decoder.getOutputFormat(held)
        // Again: a file may leave out what only its stream says.
        if (!isPlain(format)) throw VideoNotRead("not a plain video")
        val image = decoder.getOutputImage(held) ?: throw VideoNotRead("no image")
        return image.use {
            if (it.format != ImageFormat.YUV_420_888) throw VideoNotRead("image format ${it.format}")
            val (y, u, v) = it.planes.map { plane -> YuvPlane(plane.buffer, plane.rowStride, plane.pixelStride) }
            YuvImage(y, u, v, it.cropRect, format.number(MediaFormat.KEY_COLOR_STANDARD), isFullRange(format))
                .toBitmap(maxSide)
        }
    }

    private fun isFullRange(format: MediaFormat) =
        format.number(MediaFormat.KEY_COLOR_RANGE) == MediaFormat.COLOR_RANGE_FULL

    private fun giveBack() {
        if (held == NONE) return
        val index = held
        held = NONE
        decoder.releaseOutputBuffer(index, false)
    }

    /** Both are released even when the first one fails. */
    override fun close() {
        try {
            decoder.release()
        } finally {
            extractor.release()
        }
    }

    companion object {
        private const val NONE = -1
        private const val WAIT_MICROS = 10_000L
        private const val REORDER_MICROS = 1_000_000L

        /** Opens the first video track of [uri]. Throws for a file, or a video, that only the slow way can read. */
        fun open(context: Context, uri: Uri): VideoFrames {
            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            var opened = false
            try {
                extractor.setDataSource(context, uri, null)
                val track = (0 until extractor.trackCount).firstOrNull {
                    extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("video/")
                } ?: throw VideoNotRead("no video track")
                val format = extractor.getTrackFormat(track)
                if (!isPlain(format)) throw VideoNotRead("not a plain video")
                extractor.selectTrack(track)
                val degrees = format.number(MediaFormat.KEY_ROTATION) ?: 0
                format.setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                )
                val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME).orEmpty())
                decoder = codec
                codec.configure(format, null, null, 0)
                codec.start()
                return AndroidVideoFrames(extractor, codec, degrees).also { opened = true }
            } finally {
                if (!opened) {
                    try {
                        decoder?.release()
                    } finally {
                        extractor.release()
                    }
                }
            }
        }
    }
}

/**
 * Whether the colours and the shape of a pixel need no more than [YuvImage] does: no HDR, no wide colours, square
 * pixels. What [format] does not say counts as plain; the system writes 0 for a standard the file leaves open.
 */
internal fun isPlain(format: MediaFormat): Boolean {
    val transfer = format.number(MediaFormat.KEY_COLOR_TRANSFER)
    val hdr = transfer == MediaFormat.COLOR_TRANSFER_HLG || transfer == MediaFormat.COLOR_TRANSFER_ST2084
    val known = when (format.number(MediaFormat.KEY_COLOR_STANDARD)) {
        null, 0, MediaFormat.COLOR_STANDARD_BT709,
        MediaFormat.COLOR_STANDARD_BT601_PAL, MediaFormat.COLOR_STANDARD_BT601_NTSC,
        -> true
        else -> false
    }
    return !hdr && known && format.number("sar-width") == format.number("sar-height")
}

private fun MediaFormat.number(key: String): Int? = if (containsKey(key)) getInteger(key) else null
