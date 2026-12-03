package com.vgl.draw.animation.feature.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.vgl.draw.animation.core.ads.rememberAdSuppression
import com.vgl.draw.animation.core.project.backup.BackupFileNames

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

/**
 * The real pickers (Storage Access Framework, no permission needed), as the project list has them. Results come back
 * as uri strings, null when the picker was closed. [onBeforePicker] and [onPickerResult] hold and release the ads
 * that show by themselves around the picker (G-03, way 1; null: `rememberAdSuppression`): hold right before the
 * launch, release on the first line of the result, also when no picker app exists, in which case
 * [onPickerUnavailable] is called after it. `.frameloop` has no registered type, so the open picker accepts any file.
 */
@Composable
fun rememberSettingsFilePickers(
    onBackupFileCreated: (String?) -> Unit,
    onBackupFileOpened: (String?) -> Unit,
    onPickerUnavailable: () -> Unit,
    onBeforePicker: (() -> Unit)? = null,
    onPickerResult: (() -> Unit)? = null,
): SettingsFilePickers {
    val suppression = rememberAdSuppression()
    val currentBefore by rememberUpdatedState(onBeforePicker ?: suppression::hold)
    val currentAfter by rememberUpdatedState(onPickerResult ?: suppression::release)
    val currentCreated by rememberUpdatedState(onBackupFileCreated)
    val currentOpened by rememberUpdatedState(onBackupFileOpened)
    val currentUnavailable by rememberUpdatedState(onPickerUnavailable)
    val create = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument(BackupFileNames.BACKUP_MIME_TYPE),
    ) { uri ->
        currentAfter()
        currentCreated(uri?.toString())
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        currentAfter()
        currentOpened(uri?.toString())
    }
    return remember(create, open) {
        object : SettingsFilePickers {
            override fun createBackupFile(suggestedName: String) = launch { create.launch(suggestedName) }

            override fun openBackupFile() = launch { open.launch(arrayOf(ANY_FILE)) }

            private fun launch(start: () -> Unit) {
                currentBefore()
                try {
                    start()
                } catch (e: ActivityNotFoundException) {
                    // Released even when opening failed (docs/ops/ads-guide.md, leaving the app).
                    currentAfter()
                    currentUnavailable()
                }
            }
        }
    }
}

private const val ANY_FILE = "*/*"
