package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import kotlin.math.roundToInt

/**
 * Draws a stroke with its brush (plan T-022, section 3.1). The stroke under the finger and the finished one go through
 * the same steps, and the same stroke always gives the same pixels: a redo draws it again.
 *
 * A stroke of one width all along is one path through the middle of each pair of points, as the pencil of T-019 drew
 * it; a width that follows the pressure, a flat tip or a grain draws segment by segment, inside a layer of its own when
 * the stroke is not opaque, so the segments do not darken where they overlap. The eraser clears pixels the same way.
 */
object StrokeRasterizer {
    private const val FULL_OPACITY = 100
    private const val OPAQUE = 255

    /** Half the width of the flat tip, across and along x and y: the tip is held at 45 degrees. */
    private const val FLAT_NIB = 0.7071f

    /** The thinnest a flat tip draws, along its own angle. */
    private const val HAIRLINE = 1f

    /** The grain: the opacity of a segment of chalk goes from this part to the whole of the stroke's. */
    private const val GRAIN_MIN = 0.55f

    fun draw(canvas: Canvas, stroke: Stroke) {
        val brush = stroke.brush
        val profile = brush.profile()
        val paint = paintFor(brush, profile)
        val raw = stroke.points
        val first = raw.first()
        // A tap often gives a few points at the same place: a path without length draws nothing.
        if (raw.all { it.x == first.x && it.y == first.y }) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(first.x, first.y, widthAt(brush, profile, first.pressure) / 2f, paint)
            return
        }
        paint.style = Paint.Style.STROKE
        val points = stabilize(raw, brush.stabilizerPercent).let { smoothed ->
            if (profile.antiAlias) smoothed else smoothed.map { it.copy(x = snap(it.x), y = snap(it.y)) }
        }
        val widths = points.map { widthAt(brush, profile, it.pressure) }
        val sameWidth = widths.all { it == widths.first() }
        if (sameWidth && profile.nib != Nib.FLAT && !profile.grain) {
            paint.strokeWidth = widths.first()
            canvas.drawPath(smoothPath(points), paint)
            return
        }
        drawSegments(canvas, stroke, points, widths, profile, paint)
    }

    private fun paintFor(brush: BrushSpec, profile: BrushProfile): Paint =
        Paint(if (profile.antiAlias) Paint.ANTI_ALIAS_FLAG else 0).apply {
            color = brush.argb
            alpha = if (brush.erase) {
                OPAQUE
            } else {
                val opacity = brush.opacityPercent.coerceIn(0, FULL_OPACITY)
                (Color.alpha(brush.argb) * opacity / FULL_OPACITY * profile.alphaFactor).roundToInt()
            }
            strokeWidth = brush.sizePx
            strokeCap = if (profile.nib == Nib.ROUND) Paint.Cap.ROUND else Paint.Cap.SQUARE
            strokeJoin = Paint.Join.ROUND
            if (brush.erase) xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            if (profile.blurFraction > 0f) {
                maskFilter = BlurMaskFilter(profile.blurFraction * brush.sizePx, BlurMaskFilter.Blur.NORMAL)
            }
        }

    /** The width at a point: the size, or a part of it down to `minPressureWidth` when the brush follows pressure. */
    private fun widthAt(brush: BrushSpec, profile: BrushProfile, pressure: Float): Float {
        if (!brush.pressure || pressure >= 1f || profile.minPressureWidth >= 1f) return brush.sizePx
        val part = profile.minPressureWidth + (1f - profile.minPressureWidth) * pressure.coerceIn(0f, 1f)
        return brush.sizePx * part
    }

    /** The middle of a pixel: a brush without smoothing of its edge then covers whole pixels. */
    private fun snap(value: Float): Float = value.roundToInt() + 0.5f

    /** Through the middle of each pair of points, bent at the points themselves: no corner shows at a point. */
    private fun smoothPath(points: List<StrokePoint>): Path = Path().apply {
        val first = points.first()
        moveTo(first.x, first.y)
        points.zipWithNext { previous, next ->
            quadTo(previous.x, previous.y, (previous.x + next.x) / 2f, (previous.y + next.y) / 2f)
        }
        lineTo(points.last().x, points.last().y)
    }

    private fun drawSegments(
        canvas: Canvas,
        stroke: Stroke,
        points: List<StrokePoint>,
        widths: List<Float>,
        profile: BrushProfile,
        paint: Paint,
    ) {
        val strokeAlpha = paint.alpha
        val layered = !stroke.brush.erase && strokeAlpha < OPAQUE
        val saved = if (layered) {
            val box = stroke.bounds(Int.MAX_VALUE, Int.MAX_VALUE)
            canvas.saveLayerAlpha(RectF(box), strokeAlpha)
        } else {
            -1
        }
        val segmentAlpha = if (layered) OPAQUE else strokeAlpha
        for (index in 0 until points.lastIndex) {
            val from = points[index]
            val to = points[index + 1]
            val width = (widths[index] + widths[index + 1]) / 2f
            paint.alpha = if (profile.grain) (segmentAlpha * grain(index)).roundToInt() else segmentAlpha
            if (profile.nib == Nib.FLAT) {
                drawFlatSegment(canvas, from, to, width, paint)
            } else {
                paint.strokeWidth = width
                canvas.drawLine(from.x, from.y, to.x, to.y, paint)
            }
        }
        paint.alpha = strokeAlpha
        if (saved >= 0) canvas.restoreToCount(saved)
    }

    /** The four corners the flat tip sweeps from [from] to [to], filled, and a hairline where they meet. */
    private fun drawFlatSegment(canvas: Canvas, from: StrokePoint, to: StrokePoint, width: Float, paint: Paint) {
        val dx = width / 2f * FLAT_NIB
        val dy = width / 2f * FLAT_NIB
        val sweep = Path().apply {
            moveTo(from.x + dx, from.y + dy)
            lineTo(to.x + dx, to.y + dy)
            lineTo(to.x - dx, to.y - dy)
            lineTo(from.x - dx, from.y - dy)
            close()
        }
        paint.style = Paint.Style.FILL
        canvas.drawPath(sweep, paint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = HAIRLINE
        canvas.drawLine(from.x, from.y, to.x, to.y, paint)
    }

    /** A part from [GRAIN_MIN] to 1 that only depends on the number of the segment: the same stroke, the same grain. */
    private fun grain(index: Int): Float {
        var hash = index * -0x61c88647
        hash = hash xor (hash ushr 15)
        hash *= 0x2c1b3c6d
        hash = hash xor (hash ushr 12)
        val unit = (hash and 0xFFFF) / 65535f
        return GRAIN_MIN + (1f - GRAIN_MIN) * unit
    }
}
