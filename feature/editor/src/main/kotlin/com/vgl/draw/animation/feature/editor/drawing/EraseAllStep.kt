package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.FrameId

/**
 * One stroke of the eraser on every visible layer at once ("Erase on all layers", spec editor, KB-2): one step of the
 * history for the [steps] of its layers, bottom to top. Undo takes them back top to bottom, redo does them again
 * bottom to top. Each layer is applied even when another one cannot be (its layer is gone); the step applies when at
 * least one of them does.
 */
class EraseAllStep(override val frameId: FrameId, val steps: List<StrokeStep>) : EditorStep {
    override val label: String = "erase-all"

    override suspend fun prepare(codec: PatchCodec): Boolean {
        for (step in steps) {
            if (!step.prepare(codec)) return false
        }
        return true
    }

    override fun undo(frame: FrameContent?): Boolean = steps.asReversed().map { it.undo(frame) }.any { it }

    override fun redo(frame: FrameContent?): Boolean = steps.map { it.redo(frame) }.any { it }

    override suspend fun pack(codec: PatchCodec) {
        steps.forEach { it.pack(codec) }
    }
}

/**
 * Erases with [stroke] on every visible layer that has an image, as [commitStep] does on one, and gives the one step
 * that takes it all back. Null, and nothing changes, when no layer had anything there to erase.
 */
fun FrameContent.commitEraseAll(stroke: Stroke): EraseAllStep? {
    require(stroke.brush.erase) { "Only the eraser erases on all layers" }
    val steps = layers.filter { it.visible }.mapNotNull { commitStep(it.layerId, stroke) }
    return if (steps.isEmpty()) null else EraseAllStep(frameId, steps)
}
