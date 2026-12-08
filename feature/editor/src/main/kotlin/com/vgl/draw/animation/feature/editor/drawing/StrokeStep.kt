package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Rect
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId

/** How far past the width of the brush a patch reaches: the pixels the smoothing of the edge may touch. */
internal const val PATCH_MARGIN_PX = 2

/**
 * A stroke drawn into the cell of [layerId] of frame [frameId]. [before] is what the cell showed under the stroke
 * before it was drawn.
 */
class StrokeStep(override val frameId: FrameId, val layerId: LayerId, val stroke: Stroke, val before: CellPatch) :
    EditorStep {
    override val label: String = "stroke"

    override fun undo(frame: FrameContent?): Boolean = false

    override fun redo(frame: FrameContent?): Boolean = false
}

/**
 * Draws [stroke] into the cell of [layerId], as [FrameContent.commit], and gives the step that takes it back. Null,
 * and nothing changes, when the stroke is wholly beside the canvas or the frame has no such layer.
 */
fun FrameContent.commitStep(layerId: LayerId, stroke: Stroke): StrokeStep? {
    commit(layerId, stroke)
    return null
}

/** The part of a canvas of [width] x [height] the stroke may change. */
internal fun Stroke.bounds(width: Int, height: Int): Rect = Rect()
