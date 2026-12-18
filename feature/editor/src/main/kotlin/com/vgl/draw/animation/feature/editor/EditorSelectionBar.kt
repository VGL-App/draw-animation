package com.vgl.draw.animation.feature.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.feature.editor.drawing.SelectionMode

/** The six buttons of the selection bar, in the design's order (design/context/EditorScreen_tool-select_light.md). */
enum class SelectionAction(@DrawableRes val icon: Int, @StringRes val label: Int, val mode: SelectionMode? = null) {
    MOVE(R.drawable.ic_editor_open_with, R.string.editor_selection_move, SelectionMode.MOVE),
    RESIZE(R.drawable.ic_editor_aspect_ratio, R.string.editor_selection_resize, SelectionMode.RESIZE),
    ROTATE(R.drawable.ic_editor_rotate_right, R.string.editor_selection_rotate, SelectionMode.ROTATE),
    FLIP(R.drawable.ic_editor_flip, R.string.editor_selection_flip),
    COPY(R.drawable.ic_editor_content_copy, R.string.editor_selection_copy),
    DELETE(R.drawable.ic_editor_delete, R.string.editor_selection_delete),
}

/**
 * The bar of a selection (spec editor, KB-5; plan T-062): "Move", "Resize" and "Rotate" choose what a drag of the
 * selection does, the one chosen on `primaryContainer` (question 1 of the plan); "Flip", "Duplicate" and "Delete" act
 * at once. 48 dp buttons on a `surfaceContainerHigh` pill, as the design.
 */
@Composable
internal fun EditorSelectionBar(selection: SelectionUi, actions: EditorSheetActions, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .testTag(EditorTestTags.SELECTION_BAR)
            .padding(horizontal = Spacing.xs),
    ) {
        SelectionAction.entries.forEach { action ->
            val mode = action.mode
            val chosen = mode != null && mode == selection.mode
            val description = stringResource(action.label)
            val choose: () -> Unit = { if (mode != null) actions.onSelectionModeChange(mode) }
            val click = when (action) {
                SelectionAction.FLIP -> actions.onSelectionFlip
                SelectionAction.COPY -> actions.onSelectionCopy
                SelectionAction.DELETE -> actions.onSelectionDelete
                else -> choose
            }
            val tapped = if (mode != null) {
                Modifier.selectable(selected = chosen, role = Role.RadioButton, onClick = click)
            } else {
                Modifier.clickable(role = Role.Button, onClick = click)
            }
            Box(
                modifier = Modifier
                    .size(TouchTarget)
                    .clip(CircleShape)
                    .background(if (chosen) colors.primaryContainer else Color.Transparent)
                    .testTag(EditorTestTags.selectionAction(action))
                    .then(tapped),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(action.icon),
                    contentDescription = description,
                    tint = if (chosen) colors.onPrimaryContainer else colors.onSurface,
                )
            }
        }
    }
}
