package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path

/** Draws a stroke with its brush. The stroke under the finger and the finished one go through the same steps. */
object StrokeRasterizer {
    private const val FULL_OPACITY = 100

    fun draw(canvas: Canvas, stroke: Stroke) {
        val brush = stroke.brush
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = brush.argb
            alpha = Color.alpha(brush.argb) * brush.opacityPercent.coerceIn(0, FULL_OPACITY) / FULL_OPACITY
            strokeWidth = brush.sizePx
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val points = stroke.points
        val first = points.first()
        // A tap often gives a few points at the same place: a path without length draws nothing.
        if (points.all { it.x == first.x && it.y == first.y }) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(first.x, first.y, brush.sizePx / 2f, paint)
            return
        }
        paint.style = Paint.Style.STROKE
        // Through the middle of each pair of points, bent at the points themselves: no corner shows at a point.
        val path = Path().apply {
            moveTo(first.x, first.y)
            points.zipWithNext { previous, next ->
                quadTo(previous.x, previous.y, (previous.x + next.x) / 2f, (previous.y + next.y) / 2f)
            }
            lineTo(points.last().x, points.last().y)
        }
        canvas.drawPath(path, paint)
    }
}
