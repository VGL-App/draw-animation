package com.vgl.draw.animation.feature.editor.drawing

// Empty skeleton of plan T-022, step 3: every brush is the pencil, no smoothing, no pressure.

/** The shape of the tip of a brush. */
internal enum class Nib {
    ROUND,
    SQUARE,

    /** A flat pen held at 45 degrees: thick across that angle, thin along it. */
    FLAT,
}

internal data class BrushProfile(
    val blurFraction: Float = 0f,
    val alphaFactor: Float = 1f,
    val nib: Nib = Nib.ROUND,
    val antiAlias: Boolean = true,
    val minPressureWidth: Float = 0.5f,
    val grain: Boolean = false,
)

internal fun BrushKind.profile(): BrushProfile = BrushProfile()

internal fun BrushSpec.profile(): BrushProfile = kind.profile()

fun BrushSpec.reachPx(): Float = sizePx / 2f

fun stabilize(points: List<StrokePoint>, percent: Int): List<StrokePoint> = points

fun pointerPressure(stylus: Boolean, pressure: Float): Float = pressure
