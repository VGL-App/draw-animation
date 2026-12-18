package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** What a finger landing on the canvas touches of the ruler: nothing, its middle (moves it) or an end (turns it). */
enum class RulerHit { NONE, MOVE, ROTATE }

/**
 * The ruler of the menu of "more" (spec editor, KB-5, criterion 5): a straight band centered at ([cx], [cy]), in
 * pixels of the canvas, turned [angleDegrees] clockwise from the horizontal, as `Canvas.rotate` turns. Its length and
 * thickness follow the width of the canvas ([length], [thickness]), so it looks the same at every resolution. It only
 * guides strokes: it is never drawn into a layer, so it is not in the exported file.
 */
data class Ruler(val cx: Float, val cy: Float, val angleDegrees: Float) {
    companion object {
        /**
         * Where the ruler starts on a canvas of [width] x [height] (design/context/EditorScreen_ruler_light.md: a band
         * of 320 x 32 dp of the 288 dp canvas, turned 18 degrees, its middle at 45.5 % and 77 % of the canvas).
         */
        fun default(width: Int, height: Int): Ruler =
            Ruler(width * DEFAULT_X_SHARE, height * DEFAULT_Y_SHARE, DEFAULT_ANGLE_DEGREES)

        fun length(width: Int): Float = width * LENGTH_SHARE

        fun thickness(width: Int): Float = width * THICKNESS_SHARE

        /** The corner of the band, 6 dp of the design's 288 dp canvas. */
        fun corner(width: Int): Float = width * CORNER_SHARE

        private const val LENGTH_SHARE = 320f / 288f
        private const val THICKNESS_SHARE = 32f / 288f
        private const val CORNER_SHARE = 6f / 288f
        private const val DEFAULT_X_SHARE = 0.455f
        private const val DEFAULT_Y_SHARE = 0.77f
        private const val DEFAULT_ANGLE_DEGREES = 18f
    }
}

/** The middle 60 % of the length moves the ruler; the 20 % at each end turns it. */
private const val MOVE_HALF_SHARE = 0.3f
private const val FULL_TURN = 360f

/** Along the ruler ([first]) and across it ([second]) for the point ([x], [y]) of the canvas, from its middle. */
private fun Ruler.local(x: Float, y: Float): Pair<Float, Float> {
    val radians = Math.toRadians(angleDegrees.toDouble())
    val c = cos(radians).toFloat()
    val s = sin(radians).toFloat()
    val dx = x - cx
    val dy = y - cy
    return (dx * c + dy * s) to (-dx * s + dy * c)
}

/**
 * What of the ruler is at ([x], [y]) of a canvas of [width] x [height]. Nothing beside the canvas: the ruler is cut at
 * its edge there and cannot be seen.
 */
fun Ruler.hit(x: Float, y: Float, width: Int, height: Int): RulerHit {
    if (x < 0f || x > width || y < 0f || y > height) return RulerHit.NONE
    val (u, v) = local(x, y)
    val length = Ruler.length(width)
    return when {
        abs(v) > Ruler.thickness(width) / 2f || abs(u) > length / 2f -> RulerHit.NONE
        abs(u) > MOVE_HALF_SHARE * length -> RulerHit.ROTATE
        else -> RulerHit.MOVE
    }
}

/**
 * [points] put on the edge of the ruler nearest the first of them: each keeps its place along the ruler and its
 * pressure, so the stroke becomes a straight line on that edge. A first point on the middle line takes the edge above.
 */
fun Ruler.snap(points: List<StrokePoint>, width: Int): List<StrokePoint> {
    val first = points.firstOrNull() ?: return points
    val half = Ruler.thickness(width) / 2f
    val edge = if (local(first.x, first.y).second > 0f) half else -half
    val radians = Math.toRadians(angleDegrees.toDouble())
    val c = cos(radians).toFloat()
    val s = sin(radians).toFloat()
    return points.map {
        val u = local(it.x, it.y).first
        StrokePoint(cx + u * c - edge * s, cy + u * s + edge * c, it.pressure)
    }
}

/**
 * The ruler moved by ([dx], [dy]) pixels of a canvas of [width] x [height]. Its middle stays on the canvas: a ruler
 * moved out of sight would still take every stroke to its edge.
 */
fun Ruler.moved(dx: Float, dy: Float, width: Int, height: Int): Ruler =
    copy(cx = (cx + dx).coerceIn(0f, width.toFloat()), cy = (cy + dy).coerceIn(0f, height.toFloat()))

/** The ruler turned around its middle as a finger went from ([fromX], [fromY]) to ([toX], [toY]); in [0, 360). */
fun Ruler.rotated(fromX: Float, fromY: Float, toX: Float, toY: Float): Ruler {
    val from = atan2(fromY - cy, fromX - cx)
    val to = atan2(toY - cy, toX - cx)
    val angle = angleDegrees + Math.toDegrees((to - from).toDouble()).toFloat()
    return copy(angleDegrees = ((angle % FULL_TURN) + FULL_TURN) % FULL_TURN)
}

/** Draws [ruler] on a canvas [width] pixels wide: the band in [fillArgb], its outline [lineWidthPx] wide in [lineArgb]. */
fun Canvas.drawRuler(ruler: Ruler, width: Int, fillArgb: Int, lineArgb: Int, lineWidthPx: Float) {
    val halfLength = Ruler.length(width) / 2f
    val halfThickness = Ruler.thickness(width) / 2f
    val band = RectF(-halfLength, -halfThickness, halfLength, halfThickness)
    val corner = Ruler.corner(width)
    val saved = save()
    try {
        translate(ruler.cx, ruler.cy)
        rotate(ruler.angleDegrees)
        drawRoundRect(band, corner, corner, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = fillArgb })
        drawRoundRect(
            band,
            corner,
            corner,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = lineWidthPx
                color = lineArgb
            },
        )
    } finally {
        restoreToCount(saved)
    }
}
