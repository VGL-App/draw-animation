package com.vgl.draw.animation.feature.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.vgl.draw.animation.feature.editor.drawing.BrushKind

// Empty skeleton of plan T-022, step 3: no sheet is drawn yet.

/** What the sheets report; every action has a default that does nothing, as the tests of other screens need. */
class EditorSheetActions(
    val onDismiss: () -> Unit = {},
    val onBrushClick: (BrushKind) -> Unit = {},
    val onBrushSizeChange: (Int) -> Unit = {},
    val onOpacityChange: (Int) -> Unit = {},
    val onStabilizerChange: (Int) -> Unit = {},
    val onPressureChange: (Boolean) -> Unit = {},
)

/** The icon and the name of each brush on the "Brush" sheet; "Soft" has the brush of the toolbar. */
@get:DrawableRes
internal val BrushKind.icon: Int
    get() = when (this) {
        BrushKind.PENCIL -> R.drawable.ic_editor_edit
        BrushKind.INK -> R.drawable.ic_editor_ink_pen
        BrushKind.MARKER -> R.drawable.ic_editor_ink_marker
        BrushKind.AIRBRUSH -> R.drawable.ic_editor_blur_on
        BrushKind.SOFT -> R.drawable.ic_editor_brush
        BrushKind.PIXEL -> R.drawable.ic_editor_grid_on
        BrushKind.CALLIGRAPHY -> R.drawable.ic_editor_history_edu
        BrushKind.CHALK -> R.drawable.ic_editor_gesture
    }

@get:StringRes
internal val BrushKind.label: Int
    get() = when (this) {
        BrushKind.PENCIL -> R.string.editor_brush_pencil
        BrushKind.INK -> R.string.editor_brush_ink
        BrushKind.MARKER -> R.string.editor_brush_marker
        BrushKind.AIRBRUSH -> R.string.editor_brush_airbrush
        BrushKind.SOFT -> R.string.editor_brush_soft
        BrushKind.PIXEL -> R.string.editor_brush_pixel
        BrushKind.CALLIGRAPHY -> R.string.editor_brush_calligraphy
        BrushKind.CHALK -> R.string.editor_brush_chalk
    }

@Composable
internal fun EditorSheetHost(state: EditorUiState.Ready, actions: EditorSheetActions, modifier: Modifier = Modifier) =
    Unit
