package com.vgl.draw.animation.feature.export.encode

import android.media.AudioFormat
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MediaCodecPcmDecoderTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun reads_allSamples() = runTest {
        val reader = FakeReader(listOf(pcm(1, 2, 3, 4), SoundOutput.NotYet, pcm(5, 6), SoundOutput.End))

        assertEquals(listOf<Short>(1, 2, 3, 4, 5, 6), decode(reader))
        assertTrue(reader.closed)
    }

    @Test
    fun formatChange_ratesFollow() = runTest {
        val samples = decode(
            FakeReader(
                listOf(
                    pcm(*ShortArray(2 * 441) { 100 }),
                    pcm(*ShortArray(2 * 441) { 200 }, rate = 22_050),
                    SoundOutput.End,
                ),
            ),
        )

        assertEquals(2 * (441 + 882), samples.size)
        assertEquals(100, samples.first().toInt())
        assertEquals(200, samples.last().toInt())
    }

    @Test
    fun floatPcm_converted() = runTest {
        val data = ByteBuffer.allocate(16).order(ByteOrder.nativeOrder())
        floatArrayOf(0.5f, -0.5f, 2f, -2f).forEach { data.putFloat(it) }
        data.flip()

        val samples = decode(
            FakeReader(listOf(SoundOutput.Pcm(data, SAMPLE_RATE, 2, AudioFormat.ENCODING_PCM_FLOAT), SoundOutput.End)),
        )

        assertEquals(listOf<Short>(16_383, -16_383, Short.MAX_VALUE, Short.MIN_VALUE), samples)
    }

    @Test
    fun mono_bothSides() = runTest {
        assertEquals(listOf<Short>(7, 7, 8, 8), decode(FakeReader(listOf(pcm(7, 8, channels = 1), SoundOutput.End))))
    }

    @Test
    fun sixChannels_firstTwo() = runTest {
        val samples = decode(
            FakeReader(listOf(pcm(1, 2, 3, 4, 5, 6, 11, 12, 13, 14, 15, 16, channels = 6), SoundOutput.End)),
        )

        assertEquals(listOf<Short>(1, 2, 11, 12), samples)
    }

    @Test
    fun otherRate_sameLength() = runTest {
        for (rate in listOf(22_050, 48_000)) {
            // Half a second of 440 Hz, in uneven pieces.
            val tone = ShortArray(rate / 2) { (10_000 * sin(2 * PI * 440 * (it + 0.5) / rate)).toInt().toShort() }
            val parts = tone.toList().chunked(1_000).map { pcm(*it.toShortArray(), rate = rate, channels = 1) }

            val samples = decode(FakeReader(parts + SoundOutput.End)).filterIndexed { i, _ -> i % 2 == 0 }

            assertTrue("$rate Hz: ${samples.size}", abs(samples.size - SAMPLE_RATE / 2) <= 1)
            assertEquals("$rate Hz", signChanges(tone.toList()), signChanges(samples))
        }
    }

    @Test
    fun onlyTheHeardPart() = runTest {
        val reader = FakeReader(List(100) { pcm(1, 1, 2, 2) } + SoundOutput.End)

        assertEquals(listOf<Short>(1, 1, 2, 2, 1, 1), decode(reader, maxSamples = 3L))
        assertTrue("${reader.reads} reads", reader.reads <= 2)
        assertTrue(reader.closed)
    }

    @Test
    fun brokenSound_ownError() = runTest {
        val cases = listOf(
            "read" to { FakeReader(listOf(pcm(1, 1)), error = IOException("bad")) },
            "memory" to { FakeReader(listOf(pcm(1, 1)), error = OutOfMemoryError()) },
            "empty" to { FakeReader(listOf(SoundOutput.End)) },
            "type" to {
                val data = ByteBuffer.allocate(4)
                FakeReader(listOf(SoundOutput.Pcm(data, SAMPLE_RATE, 2, AudioFormat.ENCODING_PCM_8BIT)))
            },
        )
        for ((name, reader) in cases) {
            val fake = reader()
            val error = runCatching { decode(fake) }.exceptionOrNull()
            assertTrue("$name: $error", error is BrokenSoundException)
            assertTrue(name, fake.closed)
        }
        val notOpened = runCatching {
            MediaCodecPcmDecoder({ throw IOException("no track") }).decode(tmp.root, File(tmp.root, "out"), 1L)
        }.exceptionOrNull()
        assertTrue("$notOpened", notOpened is BrokenSoundException)
    }

    @Test
    fun targetNotWritable_isNotTheSound() = runTest {
        val target = File(tmp.root, "missing/out.pcm")

        val error = runCatching {
            MediaCodecPcmDecoder({ FakeReader(listOf(pcm(1, 1), SoundOutput.End)) }).decode(tmp.root, target, 1L)
        }.exceptionOrNull()

        assertTrue("$error", error is IOException && error !is BrokenSoundException)
    }

    @Test
    fun stuckDecoder_isBroken() = runTest {
        var now = 0L
        val reader = FakeReader(emptyList(), whenEmpty = SoundOutput.NotYet)

        val error = runCatching { decode(reader, nanoTime = { now.also { now += 1_000_000_000L } }) }.exceptionOrNull()

        assertTrue("$error", error is BrokenSoundException)
        assertTrue(reader.closed)
    }

    @Test
    fun cancel_closesReader() = runTest {
        lateinit var job: Job
        val reader = FakeReader(emptyList(), whenEmpty = SoundOutput.NotYet, onRead = { if (it == 3) job.cancel() })
        job = launch { decode(reader, nanoTime = { 0L }) }

        job.join()

        assertTrue(job.isCancelled)
        assertTrue(reader.closed)
        assertEquals(3, reader.reads)
    }

    private suspend fun decode(
        reader: SoundReader,
        maxSamples: Long = Long.MAX_VALUE,
        nanoTime: () -> Long = System::nanoTime,
    ): List<Short> {
        val target = File(tmp.root, "out.pcm")
        MediaCodecPcmDecoder({ reader }, nanoTime).decode(File(tmp.root, "source"), target, maxSamples)
        val shorts = ByteBuffer.wrap(target.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return List(shorts.remaining()) { shorts.get(it) }
    }

    private fun signChanges(samples: List<Short>): Int = samples.zipWithNext().count { (a, b) -> (a < 0) != (b < 0) }

    private fun pcm(vararg samples: Short, rate: Int = SAMPLE_RATE, channels: Int = 2): SoundOutput.Pcm {
        val data = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.nativeOrder())
        samples.forEach { data.putShort(it) }
        data.flip()
        return SoundOutput.Pcm(data, rate, channels, AudioFormat.ENCODING_PCM_16BIT)
    }

    /** Gives [outputs], then throws [error] or repeats [whenEmpty]. */
    private class FakeReader(
        private val outputs: List<SoundOutput>,
        private val error: Throwable? = null,
        private val whenEmpty: SoundOutput = SoundOutput.End,
        private val onRead: (Int) -> Unit = {},
    ) : SoundReader {
        var reads = 0
        var closed = false

        override fun read(): SoundOutput {
            reads++
            onRead(reads)
            outputs.getOrNull(reads - 1)?.let { return it }
            error?.let { throw it }
            return whenEmpty
        }

        override fun close() {
            closed = true
        }
    }
}
