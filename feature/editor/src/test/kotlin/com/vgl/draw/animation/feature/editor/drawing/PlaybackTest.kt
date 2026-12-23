package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.feature.editor.sampleEffect
import com.vgl.draw.animation.feature.editor.sampleFrameId
import com.vgl.draw.animation.feature.editor.sampleMusic
import com.vgl.draw.animation.feature.editor.sampleProject
import com.vgl.draw.animation.feature.editor.sampleVoice
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The time of the frames and of the sounds while the animation plays (plan T-035, section 4): 48 frames at 12 fps as
 * the design, so frame `i` (from 0) starts at `i * 1000 / 12` ms: 83, 166, ... 1000 for frame 13, 4000 for the end.
 */
class PlaybackTest {
    private val frames = sampleProject().frames
    private val timeline = PlaybackTimeline(frames, FrameRate.FPS_12)

    @Test
    fun timeline_lengthAndStarts() {
        assertEquals(48, timeline.size)
        assertEquals(4_000L, timeline.lengthMillis)
        assertEquals(0L, timeline.startMillis(0))
        assertEquals(83L, timeline.startMillis(1))
        assertEquals(1_000L, timeline.startMillis(12))
        assertEquals(4_000L, timeline.startMillis(48))
    }

    @Test
    fun position_fromFirstFrame_changesAtEachBeat() {
        assertEquals(
            PlaybackPosition(index = 0, pass = 0, atMillis = 0, untilChangeMillis = 83),
            timeline.position(0, 0),
        )
        assertEquals(PlaybackPosition(0, 0, 82, 1), timeline.position(0, 82))
        assertEquals(PlaybackPosition(1, 0, 83, 83), timeline.position(0, 83))
        assertEquals(PlaybackPosition(12, 0, 1_000, 83), timeline.position(0, 1_000))
    }

    @Test
    fun position_fromOpenFrame_startsThere() {
        // Frame 24 (index 23) starts at 1916 ms of the project; the next one at 2000.
        assertEquals(PlaybackPosition(23, 0, 1_916, 84), timeline.position(23, 0))
        assertEquals(PlaybackPosition(24, 0, 2_000, 83), timeline.position(23, 84))
    }

    @Test
    fun position_afterLastFrame_wrapsToFirst() {
        // Frame 47 (index 46) starts at 3833 ms; the project ends at 4000.
        assertEquals(PlaybackPosition(47, 0, 3_999, 1), timeline.position(46, 166))
        assertEquals(PlaybackPosition(0, 1, 0, 83), timeline.position(46, 167))
        assertEquals(PlaybackPosition(0, 2, 0, 83), timeline.position(46, 4_167))
        assertEquals(PlaybackPosition(5, 2, 416, 84), timeline.position(46, 4_583))
    }

    @Test
    fun position_countsHolds() {
        // At 6 fps: frame 2 held 3× starts at 166 ms and shows until 666 (three beats), the project ends at 833.
        val held = listOf(Frame(sampleFrameId(1)), Frame(sampleFrameId(2), hold = 3), Frame(sampleFrameId(3)))
        val heldTimeline = PlaybackTimeline(held, FrameRate.FPS_6)
        assertEquals(833L, heldTimeline.lengthMillis)
        assertEquals(PlaybackPosition(1, 0, 200, 466), heldTimeline.position(0, 200))
        assertEquals(PlaybackPosition(1, 0, 665, 1), heldTimeline.position(0, 665))
        assertEquals(PlaybackPosition(2, 0, 666, 167), heldTimeline.position(0, 666))
        // Control: without the hold, frame 3 shows from 333 ms.
        val plain = PlaybackTimeline(held.map { it.copy(hold = 1) }, FrameRate.FPS_6)
        assertEquals(2, plain.position(0, 400).index)
    }

    @Test
    fun position_atOtherFrameRates() {
        // 24 fps: frame 25 (index 24) shows at 1000 ms; 6 fps: frame 7 (index 6).
        assertEquals(24, PlaybackTimeline(frames, FrameRate.FPS_24).position(0, 1_000).index)
        assertEquals(6, PlaybackTimeline(frames, FrameRate.FPS_6).position(0, 1_000).index)
    }

    @Test
    fun sequence_countsFramesShownFromStart() {
        assertEquals(0L, timeline.sequence(46, timeline.position(46, 0)))
        assertEquals(1L, timeline.sequence(46, timeline.position(46, 100)))
        assertEquals(2L, timeline.sequence(46, timeline.position(46, 167)))
        assertEquals(55L, timeline.sequence(46, timeline.position(46, 4_583)))
        assertEquals(46, timeline.indexOf(46, 0))
        assertEquals(47, timeline.indexOf(46, 1))
        assertEquals(0, timeline.indexOf(46, 2))
        assertEquals(5, timeline.indexOf(46, 55))
    }

    @Test
    fun startIndex_isOpenFrame_orFirstAfterLast() {
        assertEquals(0, PlaybackTimeline.startIndex(0, 48))
        assertEquals(23, PlaybackTimeline.startIndex(23, 48))
        assertEquals(0, PlaybackTimeline.startIndex(47, 48))
        // One frame: it plays itself.
        assertEquals(0, PlaybackTimeline.startIndex(0, 1))
    }

    @Test
    fun heardAt_eachSoundFromWhereItIs() {
        // Music from 0 for 4 s; "Voice 1" from frame 8 (583 ms) for 1080 ms; "Boing" at frame 12 (916 ms) for 600 ms.
        val sounds = listOf(sampleMusic(), sampleVoice(), sampleEffect())
        assertEquals(
            listOf(
                SoundCue(sampleMusic().id, 1_000),
                SoundCue(sampleVoice().id, 417),
                SoundCue(sampleEffect().id, 84),
            ),
            PlaybackSounds.heardAt(sounds, frames, FrameRate.FPS_12, 1_000),
        )
        // "Boing" ended at 1516 ms.
        assertEquals(
            listOf(SoundCue(sampleMusic().id, 1_600), SoundCue(sampleVoice().id, 1_017)),
            PlaybackSounds.heardAt(sounds, frames, FrameRate.FPS_12, 1_600),
        )
        // A sound that starts right then is heard from its start; before it starts it is not.
        assertEquals(
            listOf(SoundCue(sampleMusic().id, 583), SoundCue(sampleVoice().id, 0)),
            PlaybackSounds.heardAt(sounds, frames, FrameRate.FPS_12, 583),
        )
        assertEquals(
            listOf(SoundCue(sampleMusic().id, 582)),
            PlaybackSounds.heardAt(sounds, frames, FrameRate.FPS_12, 582),
        )
    }

    @Test
    fun heardAt_soundOfMissingFrame_neverPlays() {
        val lost = sampleVoice().copy(startFrameId = sampleFrameId(99))
        assertEquals(emptyList<SoundCue>(), PlaybackSounds.heardAt(listOf(lost), frames, FrameRate.FPS_12, 1_000))
        assertEquals(
            emptyList<SoundCue>(),
            PlaybackSounds.begunBetween(listOf(lost), frames, FrameRate.FPS_12, 0, 4_000),
        )
        // Control: the same voice on a frame of the project plays.
        assertEquals(
            listOf(SoundCue(sampleVoice().id, 417)),
            PlaybackSounds.heardAt(listOf(sampleVoice()), frames, FrameRate.FPS_12, 1_000),
        )
    }

    @Test
    fun begunBetween_startsLateSoundsInStep() {
        val sounds = listOf(sampleMusic(), sampleVoice(), sampleEffect())
        // The voice begins at 583 ms: a tick at 600 starts it 17 ms in, as when frame 8 showed late.
        assertEquals(
            listOf(SoundCue(sampleVoice().id, 17)),
            PlaybackSounds.begunBetween(sounds, frames, FrameRate.FPS_12, 500, 600),
        )
        // The start is left out, the end counted: it is never started twice by two ticks.
        assertEquals(emptyList<SoundCue>(), PlaybackSounds.begunBetween(sounds, frames, FrameRate.FPS_12, 583, 600))
        assertEquals(
            listOf(SoundCue(sampleVoice().id, 0)),
            PlaybackSounds.begunBetween(sounds, frames, FrameRate.FPS_12, 500, 583),
        )
        // Voice and effect both begin between 500 and 1000 ms.
        assertEquals(
            listOf(SoundCue(sampleVoice().id, 417), SoundCue(sampleEffect().id, 84)),
            PlaybackSounds.begunBetween(sounds, frames, FrameRate.FPS_12, 500, 1_000),
        )
    }
}
