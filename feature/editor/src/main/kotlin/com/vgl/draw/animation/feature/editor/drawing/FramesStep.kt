package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Project

/**
 * Frames added, copied, pasted or deleted (spec editor, KB-9, KB-11): the project's frames went from [before] to
 * [after], and the frame open went from [currentBefore] to [currentAfter]. A step of the whole project: it changes the
 * project, not pixels, so it applies whatever frame is open, even none. The cells of a frame taken out stay on the
 * disk, so an undo after a save finds them again.
 */
class FramesStep(
    val before: List<Frame>,
    val after: List<Frame>,
    val currentBefore: FrameId,
    val currentAfter: FrameId,
    override val label: String,
) : EditorStep {
    override val frameId: FrameId? = null

    override fun undo(frame: FrameContent?): Boolean = true

    override fun redo(frame: FrameContent?): Boolean = true

    override fun projectAfter(project: Project, undo: Boolean): Project =
        project.copy(frames = if (undo) before else after)

    /** The frame open once the step was undone ([undo] true) or redone. */
    fun current(undo: Boolean): FrameId = if (undo) currentBefore else currentAfter
}
