package com.vgl.draw.animation.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** One choice of a picker: [key] is the stored value ("24", "16:9"), [label] what the row shows. */
internal data class PickerOption(val key: String, val label: String, val selected: Boolean)

// Skeleton for the tests written first (plan T-016, step 3).
@Composable
internal fun PickerDialogCard(
    title: String,
    options: List<PickerOption>,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier)
}
