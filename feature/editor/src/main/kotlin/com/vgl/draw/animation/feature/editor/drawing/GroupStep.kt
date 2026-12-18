package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.FrameId

/**
 * Several steps done together, one step of the history: a stroke and its mirror while symmetry is on (spec editor,
 * KB-5, criterion 6). [steps] are in the order they were applied: undo takes them back last first, so where they
 * overlap each puts back what was under it; redo does them again first first. The group applies when at least one of
 * its steps does.
 */
class GroupStep(override val frameId: FrameId, val steps: List<EditorStep>, override val label: String = "mirror") :
    EditorStep {
    override suspend fun prepare(codec: PatchCodec): Boolean {
        for (step in steps) {
            if (!step.prepare(codec)) return false
        }
        return true
    }

    override suspend fun prepareRedo(codec: PatchCodec): Boolean {
        for (step in steps) {
            if (!step.prepareRedo(codec)) return false
        }
        return true
    }

    override fun undo(frame: FrameContent?): Boolean = steps.asReversed().map { it.undo(frame) }.any { it }

    override fun redo(frame: FrameContent?): Boolean = steps.map { it.redo(frame) }.any { it }

    override suspend fun pack(codec: PatchCodec) {
        steps.forEach { it.pack(codec) }
    }
}
