package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint

/**
 * The stroke mirrored across the middle of a canvas [width] pixels wide (spec editor, KB-5, criterion 6): each point
 * at `width - x`, the same height, pressure and brush.
 */
fun Stroke.mirrored(width: Int): Stroke = copy(points = points.map { it.copy(x = width - it.x) })

/**
 * The axis of symmetry: a dashed line down the middle of a canvas of [width] x [height], [lineWidthPx] wide in [argb],
 * dashes of [dashPx] with gaps of [gapPx]. Never drawn into a layer.
 */
fun Canvas.drawSymmetryAxis(width: Int, height: Int, argb: Int, lineWidthPx: Float, dashPx: Float, gapPx: Float) {
    val x = width / 2f
    drawLine(
        x,
        0f,
        x,
        height.toFloat(),
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = lineWidthPx
            color = argb
            pathEffect = DashPathEffect(floatArrayOf(dashPx, gapPx), 0f)
        },
    )
}
