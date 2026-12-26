package com.vgl.draw.animation.feature.export.encode

import android.media.MediaCodec
import com.vgl.draw.animation.core.logging.AppLogger
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal data class Mp4Spec(val width: Int, val height: Int, val fps: Int, val withSound: Boolean)

/**
 * Encodes images and sound into one MP4 file. Times go up within each of the two; the caller alternates between them,
 * so little waits in memory. [close] never throws and may come at any time.
 */
internal interface Mp4Writer : Closeable {
    suspend fun addImage(ptsMicros: Long, image: Yuv420Image)

    /** Adds [count] samples of [samples], two channels, interleaved. From time 0 on, without gaps. */
    suspend fun addSound(ptsMicros: Long, samples: ShortArray, count: Int)

    /** Encodes what is left and completes the file; the last image lasts until [durationMicros]. */
    suspend fun finish(durationMicros: Long)

    interface Factory {
        /** Throws [VideoSizeNotSupportedException] when the phone cannot encode this video. */
        fun requireSupported(width: Int, height: Int, fps: Int)

        fun open(file: File, spec: Mp4Spec): Mp4Writer
    }
}

internal class MediaCodecMp4Writer(
    video: Encoder,
    sound: Encoder?,
    private val muxer: Muxer,
    private val logger: AppLogger,
    private val nanoTime: () -> Long = System::nanoTime,
) : Mp4Writer {
    /** Encoded samples of a track come [delayMicros] after what they hold. */
    private class Track(val encoder: Encoder, val delayMicros: Long = 0L) {
        var index = NO_TRACK
        var ended = false

        /** Samples that came before every track had its format, copied: their buffers belong to the encoder. */
        val waiting = ArrayDeque<Pair<ByteBuffer, MediaCodec.BufferInfo>>()
    }

    private val videoTrack = Track(video)
    private val soundTrack = sound?.let { Track(it, delayMicros = microsAt(ENCODER_DELAY_SAMPLES)) }
    private val tracks = listOfNotNull(videoTrack, soundTrack)
    private var started = false

    /** Samples of sound put in; counted, because times are rounded. */
    private var soundEnd = 0L

    /** Known once everything is in; what the encoder gives after it is only the silence put in to push it. */
    private var endMicros = Long.MAX_VALUE

    override suspend fun addImage(ptsMicros: Long, image: Yuv420Image) =
        offer { videoTrack.encoder.offerImage(ptsMicros) { planes -> image.copyTo(planes) } }

    override suspend fun addSound(ptsMicros: Long, samples: ShortArray, count: Int) {
        val encoder = checkNotNull(soundTrack) { "Opened without sound" }.encoder
        offer { encoder.offerPcm(ptsMicros, samples, count) }
        soundEnd += count
    }

    override suspend fun finish(durationMicros: Long) {
        endMicros = durationMicros
        if (soundTrack != null) {
            // Pushes the end of the sound out of the encoder: it gives back only whole frames, late by its delay.
            val silence = ShortArray(SoundMixer.BLOCK_SAMPLES * CHANNELS)
            repeat(SILENT_BLOCKS) { addSound(microsAt(soundEnd), silence, SoundMixer.BLOCK_SAMPLES) }
        }
        offer { videoTrack.encoder.offerEnd(durationMicros) }
        // After the silence: some encoders give a last sample at this very time, and times must not go back.
        if (soundTrack != null) offer { soundTrack.encoder.offerEnd(microsAt(soundEnd)) }
        untilDone("Encoder did not finish") {
            drainAll(WAIT_MICROS) to tracks.all { it.ended }
        }
        if (!started) throw IOException("Nothing was encoded")
        // An empty last sample gives the image before it its length; where it is ignored, that image lasts as long as
        // the one before it, which is the same.
        val end = MediaCodec.BufferInfo().apply {
            set(0, 0, durationMicros, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        }
        muxer.write(videoTrack.index, ByteBuffer.allocateDirect(0), end)
        muxer.stop()
    }

    override fun close() {
        for (part in tracks.map { it.encoder } + muxer) {
            runCatching {
                part.close()
            }.onFailure { logger.warn(TAG, "Encoder not closed: ${it.javaClass.simpleName}") }
        }
    }

    /** Repeats [offer] until the encoder takes it. Drains both encoders in between: either may wait for the other. */
    private suspend fun offer(offer: () -> Boolean) {
        // Makes room first: an encoder that is full keeps its caller waiting before it refuses.
        drainAll(waitMicros = 0L)
        untilDone("Encoder takes nothing") {
            if (offer()) true to true else drainAll(waitMicros = 0L) to false
        }
    }

    /** Repeats [step], which returns (progress, done). Without progress for [STUCK_NANOS], throws. */
    private suspend fun untilDone(stuck: String, step: () -> Pair<Boolean, Boolean>) {
        var lastProgress = nanoTime()
        while (true) {
            currentCoroutineContext().ensureActive()
            val (progress, done) = step()
            if (done) return
            if (progress) {
                lastProgress = nanoTime()
            } else if (nanoTime() - lastProgress >= STUCK_NANOS) {
                throw IOException(stuck)
            }
        }
    }

    private fun drainAll(waitMicros: Long): Boolean {
        var progress = false
        for (track in tracks) if (drain(track, waitMicros)) progress = true
        return progress
    }

    /** Takes everything [track] has ready; true when there was something. */
    private fun drain(track: Track, waitMicros: Long): Boolean {
        var progress = false
        while (!track.ended) {
            when (val output = track.encoder.poll(waitMicros) ?: return progress) {
                is EncoderOutput.Format -> addTrack(track, output)
                is EncoderOutput.Sample -> addSample(track, output)
            }
            progress = true
        }
        return progress
    }

    private fun addTrack(track: Track, output: EncoderOutput.Format) {
        if (track.index != NO_TRACK) return
        track.index = muxer.addTrack(output.format)
        if (tracks.any { it.index == NO_TRACK }) return
        muxer.start()
        started = true
        for (each in tracks) {
            for ((data, info) in each.waiting) muxer.write(each.index, data, info)
            each.waiting.clear()
        }
    }

    private fun addSample(track: Track, output: EncoderOutput.Sample) {
        val info = output.info
        // The first samples hold only the encoder's delay. MediaMuxer does not write it into the file, so players would
        // play the sound that much late.
        val pts = info.presentationTimeUs - track.delayMicros
        val isDelay = pts < -track.delayMicros / 4
        // Already in the format of the track.
        val isConfig = info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0
        // Times are rounded down, so a sample that starts at the end may say one microsecond less.
        val isAfterEnd = track === soundTrack && pts >= endMicros - 1
        if (info.size > 0 && !isConfig && !isDelay && !isAfterEnd) {
            val timed = MediaCodec.BufferInfo()
            timed.set(info.offset, info.size, pts.coerceAtLeast(0L), info.flags)
            if (started) muxer.write(track.index, output.data, timed) else track.waiting += copy(output.data, timed)
        }
        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) track.ended = true
    }

    private fun copy(data: ByteBuffer, info: MediaCodec.BufferInfo): Pair<ByteBuffer, MediaCodec.BufferInfo> {
        val copied = ByteBuffer.allocateDirect(info.size)
        copied.put(data.duplicate())
        copied.flip()
        val copiedInfo = MediaCodec.BufferInfo()
        copiedInfo.set(0, info.size, info.presentationTimeUs, info.flags)
        return copied to copiedInfo
    }

    /** Writes with the encoders of the phone. */
    class Factory(private val logger: AppLogger) : Mp4Writer.Factory {
        override fun requireSupported(width: Int, height: Int, fps: Int) =
            AndroidEncoder.requireVideo(width, height, fps)

        override fun open(file: File, spec: Mp4Spec): Mp4Writer {
            val opened = mutableListOf<Closeable>()
            try {
                val video = AndroidEncoder.video(spec.width, spec.height, spec.fps).also { opened += it }
                val sound = if (spec.withSound) AndroidEncoder.sound().also { opened += it } else null
                return MediaCodecMp4Writer(video, sound, AndroidMuxer.open(file), logger)
            } catch (e: Throwable) {
                opened.forEach { runCatching { it.close() } }
                throw e
            }
        }
    }

    private companion object {
        const val TAG = "Export"
        const val NO_TRACK = -1

        /** The AAC encoder of Android gives the first sample put in after two frames of its own. */
        const val ENCODER_DELAY_SAMPLES = 2L * SoundMixer.BLOCK_SAMPLES

        /** The delay, and the rest of a block cut short by the end of the project. */
        const val SILENT_BLOCKS = 3
    }
}
