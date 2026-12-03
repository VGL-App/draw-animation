package com.vgl.draw.animation.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.backup.BackupExportFailure
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.feature.settings.data.SettingsBackupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The Settings screen (spec settings, KB-1 to KB-6, KB-10). Values are read from and written to the device settings
 * shared with the Create screen; the screen always shows what is stored, so a failed write leaves the row as it was and
 * reports [SettingsEffect.SaveFailed]. The open picker lives here, so it stays open when the activity is recreated.
 * The Settings flag is observed while the view model lives: off closes the screen (plan T-016, question 4), but only
 * once no backup is written, no backup error waits for an answer and no file picker is open.
 *
 * "Back up all projects" (KB-5) writes every project to the file the user chose, in [viewModelScope]: recreating the
 * activity does not stop it, leaving the screen would, so [onBack] refuses while it runs (the chosen file may be an
 * older backup being overwritten). One file picker at a time ([BackupState.pickerOpen]). "Restore from a file" (KB-6)
 * only hands the chosen uri to the shell ([SettingsEffect.RestoreFile]); the project list restores it.
 * Analytics: `backup_export` with `source=settings` on success only (spec section 6). Logs never hold a uri or a
 * file name.
 */
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: DeviceSettingsRepository,
    private val backupRepository: SettingsBackupRepository,
    private val featureFlags: FeatureFlags,
    private val analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    private val picker = MutableStateFlow<SettingsPicker?>(null)

    private val _backupState = MutableStateFlow(BackupState())

    /** The backup as it is now, for what must not wait for [uiState]: the route's Back handling. */
    val backupState: StateFlow<BackupState> = _backupState.asStateFlow()

    // combine is typed up to five flows: the three stored values are one flow.
    private val stored = combine(
        repository.defaultFrameRate,
        repository.defaultAspectRatio,
        repository.stylusPressure,
        ::StoredValues,
    )

    val uiState: StateFlow<SettingsUiState> = combine(
        stored,
        picker,
        backupRepository.hasProjects,
        _backupState,
    ) { stored, picker, hasProjects, backup ->
        SettingsUiState.Ready(
            frameRate = stored.frameRate,
            aspectRatio = stored.aspectRatio,
            stylusPressure = stored.stylusPressure,
            picker = picker,
            backup = when {
                backup.running -> BackupRow.RUNNING
                !hasProjects -> BackupRow.NO_PROJECTS
                else -> BackupRow.AVAILABLE
            },
            backupError = backup.error,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState.Loading)

    private val effectChannel = Channel<SettingsEffect>(Channel.BUFFERED)
    val effects: Flow<SettingsEffect> = effectChannel.receiveAsFlow()

    // The file of the last backup, written again by "Retry" (the picker's grant lasts while the process lives).
    private var backupTarget: String? = null

    // Grows with each failed write, so a retry that fails at once is a new state (BackupError.attempt).
    private var backupFailures = 0

    init {
        viewModelScope.launch {
            // A flag turned on locally (staging) is a flow that completes after one value: stay open then.
            featureFlags.enabled(FeatureFlag.SETTINGS).firstOrNull { !it } ?: return@launch
            // Closing would stop a running write, and hide an error before the user saw it or its "Retry".
            _backupState.first { !it.running && it.error == null && !it.pickerOpen }
            logger.info(LOG_TAG, "Closed: settings off")
            effectChannel.trySend(SettingsEffect.Close)
        }
    }

    fun onFrameRateClick() {
        picker.value = SettingsPicker.FRAME_RATE
    }

    fun onCanvasClick() {
        picker.value = SettingsPicker.CANVAS
    }

    /** The picker was closed without a choice: nothing is written. */
    fun onPickerDismiss() {
        picker.value = null
    }

    fun onFrameRateSelected(frameRate: Int) {
        picker.value = null
        save("Default frame rate: $frameRate") { repository.setDefaultFrameRate(frameRate) }
    }

    fun onAspectRatioSelected(aspectRatio: String) {
        picker.value = null
        save("Default canvas: $aspectRatio") { repository.setDefaultAspectRatio(aspectRatio) }
    }

    fun onStylusPressureChange(enabled: Boolean) {
        save("Stylus pressure: $enabled") { repository.setStylusPressure(enabled) }
    }

    /**
     * "Back up all projects": the route opens the system picker to create the file. Nothing while a backup runs or
     * there is no project (the row is off then; this is the second guard), or while a file picker is open. `running`
     * is read from [backupState], not from [uiState], which may come late.
     */
    fun onBackupClick() {
        val state = _backupState.value
        when {
            state.running -> logger.info(LOG_TAG, "Backup not started: one is running")
            state.pickerOpen -> logger.info(LOG_TAG, "Backup not started: a file picker is open")
            (uiState.value as? SettingsUiState.Ready)?.backup == BackupRow.NO_PROJECTS ->
                logger.info(LOG_TAG, "Backup not started: no projects")
            else -> {
                // One update: between two, the flag watcher of init could close the screen.
                _backupState.update { it.copy(error = null, pickerOpen = true) }
                effectChannel.trySend(SettingsEffect.PickBackupFile(backupRepository.suggestedFileName()))
            }
        }
    }

    /** The create picker answered: [uri] is where to write, null when it was closed (nothing written, no message). */
    fun onBackupFileChosen(uri: String?) {
        if (uri == null) {
            _backupState.update { it.copy(pickerOpen = false) }
            logger.info(LOG_TAG, "Backup cancelled")
            return
        }
        if (_backupState.value.running) {
            _backupState.update { it.copy(pickerOpen = false) }
            logger.warn(LOG_TAG, "Backup not started: one is running")
            return
        }
        // The picker closes and the write starts in one update, so the screen never looks idle in between.
        writeBackup(uri) { it.copy(pickerOpen = false, running = true, error = null) }
    }

    /**
     * "Retry" of a failed backup: writes the same file again. Not held back by an open file picker: the message is
     * already gone when its button was tapped, so ignoring the tap would lose the retry.
     */
    fun onBackupRetry() {
        val state = _backupState.value
        val target = backupTarget
        if (state.running || state.error?.kind != BackupErrorKind.WRITE_FAILED || target == null) return
        logger.info(LOG_TAG, "Backup retried")
        writeBackup(target) { it.copy(running = true, error = null) }
    }

    /** The close button of a failed backup's message. */
    fun onBackupErrorDismissed() {
        _backupState.update { it.copy(error = null) }
    }

    /** "Restore from a file": the route opens the system picker, unless a backup is written (question 4 of the plan). */
    fun onRestoreClick() {
        val state = _backupState.value
        when {
            state.pickerOpen -> logger.info(LOG_TAG, "Restore not started: a file picker is open")
            state.running -> {
                logger.info(LOG_TAG, "Restore blocked: backup running")
                effectChannel.trySend(SettingsEffect.BackupRunning)
            }
            else -> {
                _backupState.update { it.copy(pickerOpen = true) }
                effectChannel.trySend(SettingsEffect.PickRestoreFile)
            }
        }
    }

    /** The open picker answered: [uri] is the file to restore, null when it was closed (nothing changes). */
    fun onRestoreFileChosen(uri: String?) {
        val running = _backupState.value.running
        if (uri == null) {
            _backupState.update { it.copy(pickerOpen = false) }
            logger.info(LOG_TAG, "Restore cancelled")
            return
        }
        // Sent before the picker is marked closed: with the flag off, the restore reaches the shell before Close.
        if (running) {
            logger.info(LOG_TAG, "Restore blocked: backup running")
            effectChannel.trySend(SettingsEffect.BackupRunning)
        } else {
            logger.info(LOG_TAG, "Restore file chosen")
            effectChannel.trySend(SettingsEffect.RestoreFile(uri))
        }
        _backupState.update { it.copy(pickerOpen = false) }
    }

    /** No app can show a file picker: the screen says so, and the next tap may try again. */
    fun onPickerUnavailable() {
        _backupState.update { it.copy(pickerOpen = false) }
        logger.warn(LOG_TAG, "No file picker")
        effectChannel.trySend(SettingsEffect.PickerUnavailable)
    }

    /**
     * Back, from the system or the top bar: true when the screen may be left. False while the backup is written
     * (leaving would stop it, and the file may be an older backup already emptied); the screen then asks to wait.
     */
    fun onBack(): Boolean {
        if (!_backupState.value.running) return true
        logger.info(LOG_TAG, "Back blocked: backup running")
        effectChannel.trySend(SettingsEffect.BackupRunning)
        return false
    }

    /** Writes every project to [target]. [start] marks the write as running, in the caller's one update. */
    private fun writeBackup(target: String, start: (BackupState) -> BackupState) {
        backupTarget = target
        _backupState.update(start)
        logger.info(LOG_TAG, "Backup started")
        viewModelScope.launch {
            var reported = false
            try {
                when (val result = backupRepository.backUpAll(target)) {
                    is BackupExportResult.Success -> {
                        reported = true
                        _backupState.update { it.copy(running = false) }
                        logger.info(LOG_TAG, "Backup done: ${result.projectCount} projects")
                        // The only place the event is logged: the first write and "Retry" both end here.
                        analytics.log(
                            AnalyticsEvent(
                                EVENT_BACKUP_EXPORT,
                                mapOf(PARAM_SOURCE to SOURCE_SETTINGS, PARAM_PROJECT_COUNT to "${result.projectCount}"),
                            ),
                        )
                        effectChannel.trySend(SettingsEffect.BackupDone(result.projectCount))
                    }
                    is BackupExportResult.Failure -> {
                        reported = true
                        logger.warn(LOG_TAG, "Backup failed: ${result.reason}")
                        backupFailures++
                        val error = BackupError(errorKindOf(result.reason), backupFailures)
                        // One update: the screen never looks idle between the write and its error.
                        _backupState.update { it.copy(running = false, error = error) }
                    }
                }
            } finally {
                // A write that ended any other way must not keep the user on the screen.
                if (!reported) _backupState.update { it.copy(running = false) }
            }
        }
    }

    private fun errorKindOf(reason: BackupExportFailure): BackupErrorKind = when (reason) {
        BackupExportFailure.NO_SPACE,
        BackupExportFailure.WRITE_FAILED,
        BackupExportFailure.NOTHING_TO_EXPORT,
        -> BackupErrorKind.WRITE_FAILED
        BackupExportFailure.TOO_LARGE -> BackupErrorKind.TOO_LARGE
    }

    private fun save(change: String, write: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                write()
                logger.info(LOG_TAG, change)
            } catch (e: IOException) {
                logger.warn(LOG_TAG, "Not saved: $change", e)
                effectChannel.trySend(SettingsEffect.SaveFailed)
            }
        }
    }

    private data class StoredValues(val frameRate: Int, val aspectRatio: String, val stylusPressure: Boolean)

    internal companion object {
        const val LOG_TAG = "Settings"
        const val EVENT_BACKUP_EXPORT = "backup_export"
        const val PARAM_SOURCE = "source"
        const val PARAM_PROJECT_COUNT = "project_count"
        const val SOURCE_SETTINGS = "settings"
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
