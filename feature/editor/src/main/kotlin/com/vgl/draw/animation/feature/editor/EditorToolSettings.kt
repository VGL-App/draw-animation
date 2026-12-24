package com.vgl.draw.animation.feature.editor

import androidx.annotation.StringRes
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.FillSpec
import com.vgl.draw.animation.feature.editor.drawing.FloatingSelection
import com.vgl.draw.animation.feature.editor.drawing.SelectionMode
import com.vgl.draw.animation.feature.editor.drawing.ShapeKind
import com.vgl.draw.animation.feature.editor.drawing.TextFont

/**
 * The brush as the "Brush" sheet sets it (spec editor, KB-2): one size, opacity and stabilizer for every kind of
 * brush. The size is in pixels of the canvas, as the strokes of T-019. [argb] is the color chosen on the "Color"
 * sheet or with the eyedropper, always opaque; null until the user chooses one: the ink of T-019 then. Kept for the
 * opening only (saved state), never in the project or on the device.
 */
data class BrushSettings(
    val kind: BrushKind = BrushKind.PENCIL,
    val sizePx: Int = EditorBrushDefaults.PENCIL_SIZE_PX.toInt(),
    val opacityPercent: Int = ToolLimits.MAX_PERCENT,
    val stabilizerPercent: Int = DEFAULT_STABILIZER_PERCENT,
    val argb: Int? = null,
) {
    private companion object {
        /** The design's "Stabilizer" (design/context/EditorScreen_tool-brush_light.md). */
        const val DEFAULT_STABILIZER_PERCENT = 30
    }
}

/**
 * The eraser as the "Eraser" sheet sets it (spec editor, KB-2): the design's 24 px, hard edge ([softnessPercent] 0),
 * the selected layer only ([allLayers] false). Kept as [BrushSettings] is.
 */
data class EraserSettings(
    val sizePx: Int = EditorBrushDefaults.ERASER_SIZE_PX.toInt(),
    val softnessPercent: Int = ToolLimits.MIN_PERCENT,
    val allLayers: Boolean = false,
)

/**
 * The fill tool as the "Fill" sheet sets it (spec editor, KB-4, question 8): gaps closed up to "Medium · 4 px",
 * "Tolerance" 20 %, "Fill under lines" on, as the design shows. Kept as [BrushSettings] is.
 */
data class FillSettings(
    val gaps: GapLevel = GapLevel.MEDIUM,
    val tolerancePercent: Int = DEFAULT_TOLERANCE_PERCENT,
    val underLines: Boolean = true,
) {
    /** How the fill finds its area with these settings. */
    fun spec(): FillSpec = FillSpec(gaps.px, tolerancePercent, underLines)

    private companion object {
        /** The design's "Tolerance" (design/context/EditorScreen_tool-fill_light.md). */
        const val DEFAULT_TOLERANCE_PERCENT = 20
    }
}

/** The steps of "Close gaps", in the order of the slider (spec editor, KB-4, question 8): the widest gap closed. */
enum class GapLevel(val px: Int, @StringRes val label: Int) {
    OFF(0, R.string.editor_gaps_off),
    SMALL(2, R.string.editor_gaps_small),
    MEDIUM(4, R.string.editor_gaps_medium),
    LARGE(8, R.string.editor_gaps_large),
}

/**
 * The shape tool as the "Shape" sheet sets it (spec editor, KB-5): "Rectangle", a 6 px line, "Fill shape" off, as the
 * design shows (design/context/EditorScreen_tool-shape_light.md). The line is in pixels of the canvas, as a brush's
 * size. Kept as [BrushSettings] is.
 */
data class ShapeSettings(
    val kind: ShapeKind = ShapeKind.RECTANGLE,
    val strokePx: Int = DEFAULT_STROKE_PX,
    val filled: Boolean = false,
) {
    private companion object {
        const val DEFAULT_STROKE_PX = 6
    }
}

/**
 * The text tool as the "Text" sheet sets it (spec editor, KB-5): "Space Grotesk", 44 pt, the first of the five colors
 * of [TextPalette], as the design shows (design/context/EditorScreen_tool-text_light.md). Kept as [BrushSettings] is.
 */
data class TextSettings(
    val font: TextFont = TextFont.SPACE_GROTESK,
    val sizePt: Int = DEFAULT_SIZE_PT,
    val colorIndex: Int = 0,
) {
    private companion object {
        const val DEFAULT_SIZE_PT = 44
    }
}

/**
 * The text being typed on the "Text" sheet, not in the drawing yet: [text], and the middle of its box at ([x], [y]) in
 * pixels of the canvas.
 */
data class TextDraft(val text: String, val x: Float, val y: Float)

/**
 * The selection lifted with the selection tool (spec editor, KB-5; plan T-062): [floating], drawn in its cell as the
 * user sees it, and [mode], what a drag of it does. The selection lives in this state only, never in the history or
 * the project: it ends without changing a pixel. Not a value: [floating] changes in place, as the frame does.
 */
data class SelectionUi(val floating: FloatingSelection, val mode: SelectionMode = SelectionMode.MOVE)

/**
 * The five colors of the "Text" sheet, in the design's order (design/context/EditorScreen_tool-text_light.md): colors
 * of the drawing, the same in the light and dark theme.
 */
object TextPalette {
    val colors: List<Int> = listOf(0xFF1A1C22, 0xFF2F6FE0, 0xFFFF5A5F, 0xFF3D6A00, 0xFFFFFFFF).map { it.toInt() }
}

/**
 * The sheets of the drawing screen: thirteen open from the bottom, the menu of "more" beside the toolbar. [HOLD] only
 * while frames are selected on the timeline (plan T-031); [SOUND] opens from "Sound" of the menu (plan T-032),
 * [REFERENCE] from "Import" of it (plan T-036), [CAMERA] from the camera tool tapped again (plan T-037).
 */
enum class EditorSheet {
    BRUSH,
    ERASER,
    COLOR,
    FILL,
    SHAPE,
    TEXT,
    LAYERS,
    ONION,
    FRAME_RATE,
    HOLD,
    SOUND,
    REFERENCE,
    CAMERA,
    MORE,
    ;

    /** Whether the sheet lies at the bottom of the screen, over the timeline. */
    val atBottom: Boolean get() = this != MORE
}

/**
 * The 12 colors of the "Color" sheet, in the design's order (design/context/EditorScreen_color-picker_light.md).
 * Colors of the drawing, not of the interface: the same in the light and dark theme, as the backgrounds of a project.
 */
object EditorPalette {
    val colors: List<Int> = listOf(
        0xFFF4F1EA,
        0xFF1E1E24,
        0xFFE5484D,
        0xFFF76B15,
        0xFFFFC53D,
        0xFF8BD450,
        0xFF30A46C,
        0xFF12A594,
        0xFF3E9BF5,
        0xFF3E63DD,
        0xFF8E4EC6,
        0xFFD6409F,
    ).map { it.toInt() }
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

    /** "Stroke" of the "Shape" sheet, in pixels of the canvas: 6 px sits where the design's thumb does. */
    val strokes = 1..48

    /** "Size" of the "Text" sheet, in pt (1 pt is the canvas's short side / 288): 44 pt sits where the design's does. */
    val textSizes = 12..120

    /** The canvas's short side counts this many pt: the design's canvas is 288 dp wide and draws 44 pt as 44 dp. */
    const val PT_PER_SHORT_SIDE = 288f

    /** Layers of a project for free, and once layers 6 to 10 were opened for it (spec editor, KB-6, KB-7). */
    const val FREE_LAYER_LIMIT = 5
    const val EXTRA_LAYER_LIMIT = 10

    /** "Frames before" and "Frames after" of the "Onion skin" sheet (plan T-029, question 5). */
    const val ONION_MAX_FRAMES = 5
    val onionFrameCounts = 0..ONION_MAX_FRAMES

    /** "Opacity" of the "Onion skin" sheet: 100 % is the strongest, 10 % the faintest that still shows. */
    val onionOpacities = 10..MAX_PERCENT
}
