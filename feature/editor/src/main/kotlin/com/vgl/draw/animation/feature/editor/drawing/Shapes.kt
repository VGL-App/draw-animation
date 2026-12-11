package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** The shapes of the "Shape" sheet, in its order (spec editor, KB-5). */
enum class ShapeKind {
    LINE,
    RECTANGLE,
    ELLIPSE,
    ARROW,
    ;

    /** Whether the shape has an inside that "Fill shape" can fill. */
    val closed: Boolean get() = this == RECTANGLE || this == ELLIPSE
}

/**
 * How a shape is drawn: [kind], a line [strokePx] pixels of the canvas wide, in [argb], and with [filled] its inside
 * in the same color (a line or an arrow has none).
 */
data class ShapeSpec(val kind: ShapeKind, val strokePx: Float, val argb: Int, val filled: Boolean)

/** One drag of the shape tool, from [start] to [end], in pixels of the canvas. */
data class ShapeDrag(val start: PointF, val end: PointF) {
    /** Too short on both axes to be a shape: a tap, or a finger that hardly moved. */
    val tooShort: Boolean get() = abs(end.x - start.x) < MIN_DRAG_PX && abs(end.y - start.y) < MIN_DRAG_PX

    companion object {
        const val MIN_DRAG_PX = 2f
    }
}

/** The outline of the shape of [spec] for [drag]: the line, the box, the ellipse in the box, or the arrow. */
fun shapePath(spec: ShapeSpec, drag: ShapeDrag): Path {
    val (a, b) = drag
    val path = Path()
    when (spec.kind) {
        ShapeKind.LINE -> {
            path.moveTo(a.x, a.y)
            path.lineTo(b.x, b.y)
        }
        ShapeKind.RECTANGLE -> path.addRect(box(drag), Path.Direction.CW)
        ShapeKind.ELLIPSE -> path.addOval(box(drag), Path.Direction.CW)
        ShapeKind.ARROW -> {
            path.moveTo(a.x, a.y)
            path.lineTo(b.x, b.y)
            val head = arrowHead(spec.strokePx)
            val angle = atan2(b.y - a.y, b.x - a.x)
            for (side in listOf(-1, 1)) {
                val wing = angle + Math.PI.toFloat() + side * ARROW_WING_RADIANS
                path.moveTo(b.x, b.y)
                path.lineTo(b.x + head * cos(wing), b.y + head * sin(wing))
            }
        }
    }
    return path
}

/** The length of each wing of an arrow head: four widths of its line, at least [MIN_ARROW_HEAD_PX]. */
fun arrowHead(strokePx: Float): Float = max(ARROW_HEAD_WIDTHS * strokePx, MIN_ARROW_HEAD_PX)

/**
 * The pixels of a canvas of [width] x [height] the shape may change: the box of the drag, as far out as half its
 * line, the arrow head and [PATCH_MARGIN_PX]. Empty when it lies wholly beside the canvas.
 */
fun shapeBounds(spec: ShapeSpec, drag: ShapeDrag, width: Int, height: Int): Rect {
    val reach =
        spec.strokePx / 2f + PATCH_MARGIN_PX + if (spec.kind == ShapeKind.ARROW) arrowHead(spec.strokePx) else 0f
    val box = box(drag)
    val rect = Rect(
        floor(box.left - reach).toInt(),
        floor(box.top - reach).toInt(),
        ceil(box.right + reach).toInt(),
        ceil(box.bottom + reach).toInt(),
    )
    if (!rect.intersect(0, 0, width, height)) rect.setEmpty()
    return rect
}

/** Draws the shape of [spec] for [drag]: smoothed edges, round ends and corners; the inside first when filled. */
fun Canvas.drawShape(spec: ShapeSpec, drag: ShapeDrag) {
    if (SKELETON) return
    val path = shapePath(spec, drag)
    if (spec.filled && spec.kind.closed) {
        drawPath(
            path,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = spec.argb
                style = Paint.Style.FILL
            },
        )
    }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = spec.argb
        style = Paint.Style.STROKE
        strokeWidth = spec.strokePx
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    drawPath(path, line)
}

private fun box(drag: ShapeDrag): RectF = RectF(
    min(drag.start.x, drag.end.x),
    min(drag.start.y, drag.end.y),
    max(drag.start.x, drag.end.x),
    max(drag.start.y, drag.end.y),
)

private const val ARROW_HEAD_WIDTHS = 4f
private const val MIN_ARROW_HEAD_PX = 12f
private const val ARROW_WING_RADIANS = (Math.PI / 6).toFloat()
