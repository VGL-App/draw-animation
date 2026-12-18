package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.FrameId

/** Stub of step 3. */
class GroupStep(override val frameId: FrameId, val steps: List<EditorStep>, override val label: String = "mirror") :
    EditorStep {
    override fun undo(frame: FrameContent?): Boolean = false

    override fun redo(frame: FrameContent?): Boolean = false
}
