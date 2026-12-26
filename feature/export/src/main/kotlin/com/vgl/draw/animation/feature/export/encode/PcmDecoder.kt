package com.vgl.draw.animation.feature.export.encode

import android.media.AudioFormat
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The sound itself cannot be used: the export goes on without it. Any other [IOException] stops the export. */
internal class BrokenSoundException(message: String, cause: Throwable? = null) : IOException(message, cause)

internal interface PcmDecoder {
    /**
     * Decodes the first [maxSamples] samples of the sound file [source] into [target], raw as [DecodedSound] says.
     * Nothing stays open afterwards. Throws [BrokenSoundException] when the sound is broken or empty, and another
     * [IOException] when [target] cannot be written; the caller deletes [target] then.
     */
    suspend fun decode(source: File, target: File, maxSamples: Long)
}

internal class MediaCodecPcmDecoder(
    private val openReader: (File) -> SoundReader = AndroidSoundReader::open,
    private val nanoTime: () -> Long = System::nanoTime,
) : PcmDecoder {
    override suspend fun decode(source: File, target: File, maxSamples: Long) {
        val reader = broken { openReader(source) }
        try {
            BufferedOutputStream(FileOutputStream(target)).use { out ->
                val converter = PcmConverter(out, maxSamples)
                var lastProgress = nanoTime()
                while (!converter.isFull) {
                    currentCoroutineContext().ensureActive()
                    when (val output = broken { reader.read() }) {
                        SoundOutput.End -> break
                        SoundOutput.NotYet ->
                            if (nanoTime() - lastProgress >= STUCK_NANOS) throw BrokenSoundException("Decoder stuck")
                        is SoundOutput.Pcm -> {
                            converter.add(output)
                            lastProgress = nanoTime()
                        }
                    }
                }
                converter.finish()
                if (converter.written == 0L) throw BrokenSoundException("Empty sound")
            }
        } finally {
            // The sound is already decoded, or its own error is on the way: closing cannot change either.
            runCatching { reader.close() }
        }
    }

    private inline fun <T> broken(block: () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw BrokenSoundException("Sound cannot be decoded", e)
    } catch (e: OutOfMemoryError) {
        throw BrokenSoundException("Sound too large", e)
    }
}

/**
 * Writes decoded sound of any rate, channel count and sample type to [out] as 44 100 Hz, two channels, 16 bit, at most
 * [maxSamples] samples. One channel goes to both sides; of more than two, the first two are kept. Another rate is
 * interpolated between neighbouring samples.
 */
private class PcmConverter(private val out: OutputStream, private val maxSamples: Long) {
    var written: Long = 0L
        private set

    val isFull: Boolean get() = written >= maxSamples

    private var rate = 0

    // Samples read and written since the last change of rate.
    private var read = 0L
    private var made = 0L
    private var previousLeft = 0
    private var previousRight = 0

    fun add(pcm: SoundOutput.Pcm) {
        if (pcm.sampleRate <= 0 || pcm.channels <= 0) throw BrokenSoundException("Bad sound format")
        if (pcm.sampleRate != rate) {
            finish()
            rate = pcm.sampleRate
            read = 0L
            made = 0L
        }
        val data = pcm.data.slice().order(ByteOrder.nativeOrder())
        val sampleBytes = when (pcm.encoding) {
            AudioFormat.ENCODING_PCM_16BIT -> Short.SIZE_BYTES
            AudioFormat.ENCODING_PCM_FLOAT -> Float.SIZE_BYTES
            else -> throw BrokenSoundException("Unknown sample type ${pcm.encoding}")
        }
        val frameBytes = sampleBytes * pcm.channels
        val rightOffset = if (pcm.channels > 1) sampleBytes else 0
        var at = 0
        while (at + frameBytes <= data.limit() && !isFull) {
            next(data.sample(at, sampleBytes), data.sample(at + rightOffset, sampleBytes))
            at += frameBytes
        }
    }

    /** Holds the last sample for the rest of its time, so the length does not depend on the rate. */
    fun finish() {
        while (rate > 0 && made * rate < read * SAMPLE_RATE && !isFull) write(previousLeft, previousRight)
    }

    private fun next(left: Int, right: Int) {
        // Output sample `made` falls at made * rate / 44 100 input samples, between input samples read - 1 and read.
        while (made * rate <= read * SAMPLE_RATE && !isFull) {
            val past = if (read == 0L) SAMPLE_RATE.toLong() else made * rate - (read - 1) * SAMPLE_RATE
            write(between(previousLeft, left, past), between(previousRight, right, past))
        }
        previousLeft = left
        previousRight = right
        read++
    }

    private fun between(from: Int, to: Int, past: Long): Int = (from + (to - from) * past / SAMPLE_RATE).toInt()

    private fun write(left: Int, right: Int) {
        out.write(left)
        out.write(left shr 8)
        out.write(right)
        out.write(right shr 8)
        made++
        written++
    }

    private fun ByteBuffer.sample(at: Int, bytes: Int): Int = if (bytes == Short.SIZE_BYTES) {
        getShort(at).toInt()
    } else {
        (getFloat(at) * Short.MAX_VALUE).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
    }
}
