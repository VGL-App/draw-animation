package com.vgl.draw.animation.feature.editor

import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults

/**
 * The brush as the "Brush" sheet sets it (spec editor, KB-2): one size, opacity and stabilizer for every kind of
 * brush. The size is in pixels of the canvas, as the strokes of T-019. Kept for the opening only (saved state), never
 * in the project or on the device.
 */
data class BrushSettings(
    val kind: BrushKind = BrushKind.PENCIL,
    val sizePx: Int = EditorBrushDefaults.PENCIL_SIZE_PX.toInt(),
    val opacityPercent: Int = ToolLimits.MAX_PERCENT,
    val stabilizerPercent: Int = DEFAULT_STABILIZER_PERCENT,
) {
    private companion object {
        /** The design's "Stabilizer" (design/context/EditorScreen_tool-brush_light.md). */
        const val DEFAULT_STABILIZER_PERCENT = 30
    }
}

/** The eraser: the design's 24 px, hard edge, the selected layer only, until the "Eraser" sheet (T-060). */
data class EraserSettings(val sizePx: Int = EditorBrushDefaults.ERASER_SIZE_PX.toInt())

/** The sheets that open from the bottom of the drawing screen. */
enum class EditorSheet {
    BRUSH,
}

/** The ranges of the sliders; a value set outside its range is brought back into it. */
object ToolLimits {
    const val MIN_SIZE_PX = 1
    const val MAX_SIZE_PX = 100
    const val MIN_OPACITY_PERCENT = 1
    const val MIN_PERCENT = 0
    const val MAX_PERCENT = 100

    val sizes = MIN_SIZE_PX..MAX_SIZE_PX
    val opacities = MIN_OPACITY_PERCENT..MAX_PERCENT
    val percents = MIN_PERCENT..MAX_PERCENT
}
