package com.vgl.draw.animation.feature.export.encode

import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.SoundClip
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FileInputStream

/** Sound inside the exporter: 16 bit, two channels, this many samples per second for each channel. */
internal const val SAMPLE_RATE: Int = 44_100
internal const val CHANNELS: Int = 2
internal const val BYTES_PER_SAMPLE: Int = CHANNELS * 2

/** [clip] is heard from sample [startSample] of the project, for at most [sampleCount] samples (of both channels). */
internal data class ScheduledSound(val clip: SoundClip, val startSample: Long, val sampleCount: Long)

/** A sound already decoded into [file] (raw, little endian), heard from [startSample] to the end of the file. */
internal data class DecodedSound(val file: File, val startSample: Long)

internal fun samplesAt(micros: Long): Long = micros * SAMPLE_RATE / MICROS_PER_SECOND

internal fun microsAt(sample: Long): Long = sample * MICROS_PER_SECOND / SAMPLE_RATE

/**
 * Which sounds are heard when, as while playing in the editor (spec editor, KB-10): from the start of their frame, or
 * of the project, for their duration or to the end of the project. A sound whose frame is gone is left out.
 */
internal fun soundSchedule(project: Project, timeline: ExportTimeline): List<ScheduledSound> {
    TODO("T-043")
}

/**
 * Adds [sounds] into one track of [totalSamples] samples, block by block; silence where no sound plays. Reads each
 * file in order and keeps only a small buffer of it.
 */
internal class SoundMixer(sounds: List<DecodedSound>, private val totalSamples: Long) : Closeable {
    private val waiting = sounds.sortedBy { it.startSample }.toMutableList()
    private val playing = mutableListOf<OpenSound>()
    private val sum = IntArray(BLOCK_SAMPLES * CHANNELS)
    private val bytes = ByteArray(BLOCK_SAMPLES * BYTES_PER_SAMPLE)

    /** The first sample of the block [next] gives. */
    var position: Long = 0L
        private set

    /** Fills [target] with the next block, interleaved; returns how many samples, 0 at the end. */
    fun next(target: ShortArray): Int {
        TODO("T-043")
    }

    override fun close() {
        playing.forEach { it.close() }
        playing.clear()
        waiting.clear()
    }

    private inner class OpenSound(private val sound: DecodedSound) : Closeable {
        private val input = BufferedInputStream(FileInputStream(sound.file))
        private var left = sound.file.length() / BYTES_PER_SAMPLE

        /** Adds this sound's part of the block of [count] samples at [position]; false once it has ended. */
        fun addTo(count: Int): Boolean {
            val skip = (sound.startSample - position).coerceAtLeast(0L).toInt()
            val samples = minOf((count - skip).toLong(), left).toInt()
            readFully(samples * BYTES_PER_SAMPLE)
            for (i in 0 until samples * CHANNELS) {
                val value = (bytes[2 * i].toInt() and 0xFF) or (bytes[2 * i + 1].toInt() shl 8)
                sum[skip * CHANNELS + i] += value
            }
            left -= samples
            return left > 0
        }

        private fun readFully(size: Int) {
            var done = 0
            while (done < size) {
                val read = input.read(bytes, done, size - done)
                if (read < 0) throw EOFException("Decoded sound cut short")
                done += read
            }
        }

        override fun close() = input.close()
    }

    companion object {
        /** Samples in a block: one AAC frame. */
        const val BLOCK_SAMPLES: Int = 1_024
    }
}

private const val MICROS_PER_SECOND = 1_000_000L
private const val MICROS_PER_MILLI = 1_000L
