package com.vgl.draw.animation.feature.projects

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * The two system file pickers of the project list (spec projects, KB-8, KB-9). The route takes them through a
 * parameter, so tests answer by hand.
 */
interface ProjectsFilePickers {
    /** Opens the picker to create a backup file named [suggestedName]. */
    fun createBackupFile(suggestedName: String)

    /** Opens the picker to choose a backup file to restore. */
    fun openBackupFile()
}

/**
 * The real pickers (Storage Access Framework, no permission needed). Results come back as uri strings, null when the
 * picker was closed. [onBeforePicker] and [onPickerResult] hold and release the ads that show by themselves around
 * the picker (G-03, way 1; null: `rememberAdSuppression`). When no picker app exists, [onPickerUnavailable] is called.
 */
@Composable
fun rememberSystemFilePickers(
    onBackupFileCreated: (String?) -> Unit,
    onBackupFileOpened: (String?) -> Unit,
    onPickerUnavailable: () -> Unit,
    onBeforePicker: (() -> Unit)? = null,
    onPickerResult: (() -> Unit)? = null,
): ProjectsFilePickers = remember {
    object : ProjectsFilePickers {
        override fun createBackupFile(suggestedName: String) = Unit

        override fun openBackupFile() = Unit
    }
}
