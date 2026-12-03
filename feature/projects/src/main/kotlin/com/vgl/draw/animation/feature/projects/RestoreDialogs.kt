package com.vgl.draw.animation.feature.projects

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** The dialog shown while a backup file is restored (spec projects, KB-9). */
@Composable
internal fun RestoreProgressDialog(
    state: RestoreUi.Restoring,
    ad: @Composable (Modifier) -> Unit,
    onCancel: () -> Unit,
) = Unit

/** The dialog shown when a backup file cannot be restored (spec projects, KB-10). */
@Composable
internal fun RestoreErrorDialog(kind: RestoreErrorKind, onClose: () -> Unit, onChooseAnother: () -> Unit) = Unit

/** Tags of the restore dialogs for UI tests. */
object RestoreTestTags {
    const val DIALOG = "restore_dialog"
    const val SCROLL = "restore_scroll"
    const val CANCEL = "restore_cancel"
    const val ERROR_DIALOG = "restore_error_dialog"
    const val ERROR_CLOSE = "restore_error_close"
    const val ERROR_CHOOSE = "restore_error_choose"
}
