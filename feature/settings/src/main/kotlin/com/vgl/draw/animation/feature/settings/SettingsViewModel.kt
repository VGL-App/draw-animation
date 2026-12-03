package com.vgl.draw.animation.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.logging.AppLogger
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
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * The Settings screen (spec settings, KB-1 to KB-4, KB-10). Values are read from and written to the device settings
 * shared with the Create screen; the screen always shows what is stored, so a failed write leaves the row as it was and
 * reports [SettingsEffect.SaveFailed]. The open picker lives here, so it stays open when the activity is recreated.
 * The Settings flag is observed while the view model lives: off closes the screen (plan T-016, question 4).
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

    // Skeleton of plan T-017, step 3: the backup functions below do nothing until the code commit.
    private val _backupState = MutableStateFlow(BackupState())
    val backupState: StateFlow<BackupState> = _backupState.asStateFlow()

    val uiState: StateFlow<SettingsUiState> = combine(
        repository.defaultFrameRate,
        repository.defaultAspectRatio,
        repository.stylusPressure,
        picker,
    ) { frameRate, aspectRatio, stylusPressure, picker ->
        SettingsUiState.Ready(frameRate, aspectRatio, stylusPressure, picker)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), SettingsUiState.Loading)

    private val effectChannel = Channel<SettingsEffect>(Channel.BUFFERED)
    val effects: Flow<SettingsEffect> = effectChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            // A flag turned on locally (staging) is a flow that completes after one value: stay open then.
            featureFlags.enabled(FeatureFlag.SETTINGS).firstOrNull { !it } ?: return@launch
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

    fun onBackupClick() = Unit

    fun onBackupFileChosen(uri: String?) = Unit

    fun onBackupRetry() = Unit

    fun onBackupErrorDismissed() = Unit

    fun onRestoreClick() = Unit

    fun onRestoreFileChosen(uri: String?) = Unit

    fun onPickerUnavailable() = Unit

    fun onBack(): Boolean = true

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

    internal companion object {
        const val LOG_TAG = "Settings"
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
