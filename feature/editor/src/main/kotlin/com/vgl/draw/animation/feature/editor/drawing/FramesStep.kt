package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Project

/**
 * Frames added, copied, pasted or deleted (spec editor, KB-9, KB-11): the project's frames went from [before] to
 * [after], and the frame open went from [currentBefore] to [currentAfter]. A step of the whole project: it changes the
 * project, not pixels, so it applies whatever frame is open, even none. The cells of a frame taken out stay on the
 * disk, so an undo after a save finds them again.
 *
 * [turnedCameraOn]: the edit of a camera key that also turned the camera on (plan T-037): an undo turns it off again, so
 * the animation plays and exports as before the edit.
 */
class FramesStep(
    val before: List<Frame>,
    val after: List<Frame>,
    val currentBefore: FrameId,
    val currentAfter: FrameId,
    override val label: String,
    val turnedCameraOn: Boolean = false,
) : EditorStep {
    override val frameId: FrameId? = null

    override fun undo(frame: FrameContent?): Boolean = true

    override fun redo(frame: FrameContent?): Boolean = true

    override fun projectAfter(project: Project, undo: Boolean): Project = project.copy(
        frames = if (undo) before else after,
        camera = if (turnedCameraOn) CameraSettings(enabled = !undo) else project.camera,
    )

    /** The frame open once the step was undone ([undo] true) or redone. */
    fun current(undo: Boolean): FrameId = if (undo) currentBefore else currentAfter
}
