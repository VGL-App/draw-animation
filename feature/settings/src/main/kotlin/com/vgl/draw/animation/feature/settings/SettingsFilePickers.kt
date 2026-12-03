package com.vgl.draw.animation.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember

/**
 * The two system file pickers of the Settings screen (spec settings, KB-5, KB-6). The route takes them through a
 * parameter, so tests answer by hand.
 */
interface SettingsFilePickers {
    /** Opens the picker to create a backup file named [suggestedName]. */
    fun createBackupFile(suggestedName: String)

    /** Opens the picker to choose a backup file to restore. */
    fun openBackupFile()
}

/** Skeleton of plan T-017, step 3: opens nothing; the real pickers come with the code commit. */
@Composable
fun rememberSettingsFilePickers(
    onBackupFileCreated: (String?) -> Unit,
    onBackupFileOpened: (String?) -> Unit,
    onPickerUnavailable: () -> Unit,
    onBeforePicker: (() -> Unit)? = null,
    onPickerResult: (() -> Unit)? = null,
): SettingsFilePickers = remember {
    object : SettingsFilePickers {
        override fun createBackupFile(suggestedName: String) = Unit

        override fun openBackupFile() = Unit
    }
}
