package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor

/**
 * One place a finger went through, in pixels of the project's canvas, from its top left corner. [pressure] is from 0
 * to 1: the pressure of a stylus, always 1 for a finger ([pointerPressure]).
 */
data class StrokePoint(val x: Float, val y: Float, val pressure: Float)

/** The brushes of the drawing screen, in the order of the "Brush" sheet (spec editor, KB-2). */
enum class BrushKind {
    PENCIL,
    INK,
    MARKER,
    AIRBRUSH,
    SOFT,
    PIXEL,
    CALLIGRAPHY,
    CHALK,
    WATERCOLOR,
    GLOW,
    GRAIN,
    SPRAY,
}

/** The four pro brushes, opened together by one rewarded ad for 24 hours (spec editor, KB-3). */
internal val ProBrushes = setOf(BrushKind.WATERCOLOR, BrushKind.GLOW, BrushKind.GRAIN, BrushKind.SPRAY)

/** Whether this brush is one of the pro brushes, locked until the pack is opened (spec editor, KB-3). */
val BrushKind.pro: Boolean get() = this in ProBrushes

/**
 * How a stroke is drawn: [sizePx] is the width in pixels of the canvas, [opacityPercent] from 0 to 100.
 * [stabilizerPercent] from 0 to 100 smooths the points before drawing ([stabilize]); [pressure] makes the width follow
 * [StrokePoint.pressure]. [erase] makes the stroke clear the pixels under it instead of painting: [kind], [argb] and
 * [opacityPercent] are then not read, and [softnessPercent] from 0 to 100 softens the edge of the eraser.
 */
data class BrushSpec(
    val kind: BrushKind,
    val sizePx: Float,
    val argb: Int,
    val opacityPercent: Int,
    val stabilizerPercent: Int = 0,
    val pressure: Boolean = false,
    val erase: Boolean = false,
    val softnessPercent: Int = 0,
)

/** A line drawn without lifting the finger: at least one point. */
data class Stroke(val brush: BrushSpec, val points: List<StrokePoint>) {
    init {
        require(points.isNotEmpty()) { "A stroke has at least one point" }
    }

    /** Whether any part of the stroke, as far as its brush reaches ([reachPx]), is on a canvas of [width] x [height]. */
    fun touches(width: Int, height: Int): Boolean {
        val reach = brush.reachPx()
        return points.maxOf { it.x } + reach > 0f &&
            points.minOf { it.x } - reach < width &&
            points.maxOf { it.y } + reach > 0f &&
            points.minOf { it.y } - reach < height
    }
}

/** The brush and the eraser before the user changes anything. */
object EditorBrushDefaults {
    const val PENCIL_SIZE_PX = 8f

    /** The eraser of the design: 24 px, hard edge (spec editor, KB-2). */
    const val ERASER_SIZE_PX = 24f

    private const val ERASER_ARGB = 0xFF000000.toInt()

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

    /** An eraser [sizePx] wide, its edge [softnessPercent] soft; its color is never read. */
    fun eraser(sizePx: Float = ERASER_SIZE_PX, softnessPercent: Int = 0): BrushSpec = BrushSpec(
        kind = BrushKind.PENCIL,
        sizePx = sizePx,
        argb = ERASER_ARGB,
        opacityPercent = 100,
        erase = true,
        softnessPercent = softnessPercent,
    )
}
