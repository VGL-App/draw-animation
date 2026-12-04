package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor

/**
 * One place a finger went through, in pixels of the project's canvas, from its top left corner. [pressure] is kept for
 * the brushes that follow it (T-022); the pencil of this version does not read it.
 */
data class StrokePoint(val x: Float, val y: Float, val pressure: Float)

/** The brushes of the drawing screen. */
enum class BrushKind {
    PENCIL,
}

/** How a stroke is drawn: [sizePx] is the width in pixels of the canvas, [opacityPercent] from 0 to 100. */
data class BrushSpec(val kind: BrushKind, val sizePx: Float, val argb: Int, val opacityPercent: Int)

/** A line drawn without lifting the finger: at least one point. */
data class Stroke(val brush: BrushSpec, val points: List<StrokePoint>) {
    init {
        require(points.isNotEmpty()) { "A stroke has at least one point" }
    }

    /** Whether any part of the stroke, as wide as its brush, is on a canvas of [width] x [height]. */
    fun touches(width: Int, height: Int): Boolean {
        val reach = brush.sizePx / 2f
        return points.maxOf { it.x } + reach > 0f &&
            points.minOf { it.x } - reach < width &&
            points.maxOf { it.y } + reach > 0f &&
            points.minOf { it.y } - reach < height
    }
}

/** The brush of this version, until the brush has settings (T-022). */
object EditorBrushDefaults {
    const val PENCIL_SIZE_PX = 8f

    /** The blue of the color swatch; white on a project whose background is that blue. */
    fun pencil(background: Background): BrushSpec = BrushSpec(
        kind = BrushKind.PENCIL,
        sizePx = PENCIL_SIZE_PX,
        argb = if (background == Background.Solid(BackgroundColor.BLUE)) {
            ProjectBackgroundColors.WHITE
        } else {
            ProjectBackgroundColors.BLUE
        },
        opacityPercent = 100,
    )
}
