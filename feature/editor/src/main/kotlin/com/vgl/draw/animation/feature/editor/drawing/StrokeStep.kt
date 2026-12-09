package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Rect
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import kotlin.math.ceil
import kotlin.math.floor

/** How far past the width of the brush a patch reaches: the pixels the smoothing of the edge may touch. */
internal const val PATCH_MARGIN_PX = 2

/**
 * A stroke drawn into the cell of [layerId] of frame [frameId]. [before] is what the cell showed under the stroke
 * before it was drawn: undo puts it back, redo draws the same stroke again, which gives the same pixels.
 */
class StrokeStep(override val frameId: FrameId, val layerId: LayerId, val stroke: Stroke, val before: CellPatch) :
    EditorStep {
    override val label: String = "stroke"

    override suspend fun prepare(codec: PatchCodec): Boolean = before.prepare(codec)

    override fun undo(frame: FrameContent?): Boolean {
        if (frame == null || frame.frameId != frameId) return false
        val cell = frame.layers.firstOrNull { it.layerId == layerId } ?: return false
        return before.restore(cell, frame.width, frame.height)
    }

    override fun redo(frame: FrameContent?): Boolean {
        if (frame == null || frame.frameId != frameId) return false
        return frame.commit(layerId, stroke)
    }

    override suspend fun pack(codec: PatchCodec) {
        before.pack(codec)
    }
}

/**
 * Draws [stroke] into the cell of [layerId], as [FrameContent.commit], and gives the step that takes it back. Null,
 * and nothing changes, when the stroke is wholly beside the canvas or the frame has no such layer.
 */
fun FrameContent.commitStep(layerId: LayerId, stroke: Stroke): StrokeStep? {
    val cell = layers.firstOrNull { it.layerId == layerId } ?: return null
    if (!stroke.touches(width, height)) return null
    val before = CellPatch.capture(cell, stroke.bounds(width, height), copyArea)
    if (!commit(layerId, stroke)) return null
    return StrokeStep(frameId, layerId, stroke, before)
}

/**
 * The part of a canvas of [width] x [height] the stroke may change: the box around its points, as far out as the
 * brush reaches ([reachPx], soft edge and square corners included) plus [PATCH_MARGIN_PX]. The curve the rasterizer
 * draws stays inside the box around the points, also after the stabilizer moved them.
 */
internal fun Stroke.bounds(width: Int, height: Int): Rect {
    val reach = brush.reachPx() + PATCH_MARGIN_PX
    return Rect(
        floor(points.minOf { it.x } - reach).toInt().coerceIn(0, width),
        floor(points.minOf { it.y } - reach).toInt().coerceIn(0, height),
        ceil(points.maxOf { it.x } + reach).toInt().coerceIn(0, width),
        ceil(points.maxOf { it.y } + reach).toInt().coerceIn(0, height),
    )
}
