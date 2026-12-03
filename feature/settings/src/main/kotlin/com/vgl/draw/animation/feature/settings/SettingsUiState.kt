package com.vgl.draw.animation.feature.settings

/** What the Settings screen shows (spec settings, KB-1 to KB-5). */
sealed interface SettingsUiState {
    /** The stored values and the project list are not read yet: only the top bar is drawn. */
    data object Loading : SettingsUiState

    /**
     * The stored values: [frameRate] is one of `DeviceSettingsValues.FRAME_RATES`, [aspectRatio] one of
     * `DeviceSettingsValues.ASPECT_RATIOS`. [picker] is the picker dialog open now, null when none is open.
     * [backup] is the state of the row "Back up all projects"; [backupError] is the failed backup not answered yet,
     * kept here so its message is still there after the activity is recreated (KB-5).
     */
    data class Ready(
        val frameRate: Int,
        val aspectRatio: String,
        val stylusPressure: Boolean,
        val picker: SettingsPicker?,
        val backup: BackupRow = BackupRow.AVAILABLE,
        val backupError: BackupError? = null,
    ) : SettingsUiState
}

/** The two picker dialogs of the "Drawing" group. */
enum class SettingsPicker { FRAME_RATE, CANVAS }

/**
 * The row "Back up all projects" (KB-5): [AVAILABLE] opens the file picker; [NO_PROJECTS] is dimmed and off, with "No
 * projects yet"; [RUNNING] shows a progress indicator and is off. A running backup wins over no projects.
 */
enum class BackupRow { AVAILABLE, NO_PROJECTS, RUNNING }

/**
 * A backup that failed. [attempt] grows with each failure, so a "Retry" that fails at once is a new state and its
 * message shows again.
 */
data class BackupError(val kind: BackupErrorKind, val attempt: Int)

/** [WRITE_FAILED]: writing again can help ("Retry"). [TOO_LARGE]: the projects break a limit of the backup format. */
enum class BackupErrorKind { WRITE_FAILED, TOO_LARGE }

/**
 * The backup as the route needs it at once, not through [SettingsUiState] (which stops while a file picker covers the
 * screen and then waits for the project list): [running] while the file is written, [error] as in
 * [SettingsUiState.Ready.backupError], [pickerOpen] from asking for a file picker until its result.
 */
data class BackupState(val running: Boolean = false, val error: BackupError? = null, val pickerOpen: Boolean = false)

/** One-time events for the screen. */
sealed interface SettingsEffect {
    /** A value was not written: the screen shows a message, the row keeps the stored value. */
    data object SaveFailed : SettingsEffect

    /** The Settings flag turned off while the screen is open: the screen closes (plan T-016, question 4). */
    data object Close : SettingsEffect

    /** Open the system picker that creates the backup file, named [suggestedName]. */
    data class PickBackupFile(val suggestedName: String) : SettingsEffect

    /** Open the system picker that chooses the backup file to restore. */
    data object PickRestoreFile : SettingsEffect

    /** The user chose [uri] to restore: the shell goes back to the project list, which restores it (KB-6). */
    data class RestoreFile(val uri: String) : SettingsEffect

    /** Every project was written to the chosen file. */
    data class BackupDone(val projectCount: Int) : SettingsEffect

    /** "Restore from a file" or Back while the backup is written: the screen asks to wait. */
    data object BackupRunning : SettingsEffect

    /** No app can show the file picker. */
    data object PickerUnavailable : SettingsEffect
}
