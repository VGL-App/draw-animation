package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.feature.editor.sampleFrameId
import com.vgl.draw.animation.feature.editor.sampleProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The step of the history of frames added or taken out (plan T-030, section 4; spec editor, KB-11). */
class FramesStepTest {
    private val project = sampleProject(frameCount = 3)
    private val added = Frame(sampleFrameId(99))
    private val after = project.frames.take(2) + added + project.frames.drop(2)
    private val step = FramesStep(project.frames, after, sampleFrameId(2), added.id, "frames_add")

    @Test
    fun projectAfter_undoAndRedo_setFrames() {
        val redone = step.projectAfter(project, undo = false)
        assertEquals(after, redone.frames)
        assertEquals("nothing else changes", project.copy(frames = after), redone)
        assertEquals(project.frames, step.projectAfter(redone, undo = true).frames)
    }

    @Test
    fun wholeProjectStep_appliesWithoutFrame() {
        assertNull(step.frameId)
        assertTrue(step.undo(null))
        assertTrue(step.redo(null))
        assertEquals(sampleFrameId(2), step.current(undo = true))
        assertEquals(added.id, step.current(undo = false))
    }
}
