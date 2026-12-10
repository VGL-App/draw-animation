package com.vgl.draw.animation.feature.editor.drawing

/** The shape of the tip of a brush. */
internal enum class Nib {
    ROUND,
    SQUARE,

    /** A flat pen held at 45 degrees: thick across that angle, thin along it. */
    FLAT,
}

/**
 * How a kind of brush draws (plan T-022, section 3.1). [blurFraction] times the size is the radius of the soft edge,
 * 0 for a hard edge. [alphaFactor] multiplies the opacity of the whole stroke. [minPressureWidth] is the part of the
 * size drawn at no pressure, 1 when the brush does not follow pressure. [grain] changes the opacity from one segment to
 * the next, always the same way for the same points, so a redo gives the same pixels.
 */
internal data class BrushProfile(
    val blurFraction: Float = 0f,
    val alphaFactor: Float = 1f,
    val nib: Nib = Nib.ROUND,
    val antiAlias: Boolean = true,
    val minPressureWidth: Float = 0.5f,
    val grain: Boolean = false,
)

internal fun BrushKind.profile(): BrushProfile = when (this) {
    BrushKind.PENCIL -> BrushProfile()
    BrushKind.INK -> BrushProfile(minPressureWidth = 0.15f)
    BrushKind.MARKER -> BrushProfile(alphaFactor = 0.6f, nib = Nib.SQUARE, minPressureWidth = 1f)
    BrushKind.AIRBRUSH -> BrushProfile(blurFraction = 0.5f, alphaFactor = 0.35f)
    BrushKind.SOFT -> BrushProfile(blurFraction = 0.25f)
    BrushKind.PIXEL -> BrushProfile(nib = Nib.SQUARE, antiAlias = false, minPressureWidth = 1f)
    BrushKind.CALLIGRAPHY -> BrushProfile(nib = Nib.FLAT)
    BrushKind.CHALK -> BrushProfile(alphaFactor = 0.85f, grain = true)
    BrushKind.WATERCOLOR -> BrushProfile(blurFraction = 0.15f, alphaFactor = 0.45f)
    BrushKind.GLOW -> BrushProfile(blurFraction = 0.6f, alphaFactor = 0.9f, minPressureWidth = 1f)
    BrushKind.GRAIN -> BrushProfile(alphaFactor = 0.7f, grain = true, minPressureWidth = 0.3f)
    BrushKind.SPRAY -> BrushProfile(blurFraction = 0.35f, alphaFactor = 0.5f, grain = true, minPressureWidth = 1f)
}

/** The eraser: round, whatever its kind says, and hard unless its softness blurs the edge. */
internal val EraserProfile = BrushProfile(minPressureWidth = 1f)

/** The radius of the soft edge of the eraser at 100 % softness, as a part of its size (plan T-060, section 3.1). */
private const val MAX_ERASER_BLUR = 0.25f

internal fun BrushSpec.profile(): BrushProfile = if (erase) {
    EraserProfile.copy(blurFraction = MAX_ERASER_BLUR * softnessPercent.coerceIn(0, 100) / 100f)
} else {
    kind.profile()
}

/** How much farther than half the size a square or flat tip reaches: its corner, at most the diagonal. */
private const val CORNER_REACH = 1.42f

/**
 * How far from its points the stroke can change pixels: half the size, to the corner of a square or flat tip, plus
 * twice the radius of the soft edge (a blur still shows faintly that far out, plan T-022, section 4.1).
 */
fun BrushSpec.reachPx(): Float {
    val profile = profile()
    val half = sizePx / 2f * (if (profile.nib == Nib.ROUND) 1f else CORNER_REACH)
    return half + 2f * profile.blurFraction * sizePx
}

/** The most the stabilizer pulls a point back toward the line drawn so far, at 100 %. */
private const val MAX_SMOOTHING = 0.9f

/**
 * The points of a stroke smoothed by [percent] (0 to 100): each point moves toward the one before it, already
 * smoothed, by `1 - 0.9 * percent / 100` of the way. The first and last points stay where they are, so a stroke ends
 * under the finger, and every point keeps its pressure. At 0 the same list comes back.
 */
fun stabilize(points: List<StrokePoint>, percent: Int): List<StrokePoint> {
    if (percent <= 0 || points.size < 3) return points
    val follow = 1f - MAX_SMOOTHING * percent.coerceAtMost(100) / 100f
    val smoothed = ArrayList<StrokePoint>(points.size)
    var previous = points.first()
    smoothed += previous
    for (index in 1 until points.lastIndex) {
        val point = points[index]
        previous = StrokePoint(
            x = previous.x + follow * (point.x - previous.x),
            y = previous.y + follow * (point.y - previous.y),
            pressure = point.pressure,
        )
        smoothed += previous
    }
    smoothed += points.last()
    return smoothed
}

/**
 * The pressure a point keeps: a stylus gives its own, from 0 to 1; a finger or a mouse always 1, as many devices report
 * the "pressure" of a finger from how much of it touches.
 */
fun pointerPressure(stylus: Boolean, pressure: Float): Float = if (stylus) pressure.coerceIn(0f, 1f) else 1f
