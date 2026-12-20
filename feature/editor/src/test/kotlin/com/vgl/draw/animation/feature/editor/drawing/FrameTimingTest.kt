package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import org.junit.Assert.assertEquals
import org.junit.Test

/** How long the frames of a project play (plan T-031, section 3.1; spec editor, KB-9). */
class FrameTimingTest {
    private fun frames(vararg holds: Int): List<Frame> = holds.mapIndexed { i, hold ->
        Frame(FrameId("00000000-0000-4000-8000-%012d".format(i)), hold = hold)
    }

    @Test
    fun playSeconds_designExample() {
        // "12 frames per second · 48 frames play in 4.0 s".
        assertEquals(4.0, playSeconds(frames(*IntArray(48) { 1 }), FrameRate.FPS_12), 1e-9)
    }

    @Test
    fun playSeconds_countsHolds() {
        // 3 frames, the middle one held 3×: 1 + 3 + 1 beats, at 6 fps 5 / 6 s.
        assertEquals(5.0 / 6.0, playSeconds(frames(1, 3, 1), FrameRate.FPS_6), 1e-9)
        // Control: the same frames without the hold play 3 beats.
        assertEquals(0.5, playSeconds(frames(1, 1, 1), FrameRate.FPS_6), 1e-9)
    }

    @Test
    fun playSeconds_everyRate() {
        val twelve = frames(*IntArray(12) { 1 })
        assertEquals(
            listOf(2.0, 1.5, 1.0, 0.8, 0.5, 0.4),
            FrameRate.entries.map { playSeconds(twelve, it) },
        )
    }

    @Test
    fun commonHold_sameOrNull() {
        val all = frames(2, 2, 3, 1)
        assertEquals(2, commonHold(all, setOf(all[0].id, all[1].id)))
        assertEquals(null, commonHold(all, setOf(all[1].id, all[2].id)))
        assertEquals(1, commonHold(all, setOf(all[3].id)))
        assertEquals(null, commonHold(all, emptySet()))
    }

    @Test
    fun withHold_onlyChosenFrames() {
        val all = frames(1, 1, 1, 4)
        val changed = withHold(all, setOf(all[1].id, all[3].id), 3)
        assertEquals(listOf(1, 3, 1, 3), changed.map { it.hold })
        assertEquals(all.map { it.id }, changed.map { it.id })
        // Out of the 1× to 4× of the sheet: brought into it.
        assertEquals(listOf(1, 4, 1, 4), withHold(all, setOf(all[1].id, all[3].id), 9).map { it.hold })
        assertEquals(listOf(1, 1, 1, 1), withHold(all, setOf(all[3].id), 0).map { it.hold })
    }
}
