package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.feature.editor.sampleFrameId
import com.vgl.draw.animation.feature.editor.sampleMusic
import com.vgl.draw.animation.feature.editor.sampleProject
import com.vgl.draw.animation.feature.editor.sampleVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** Where the sounds sit on the frames (plan T-032, section 4): 48 frames at 12 fps as the design. */
class SoundPlacementTest {
    private val frames = sampleProject().frames

    @Test
    fun lastFrameIndex_designVoice() {
        // "Recorded · frames 8 to 20": from frame 8 (index 7), 1080 ms at 12 fps.
        assertEquals(19, SoundPlacement.lastFrameIndex(frames, 7, 1_080L, FrameRate.FPS_12))
        // Control: exactly 12 frames (1000 ms) end before frame 20 starts; 1 ms more reaches it; 1 ms is one frame.
        assertEquals(7, SoundPlacement.lastFrameIndex(frames, 7, 1L, FrameRate.FPS_12))
        assertEquals(18, SoundPlacement.lastFrameIndex(frames, 7, 1_000L, FrameRate.FPS_12))
        assertEquals(19, SoundPlacement.lastFrameIndex(frames, 7, 1_001L, FrameRate.FPS_12))
    }

    @Test
    fun lastFrameIndex_stopsAtLastFrame() {
        assertEquals(47, SoundPlacement.lastFrameIndex(frames, 40, 60_000L, FrameRate.FPS_12))
    }

    @Test
    fun lastFrameIndex_countsHolds() {
        // Frame 2 held 3×: 1 + 3 beats of 1/6 s each before frame 3; 600 ms from frame 1 reaches into frame 3.
        val held = listOf(Frame(sampleFrameId(1)), Frame(sampleFrameId(2), hold = 3), Frame(sampleFrameId(3)))
        assertEquals(1, SoundPlacement.lastFrameIndex(held, 0, 600L, FrameRate.FPS_6))
        assertEquals(2, SoundPlacement.lastFrameIndex(held, 0, 700L, FrameRate.FPS_6))
        // Control: without the hold, 600 ms reaches frame 3 already (3 beats of 166.7 ms).
        val plain = held.map { it.copy(hold = 1) }
        assertEquals(2, SoundPlacement.lastFrameIndex(plain, 0, 600L, FrameRate.FPS_6))
    }

    @Test
    fun startMillis_andClock() {
        assertEquals(0L, SoundPlacement.startMillis(frames, 0, FrameRate.FPS_12))
        assertEquals(1_000L, SoundPlacement.startMillis(frames, 12, FrameRate.FPS_12))
        assertEquals("0:00", SoundPlacement.clock(0L))
        assertEquals("0:01", SoundPlacement.clock(1_000L))
        assertEquals("1:05", SoundPlacement.clock(65_999L))
        assertEquals("10:00", SoundPlacement.clock(600_000L))
    }

    @Test
    fun seconds_roundsToTenths() {
        assertEquals(4.0, SoundPlacement.seconds(4_049L), 1e-9)
        assertEquals(4.1, SoundPlacement.seconds(4_050L), 1e-9)
        assertEquals(1.5, SoundPlacement.seconds(1_500L), 1e-9)
    }

    @Test
    fun reattach_movesToPreviousFrame() {
        val voice = sampleVoice(startFrame = 8)
        val after = frames.filterNot { it.id == sampleFrameId(8) }
        val moved = SoundPlacement.reattach(listOf(voice), frames, after)
        assertEquals(sampleFrameId(7), moved.single().startFrameId)
        // Control: a frame kept keeps its sounds, the same list.
        val kept = listOf(sampleVoice(startFrame = 9))
        assertSame(kept, SoundPlacement.reattach(kept, frames, after))
    }

    @Test
    fun reattach_previousAlsoDeleted_goesFurtherBack() {
        val voice = sampleVoice(startFrame = 8)
        val after = frames.filterNot { it.id == sampleFrameId(8) || it.id == sampleFrameId(7) }
        assertEquals(sampleFrameId(6), SoundPlacement.reattach(listOf(voice), frames, after).single().startFrameId)
    }

    @Test
    fun reattach_firstFrameDeleted_movesToNewFirst() {
        val voice = sampleVoice(startFrame = 1)
        val after = frames.drop(1)
        assertEquals(sampleFrameId(2), SoundPlacement.reattach(listOf(voice), frames, after).single().startFrameId)
    }

    @Test
    fun reattach_keepsMusicNull() {
        val music = sampleMusic()
        val after = frames.drop(5)
        assertEquals(null, SoundPlacement.reattach(listOf(music), frames, after).single().startFrameId)
    }

    @Test
    fun nextVoiceNumber_countsVoices() {
        assertEquals(1, SoundPlacement.nextVoiceNumber(emptyList()))
        assertEquals(1, SoundPlacement.nextVoiceNumber(listOf(sampleMusic())))
        assertEquals(3, SoundPlacement.nextVoiceNumber(listOf(sampleVoice(n = 1), sampleMusic(), sampleVoice(n = 2))))
    }
}
