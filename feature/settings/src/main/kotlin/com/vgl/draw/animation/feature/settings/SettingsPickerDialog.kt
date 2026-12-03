package com.vgl.draw.animation.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.Spacing

// Sizes of the Material 3 basic dialog and of a list item with a radio button.
private val DialogMinWidth = 280.dp
private val DialogMaxWidth = 560.dp
private val TitleGap = 16.dp
private val OptionHeight = 48.dp

/** One choice of a picker: [key] is the stored value ("24", "16:9"), [label] what the row shows. */
internal data class PickerOption(val key: String, val label: String, val selected: Boolean)

/**
 * A picker of the "Drawing" group (spec settings, KB-2, KB-3, question 9): a Material 3 dialog window around
 * [PickerDialogCard]. Choosing a value or "Cancel" closes it through the callbacks. Test tags are resource ids in this
 * window too, so UI Automator finds the choices: a dialog is a window of its own, outside the app root's flag.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
internal fun SettingsPickerDialog(
    title: String,
    options: List<PickerOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onDismiss, modifier = Modifier.semantics { testTagsAsResourceId = true }) {
        PickerDialogCard(title = title, options = options, onSelect = onSelect, onDismiss = onDismiss)
    }
}

/** The body of a picker, without a window: title, one radio row per choice (scrolls when tall), "Cancel". */
@Composable
internal fun PickerDialogCard(
    title: String,
    options: List<PickerOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.sizeIn(
            minWidth = DialogMinWidth,
            maxWidth = DialogMaxWidth,
        ).testTag(SettingsTestTags.PICKER),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(Modifier.padding(vertical = Spacing.lg)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = Spacing.lg),
            )
            Spacer(Modifier.height(TitleGap))
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .selectableGroup(),
            ) {
                options.forEach { option -> OptionRow(option, onSelect) }
            }
            Spacer(Modifier.height(Spacing.lg))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.lg),
                horizontalArrangement = Arrangement.End,
            ) {
                // A text button on the dialog's surface takes the color given here (CLAUDE.md, step 10).
                TextButton(
                    onClick = onDismiss,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.testTag(SettingsTestTags.PICKER_CANCEL),
                ) {
                    Text(text = stringResource(R.string.settings_cancel), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun OptionRow(option: PickerOption, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = OptionHeight)
            .selectable(selected = option.selected, role = Role.RadioButton, onClick = { onSelect(option.key) })
            .testTag(SettingsTestTags.option(option.key))
            .padding(horizontal = Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The row handles the tap and the selected state; the radio button only draws it.
        RadioButton(selected = option.selected, onClick = null)
        Spacer(Modifier.width(Spacing.md))
        Text(
            text = option.label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
