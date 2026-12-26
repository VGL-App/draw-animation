package com.vgl.draw.animation.feature.export.encode

import android.media.MediaCodec
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import java.io.IOException
import java.nio.ByteBuffer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MediaCodecMp4WriterTest {
    private val muxer = FakeMuxer()
    private val image = Yuv420Image(2, 2)
    private val block = ShortArray(SoundMixer.BLOCK_SAMPLES * CHANNELS)

    @Test
    fun samples_inOrder_bothTracks() = runTest {
        val video = FakeEncoder("video")
        // Its format comes only after three images are out, and it has no room now and then.
        val sound = FakeEncoder("sound", holdOutputUntil = { video.given >= 4 }, refuseEvery = 3)

        writer(video, sound).use { writer ->
            for (i in 0 until 8) {
                writer.addImage(i * 100_000L, image)
                writer.addSound(blockMicros(i), block, SoundMixer.BLOCK_SAMPLES)
            }
            writer.finish(800_000L)
        }

        assertEquals(listOf("video", "sound"), muxer.tracks)
        assertTrue(muxer.startedWithTracks == 2)
        assertEquals((0 until 8).map { it * 100_000L } + 800_000L, muxer.timesOf(0))
        // Eight blocks and three of silence, less the two that hold only the delay of the encoder.
        assertEquals((0 until 9).map(::blockMicros), muxer.timesOf(1).map(::nearestBlock))
        assertEquals((2 until 11).toList(), muxer.written.filter { it.track == 1 }.map { it.number })
        assertTrue(muxer.stopped)
        assertTrue(video.closed && sound.closed && muxer.closed)
    }

    @Test
    fun noAudio_oneTrack() = runTest {
        writer(FakeEncoder("video"), null).use {
            it.addImage(0L, image)
            it.addImage(100_000L, image)
            it.finish(200_000L)
        }

        assertEquals(listOf("video"), muxer.tracks)
        assertEquals(listOf(0L, 100_000L, 200_000L), muxer.timesOf(0))
        val end = muxer.written.last()
        assertEquals(0, end.size)
        assertEquals(MediaCodec.BUFFER_FLAG_END_OF_STREAM, end.flags)
    }

    @Test
    fun configSamples_leftOut() = runTest {
        writer(FakeEncoder("video", configFirst = true), null).use {
            it.addImage(0L, image)
            it.finish(100_000L)
        }

        assertEquals(listOf(0L, 100_000L), muxer.timesOf(0))
        assertTrue(muxer.written.none { it.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0 })
    }

    @Test
    fun lastSampleWithData_kept() = runTest {
        writer(FakeEncoder("video", endWithLastSample = true), null).use {
            it.addImage(0L, image)
            it.addImage(100_000L, image)
            it.finish(200_000L)
        }

        assertEquals(listOf(0L, 100_000L, 200_000L), muxer.timesOf(0))
        assertEquals(listOf(0, 1), muxer.written.dropLast(1).map { it.number })
    }

    /** The fake reuses one buffer for every sample, as an encoder may once it is given back. */
    @Test
    fun queuedSamples_copied() = runTest {
        val video = FakeEncoder("video")
        val sound = FakeEncoder("sound", holdOutputUntil = { video.ended })
        writer(video, sound).use { writer ->
            for (i in 0 until 5) writer.addImage(i * 100_000L, image)
            writer.addSound(0L, block, SoundMixer.BLOCK_SAMPLES)
            writer.finish(500_000L)
        }

        val images = muxer.written.filter { it.track == 0 }.dropLast(1)
        assertEquals((0 until 5).toList(), images.map { it.number })
        assertEquals((0 until 5).map { it * 100_000L }, images.map { it.ptsMicros })
    }

    /** Each takes more only when the other was drained, as encoders that share memory do. */
    @Test
    fun fullEncoder_drainsBoth() = runTest {
        var now = 0L
        lateinit var sound: FakeEncoder
        val video = FakeEncoder("video", hasRoom = { sound.pending == 0 })
        sound = FakeEncoder("sound", hasRoom = { video.pending == 0 })
        writer(video, sound) { now.also { now += 1_000_000_000L } }.use { writer ->
            for (i in 0 until 20) {
                writer.addImage(i * 100_000L, image)
                writer.addSound(blockMicros(2 * i), block, SoundMixer.BLOCK_SAMPLES)
                writer.addSound(blockMicros(2 * i + 1), block, SoundMixer.BLOCK_SAMPLES)
            }
            writer.finish(2_000_000L)
        }

        assertEquals(21, muxer.timesOf(0).size)
        assertEquals(41, muxer.timesOf(1).size)
    }

    /** The encoder of Android 8 gives a last sample with the time of the end. */
    @Test
    fun soundEnd_timesNeverGoBack() = runTest {
        val sound = FakeEncoder("sound", sampleAtEnd = true)
        writer(FakeEncoder("video"), sound).use { writer ->
            writer.addImage(0L, image)
            for (i in 0 until 4) writer.addSound(blockMicros(i), block, SoundMixer.BLOCK_SAMPLES)
            writer.finish(blockMicros(4))
        }

        assertEquals(sound.times.sorted(), sound.times)
        assertEquals(sound.times.distinct(), sound.times)
        assertEquals(blockMicros(7), sound.times.last())
    }

    @Test
    fun soundTrack_notLongerThanVideo() = runTest {
        for (duration in listOf(blockMicros(4), blockMicros(4) - 5_000L)) {
            val muxer = FakeMuxer()
            MediaCodecMp4Writer(FakeEncoder("video"), FakeEncoder("sound"), muxer, RecordingAppLogger()).use { writer ->
                writer.addImage(0L, image)
                for (i in 0 until 4) writer.addSound(blockMicros(i), block, SoundMixer.BLOCK_SAMPLES)
                writer.finish(duration)
            }

            assertEquals((0 until 4).map(::blockMicros), muxer.timesOf(1).map(::nearestBlock))
            assertTrue(muxer.stopped)
        }
    }

    @Test
    fun stuckEncoder_throws() = runTest {
        var now = 0L
        val video = FakeEncoder("video", capacity = 0)

        val error = runCatching {
            writer(video, null) { now.also { now += 1_000_000_000L } }.use { it.addImage(0L, image) }
        }.exceptionOrNull()

        assertTrue("$error", error is IOException)
        assertTrue("$now", now in 10_000_000_000L..12_000_000_000L)
        assertTrue(video.closed && muxer.closed)
        assertFalse(muxer.stopped)
    }

    @Test
    fun slowFrames_notStuck() = runTest {
        var now = 0L
        val video = FakeEncoder("video", refuseEvery = 2)
        writer(video, null) { now }.use {
            for (i in 0 until 4) {
                // Drawing the frame takes longer than an encoder may stay silent.
                now += 11_000_000_000L
                it.addImage(i * 100_000L, image)
            }
            it.finish(400_000L)
        }

        assertEquals(5, muxer.timesOf(0).size)
    }

    @Test
    fun close_closesEverything_neverThrows() = runTest {
        val video = FakeEncoder("video", closeError = IllegalStateException("codec"))
        val sound = FakeEncoder("sound", closeError = IllegalStateException("codec"))

        writer(video, sound).close()

        assertTrue(video.closed && sound.closed && muxer.closed)
    }

    private fun writer(video: Encoder, sound: Encoder?, nanoTime: () -> Long = { 0L }) =
        MediaCodecMp4Writer(video, sound, muxer, RecordingAppLogger(), nanoTime)

    private fun blockMicros(block: Int): Long = microsAt(block * SoundMixer.BLOCK_SAMPLES.toLong())

    private fun nearestBlock(micros: Long): Long = (0..100).map(::blockMicros).minBy { kotlin.math.abs(it - micros) }

    /** Gives one sample of one byte, its number, for each input. */
    private class FakeEncoder(
        private val name: String,
        private val capacity: Int = Int.MAX_VALUE,
        private val refuseEvery: Int = Int.MAX_VALUE,
        private val holdOutputUntil: () -> Boolean = { true },
        private val hasRoom: () -> Boolean = { true },
        private val sampleAtEnd: Boolean = false,
        private val configFirst: Boolean = false,
        private val endWithLastSample: Boolean = false,
        private val closeError: Exception? = null,
    ) : Encoder {
        private val buffer = ByteBuffer.allocate(1)
        private val inputs = ArrayDeque<Pair<Long, Boolean>>()
        private var offers = 0
        private var formatGiven = false
        private var configGiven = false
        val pending: Int get() = inputs.size

        /** Times of the samples given. */
        val times = mutableListOf<Long>()
        var given = 0
        var ended = false
        var closed = false

        private fun offer(ptsMicros: Long, end: Boolean): Boolean {
            offers++
            if (inputs.size >= capacity || offers % refuseEvery == 0 || !hasRoom()) return false
            inputs += ptsMicros to end
            return true
        }

        override fun offerImage(ptsMicros: Long, fill: (YuvPlanes) -> Unit): Boolean = offer(ptsMicros, end = false)

        override fun offerPcm(ptsMicros: Long, samples: ShortArray, count: Int): Boolean = offer(ptsMicros, end = false)

        override fun offerEnd(ptsMicros: Long): Boolean = offer(ptsMicros, end = true)

        override fun poll(waitMicros: Long): EncoderOutput? {
            buffer.put(0, -1)
            if (!holdOutputUntil() || inputs.isEmpty()) return null
            if (!formatGiven) {
                formatGiven = true
                return EncoderOutput.Format(MediaFormat().apply { setString("name", name) })
            }
            if (configFirst && !configGiven) {
                configGiven = true
                return sample(-2, 0L, MediaCodec.BUFFER_FLAG_CODEC_CONFIG)
            }
            // The last sample waits for the end, to carry its flag.
            if (endWithLastSample && inputs.size == 1 && !inputs.first().second) return null
            val (pts, end) = inputs.removeFirst()
            if (end) {
                ended = true
                if (sampleAtEnd) return sample(given++, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                return EncoderOutput.Sample(
                    ByteBuffer.allocate(0),
                    MediaCodec.BufferInfo().apply { set(0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM) },
                )
            }
            val isLast = endWithLastSample && inputs.singleOrNull()?.second == true
            if (isLast) {
                inputs.clear()
                ended = true
            }
            return sample(given++, pts, if (isLast) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
        }

        private fun sample(number: Int, pts: Long, flags: Int): EncoderOutput.Sample {
            if (flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) times += pts
            buffer.clear()
            buffer.put(0, number.toByte())
            return EncoderOutput.Sample(buffer, MediaCodec.BufferInfo().apply { set(0, 1, pts, flags) })
        }

        override fun close() {
            closed = true
            closeError?.let { throw it }
        }
    }

    private data class Written(val track: Int, val number: Int, val ptsMicros: Long, val size: Int, val flags: Int)

    private class FakeMuxer : Muxer {
        val tracks = mutableListOf<String>()
        val written = mutableListOf<Written>()
        var startedWithTracks = 0
        var stopped = false
        var closed = false

        fun timesOf(track: Int): List<Long> = written.filter { it.track == track }.map { it.ptsMicros }

        override fun addTrack(format: MediaFormat): Int {
            check(startedWithTracks == 0) { "Already started" }
            tracks += format.getString("name")!!
            return tracks.lastIndex
        }

        override fun start() {
            startedWithTracks = tracks.size
        }

        override fun write(track: Int, data: ByteBuffer, info: MediaCodec.BufferInfo) {
            check(startedWithTracks > 0) { "Not started" }
            val number = if (info.size > 0) data.get(info.offset).toInt() else -1
            written += Written(track, number, info.presentationTimeUs, info.size, info.flags)
        }

        override fun stop() {
            stopped = true
        }

        override fun close() {
            closed = true
        }
    }
}
