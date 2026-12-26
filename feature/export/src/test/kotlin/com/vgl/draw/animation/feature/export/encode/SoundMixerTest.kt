package com.vgl.draw.animation.feature.export.encode

import com.vgl.draw.animation.core.project.model.FrameId
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SoundMixerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun schedule_asPlayback() {
        val base = exportTestProject(listOf(1, 3, 2))
        val fromStart = soundClip(null, durationMillis = 100L)
        val atThird = soundClip(base.frames[2].id, durationMillis = 50L)
        val gone = soundClip(FrameId.random())
        val tooLong = soundClip(base.frames[1].id, durationMillis = 60_000L)
        val empty = soundClip(null, durationMillis = 0L)
        val project = base.copy(sounds = listOf(fromStart, atThird, gone, tooLong, empty))

        val schedule = soundSchedule(project, ExportTimeline(listOf(1, 3, 2), fps = 12))

        assertEquals(
            listOf(
                ScheduledSound(fromStart, 0L, 4_410L),
                // After four beats of 1/12 s: 333 333 microseconds.
                ScheduledSound(atThird, 14_699L, 2_205L),
                // From 83 333 microseconds to the end of the project, half a second.
                ScheduledSound(tooLong, 3_674L, 22_050L - 3_674L),
            ),
            schedule,
        )
    }

    @Test
    fun mix_startsAtItsSample() {
        val out = mix(listOf(sound(11_025L, ShortArray(2 * 4_410) { 500 })), total = 22_050L)

        assertEquals(22_050 * 2, out.size)
        assertEquals(0, out[2 * 11_024].toInt())
        assertEquals(500, out[2 * 11_025].toInt())
        assertEquals(500, out[2 * 15_434 + 1].toInt())
        assertEquals(0, out[2 * 15_435].toInt())
    }

    @Test
    fun mix_addsAndClamps() {
        val out = mix(
            listOf(
                sound(0L, shortArrayOf(100, -100, 30_000, -30_000)),
                sound(0L, shortArrayOf(11, -11, 30_000, -30_000)),
            ),
            total = 3L,
        )

        assertEquals(listOf<Short>(111, -111, Short.MAX_VALUE, Short.MIN_VALUE, 0, 0), out)
    }

    @Test
    fun overlapping_allHeard() {
        val out = mix(
            listOf(
                sound(3_000L, ShortArray(2 * 3_000) { 100 }),
                sound(0L, ShortArray(2 * 5_000) { 1 }),
                sound(1_500L, ShortArray(2 * 3_000) { 10 }),
            ),
            total = 7_000L,
        )

        fun at(sample: Int) = out[2 * sample].toInt()
        assertEquals(
            listOf(1, 1, 11, 11, 111, 111, 101, 101, 100, 100, 0),
            listOf(0, 1_499, 1_500, 2_999, 3_000, 4_499, 4_500, 4_999, 5_000, 5_999, 6_000).map(::at),
        )
    }

    private var files = 0

    private fun sound(start: Long, samples: ShortArray): DecodedSound {
        val file = File(tmp.root, "sound${files++}.pcm")
        writePcm(file, samples)
        return DecodedSound(file, start)
    }

    private fun mix(sounds: List<DecodedSound>, total: Long): List<Short> = SoundMixer(sounds, total).use { mixer ->
        val block = ShortArray(SoundMixer.BLOCK_SAMPLES * CHANNELS)
        buildList {
            while (true) {
                val position = mixer.position
                val count = mixer.next(block)
                if (count == 0) break
                assertEquals(position + count, mixer.position)
                assertTrue(count <= SoundMixer.BLOCK_SAMPLES)
                addAll(block.take(count * CHANNELS))
            }
        }
    }
}
