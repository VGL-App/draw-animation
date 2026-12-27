package com.vgl.draw.animation.feature.export.encode

import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.nio.BufferOverflowException
import java.nio.BufferUnderflowException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.coroutines.cancellation.CancellationException

/** This phone has no H.264 encoder for the chosen size. */
class VideoSizeNotSupportedException(val width: Int, val height: Int) :
    IOException("No H.264 encoder for ${width}x$height")

/** What an [Encoder] gives back. */
internal sealed interface EncoderOutput {
    /** The format of the track, before its first sample. */
    class Format(val format: MediaFormat) : EncoderOutput

    /** An encoded sample. [data] is valid only until the next [Encoder.poll]. */
    class Sample(val data: ByteBuffer, val info: MediaCodec.BufferInfo) : EncoderOutput
}

/** A video or sound encoder. Calls never wait longer than about 10 ms. Errors of Android come as [IOException]. */
internal interface Encoder : Closeable {
    /** Has [fill] write an image into the encoder; false when it has no room yet, and [fill] was not called. */
    fun offerImage(ptsMicros: Long, fill: (YuvPlanes) -> Unit): Boolean

    /** Gives [count] samples of [samples] (two channels, interleaved); false when there is no room yet. */
    fun offerPcm(ptsMicros: Long, samples: ShortArray, count: Int): Boolean

    /** Says that nothing more comes; false when there is no room yet. */
    fun offerEnd(ptsMicros: Long): Boolean

    /** The next output, waiting for it at most [waitMicros]; null when there is none yet. */
    fun poll(waitMicros: Long): EncoderOutput?
}

/** Puts encoded samples into one file. Errors of Android come as [IOException], except from [close]: it has none. */
internal interface Muxer : Closeable {
    fun addTrack(format: MediaFormat): Int

    fun start()

    fun write(track: Int, data: ByteBuffer, info: MediaCodec.BufferInfo)

    fun stop()
}

/** What a [SoundReader] gives back. */
internal sealed interface SoundOutput {
    /** Decoded sound in [encoding] (`AudioFormat.ENCODING_*`). [data] is valid only until the next read. */
    class Pcm(val data: ByteBuffer, val sampleRate: Int, val channels: Int, val encoding: Int) : SoundOutput

    data object NotYet : SoundOutput

    data object End : SoundOutput
}

/** Decodes the first sound track of a file. [read] never waits longer than about 20 ms. */
internal interface SoundReader : Closeable {
    fun read(): SoundOutput
}

/** Runs calls to `android.media`, whose failures are unchecked exceptions, so callers catch one type. */
internal inline fun <T> codecCall(block: () -> T): T = try {
    block()
} catch (e: CancellationException) {
    // Also an IllegalStateException.
    throw e
} catch (e: IllegalStateException) {
    throw IOException("Media call failed", e)
} catch (e: IllegalArgumentException) {
    throw IOException("Media call refused", e)
} catch (e: BufferOverflowException) {
    // A buffer or an image plane of the codec is not laid out as expected.
    throw IOException("Media buffer too small", e)
} catch (e: BufferUnderflowException) {
    throw IOException("Media buffer too short", e)
}

internal class AndroidEncoder private constructor(private val codec: MediaCodec) : Encoder {
    private val info = MediaCodec.BufferInfo()
    private var held = NONE

    override fun offerImage(ptsMicros: Long, fill: (YuvPlanes) -> Unit): Boolean = codecCall {
        val index = codec.dequeueInputBuffer(WAIT_MICROS)
        if (index < 0) return false
        // Read before getInputImage, which makes the buffer unusable.
        val size = codec.getInputBuffer(index)?.capacity() ?: throw IOException("No input buffer")
        val image = codec.getInputImage(index) ?: throw IOException("No input image")
        val (y, u, v) = image.planes.map { YuvPlane(it.buffer, it.rowStride, it.pixelStride) }
        fill(YuvPlanes(y, u, v))
        codec.queueInputBuffer(index, 0, size, ptsMicros, 0)
        true
    }

    override fun offerPcm(ptsMicros: Long, samples: ShortArray, count: Int): Boolean = codecCall {
        val index = codec.dequeueInputBuffer(WAIT_MICROS)
        if (index < 0) return false
        val buffer = codec.getInputBuffer(index) ?: throw IOException("No input buffer")
        val size = count * BYTES_PER_SAMPLE
        buffer.clear()
        if (buffer.remaining() < size) throw IOException("Input buffer too small")
        buffer.order(ByteOrder.nativeOrder()).asShortBuffer().put(samples, 0, count * CHANNELS)
        codec.queueInputBuffer(index, 0, size, ptsMicros, 0)
        true
    }

    override fun offerEnd(ptsMicros: Long): Boolean = codecCall {
        val index = codec.dequeueInputBuffer(WAIT_MICROS)
        if (index < 0) return false
        codec.queueInputBuffer(index, 0, 0, ptsMicros, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        true
    }

    override fun poll(waitMicros: Long): EncoderOutput? = codecCall {
        releaseHeld()
        val index = codec.dequeueOutputBuffer(info, waitMicros)
        when {
            index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> EncoderOutput.Format(codec.outputFormat)
            index < 0 -> null
            else -> {
                held = index
                val data = codec.getOutputBuffer(index) ?: throw IOException("No output buffer")
                data.position(info.offset)
                data.limit(info.offset + info.size)
                EncoderOutput.Sample(data, info)
            }
        }
    }

    private fun releaseHeld() {
        if (held == NONE) return
        val index = held
        held = NONE
        codec.releaseOutputBuffer(index, false)
    }

    override fun close() = codec.release()

    companion object {
        private const val NONE = -1
        private const val VIDEO_720P_BITS = 5_000_000
        private const val VIDEO_1080P_BITS = 8_000_000
        private const val FULL_HD_SHORT_EDGE = 1_080

        /** Bits per second of the sound track. */
        const val AUDIO_BITS = 128_000
        private val SOUND_ENCODERS = listOf("c2.android.aac.encoder", "OMX.google.aac.encoder")

        /** Bits per second of a video of this size. */
        fun videoBits(width: Int, height: Int): Int =
            if (minOf(width, height) >= FULL_HD_SHORT_EDGE) VIDEO_1080P_BITS else VIDEO_720P_BITS

        /** Throws [VideoSizeNotSupportedException] when no encoder of the phone takes this video. */
        fun requireVideo(width: Int, height: Int, fps: Int) {
            videoEncoder(width, height, fps)
        }

        fun video(width: Int, height: Int, fps: Int): Encoder {
            val (name, turned) = videoEncoder(width, height, fps)
            return sizeCall(turned, width, height) { startedVideo(name, width, height, fps) }
        }

        private fun startedVideo(name: String, width: Int, height: Int, fps: Int): Encoder =
            started(codecCall { MediaCodec.createByCodecName(name) }) { codec ->
                videoFormat(width, height, fps).apply {
                    val capabilities = codec.codecInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
                    val variable = MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
                    if (capabilities.encoderCapabilities?.isBitrateModeSupported(variable) == true) {
                        setInteger(MediaFormat.KEY_BITRATE_MODE, variable)
                    }
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
                    setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
                    setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
                }
            }

        /** Runs [block], which starts an encoder; when that listed only the [turned] size, a failure is the size's. */
        internal fun <T> sizeCall(turned: Boolean, width: Int, height: Int, block: () -> T): T = try {
            block()
        } catch (e: IOException) {
            throw if (turned) VideoSizeNotSupportedException(width, height).apply { initCause(e) } else e
        }

        fun sound(): Encoder {
            val mime = MediaFormat.MIMETYPE_AUDIO_AAC
            return started(codecCall { soundCodec(mime) }) {
                MediaFormat.createAudioFormat(mime, SAMPLE_RATE, CHANNELS).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, AUDIO_BITS)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, SoundMixer.BLOCK_SAMPLES * BYTES_PER_SAMPLE)
                }
            }
        }

        /** Android's own encoder when there is one: the delay that [MediaCodecMp4Writer] takes away is known for it. */
        private fun soundCodec(mime: String): MediaCodec {
            val names = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos.map { it.name }
            val own = SOUND_ENCODERS.firstOrNull { it in names }
            return if (own != null) MediaCodec.createByCodecName(own) else MediaCodec.createEncoderByType(mime)
        }

        private fun started(codec: MediaCodec, format: (MediaCodec) -> MediaFormat): Encoder {
            try {
                codecCall {
                    codec.configure(format(codec), null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                    codec.start()
                }
            } catch (e: Throwable) {
                codec.release()
                throw e
            }
            return AndroidEncoder(codec)
        }

        /** The name of an encoder, and whether it lists only the size turned. */
        private fun videoEncoder(width: Int, height: Int, fps: Int): Pair<String, Boolean> {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            // Some encoders list only the landscape size, though they take the same size turned.
            return codecCall {
                codecs.findEncoderForFormat(videoFormat(width, height, fps))?.let { it to false }
                    ?: codecs.findEncoderForFormat(videoFormat(height, width, fps))?.let { it to true }
            } ?: throw VideoSizeNotSupportedException(width, height)
        }

        private fun videoFormat(width: Int, height: Int, fps: Int): MediaFormat =
            MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
                setInteger(MediaFormat.KEY_BIT_RATE, videoBits(width, height))
                setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                setInteger(
                    MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible,
                )
            }
    }
}

/** [muxer] writes an MP4 file. */
internal class AndroidMuxer(private val muxer: MediaMuxer) : Muxer {
    override fun addTrack(format: MediaFormat): Int = codecCall { muxer.addTrack(format) }

    override fun start() = codecCall { muxer.start() }

    override fun write(track: Int, data: ByteBuffer, info: MediaCodec.BufferInfo) =
        codecCall { muxer.writeSampleData(track, data, info) }

    override fun stop() = codecCall { muxer.stop() }

    /**
     * `release()` stops a started muxer first; when that fails (nothing was written, say) it leaves before freeing its
     * native part. From Android 11 on it is then stopped, and the second call frees it; before, only the garbage
     * collector does.
     */
    override fun close() {
        try {
            muxer.release()
        } catch (_: IllegalStateException) {
            runCatching { muxer.release() }
        }
    }

    companion object {
        fun open(file: File): Muxer =
            AndroidMuxer(codecCall { MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4) })
    }
}

internal class AndroidSoundReader private constructor(
    private val extractor: MediaExtractor,
    private val decoder: MediaCodec,
) : SoundReader {
    private val info = MediaCodec.BufferInfo()
    private var inputEnded = false
    private var outputEnded = false
    private var held = NONE

    override fun read(): SoundOutput = codecCall {
        if (held != NONE) {
            val index = held
            held = NONE
            decoder.releaseOutputBuffer(index, false)
        }
        if (outputEnded) return SoundOutput.End
        if (!inputEnded) feed()
        val index = decoder.dequeueOutputBuffer(info, WAIT_MICROS)
        if (index < 0) return SoundOutput.NotYet
        held = index
        outputEnded = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
        if (info.size == 0) return if (outputEnded) SoundOutput.End else SoundOutput.NotYet
        val format = decoder.getOutputFormat(index)
        val data = decoder.getOutputBuffer(index) ?: throw IOException("No output buffer")
        data.position(info.offset)
        data.limit(info.offset + info.size)
        SoundOutput.Pcm(
            data = data,
            sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
            channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
            encoding = if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            } else {
                AudioFormat.ENCODING_PCM_16BIT
            },
        )
    }

    private fun feed() {
        val index = decoder.dequeueInputBuffer(WAIT_MICROS)
        if (index < 0) return
        val buffer = decoder.getInputBuffer(index) ?: throw IOException("No input buffer")
        val size = extractor.readSampleData(buffer, 0)
        if (size < 0) {
            inputEnded = true
            decoder.queueInputBuffer(index, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        } else {
            decoder.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
            extractor.advance()
        }
    }

    override fun close() {
        try {
            decoder.release()
        } finally {
            extractor.release()
        }
    }

    companion object {
        private const val NONE = -1
        private const val DEFAULT_INPUT_BYTES = 1 shl 20

        /** Throws [IOException] when [file] has no sound track or the phone cannot decode it. */
        fun open(file: File): SoundReader {
            val extractor = MediaExtractor()
            var decoder: MediaCodec? = null
            try {
                return codecCall {
                    extractor.setDataSource(file.path)
                    val track = (0 until extractor.trackCount).firstOrNull {
                        extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/")
                    } ?: throw IOException("No sound track")
                    extractor.selectTrack(track)
                    val format = extractor.getTrackFormat(track)
                    if (!format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, DEFAULT_INPUT_BYTES)
                    }
                    val codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME).orEmpty())
                    decoder = codec
                    codec.configure(format, null, null, 0)
                    codec.start()
                    AndroidSoundReader(extractor, codec)
                }
            } catch (e: Throwable) {
                decoder?.release()
                extractor.release()
                throw e
            }
        }
    }
}

/** How long one call waits for a codec, so a cancelled export stops soon. */
internal const val WAIT_MICROS: Long = 10_000L

/** A codec that neither takes nor gives anything for this long has stopped working. */
internal const val STUCK_NANOS: Long = 10_000_000_000L
