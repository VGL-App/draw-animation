package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground

/**
 * One layer of the open frame. [bitmap] is null for an empty cell: the image, 8 MB at 1080p, is only made by the first
 * stroke. [edited] is true once a stroke was drawn on it since the frame was read.
 */
class LayerCell(val layerId: LayerId, val visible: Boolean, bitmap: Bitmap?) {
    var bitmap: Bitmap? = bitmap
        internal set
    var edited: Boolean = false
        internal set
}

/**
 * The open frame in memory: [layers] bottom to top over [background], [width] x [height] pixels of the canvas. Not a
 * data class: the images change in place, on the main thread, and two frames are the same only as the same object.
 * The images are never recycled: Compose may still draw the frame left behind once more.
 */
class FrameContent(
    val frameId: FrameId,
    val width: Int,
    val height: Int,
    val background: FrameBackground,
    val layers: List<LayerCell>,
) {
    /**
     * Draws [stroke] into the cell of [layerId]. False, and nothing changes, when the stroke is wholly beside the
     * canvas or the frame has no such layer.
     */
    @Suppress("UNUSED_PARAMETER")
    fun commit(layerId: LayerId, stroke: Stroke): Boolean = false

    /**
     * Draws the frame at its own size, inside its own rectangle: the background, the visible layers, and [live], the
     * stroke under the finger, right above the layer [activeLayer] it will be drawn into.
     */
    @Suppress("UNUSED_PARAMETER")
    fun draw(canvas: Canvas, activeLayer: LayerId, live: Stroke?) {
        // Written after the tests (plan T-019, section 3.1).
    }
}
