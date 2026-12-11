package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect

/** The shapes of the "Shape" sheet, in its order (spec editor, KB-5). */
enum class ShapeKind {
    LINE,
    RECTANGLE,
    ELLIPSE,
    ARROW,
    ;

    /** Whether the shape has an inside that "Fill shape" can fill. */
    val closed: Boolean get() = false
}

/**
 * How a shape is drawn: [kind], a line [strokePx] pixels of the canvas wide, in [argb], and with [filled] its inside
 * in the same color (a line or an arrow has none).
 */
data class ShapeSpec(val kind: ShapeKind, val strokePx: Float, val argb: Int, val filled: Boolean)

/** One drag of the shape tool, from [start] to [end], in pixels of the canvas. */
data class ShapeDrag(val start: PointF, val end: PointF) {
    /** Too short on both axes to be a shape: a tap, or a finger that hardly moved. */
    val tooShort: Boolean get() = false

    companion object {
        const val MIN_DRAG_PX = 2f
    }
}

/** The outline of the shape of [spec] for [drag]: the line, the box, the ellipse in the box, or the arrow. */
fun shapePath(spec: ShapeSpec, drag: ShapeDrag): Path = Path()

/** The length of each wing of an arrow head: four widths of its line, at least 12 px. */
fun arrowHead(strokePx: Float): Float = 0f

/**
 * The pixels of a canvas of [width] x [height] the shape may change: the box of the drag, as far out as half its
 * line, the arrow head and [PATCH_MARGIN_PX]. Empty when it lies wholly beside the canvas.
 */
fun shapeBounds(spec: ShapeSpec, drag: ShapeDrag, width: Int, height: Int): Rect = Rect()

/** Draws the shape of [spec] for [drag]: smoothed edges, round ends and corners; the inside first when filled. */
fun Canvas.drawShape(spec: ShapeSpec, drag: ShapeDrag) {
}
