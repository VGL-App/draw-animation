package com.vgl.draw.animation.feature.settings

import androidx.lifecycle.ViewModel
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.logging.AppLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

// Skeleton for the tests written first (plan T-016, step 3).
@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: DeviceSettingsRepository,
    private val featureFlags: FeatureFlags,
    private val logger: AppLogger,
) : ViewModel() {
    val uiState: StateFlow<SettingsUiState> = MutableStateFlow(SettingsUiState.Loading)

    val effects: Flow<SettingsEffect> = emptyFlow()

    fun onFrameRateClick() = Unit

    fun onCanvasClick() = Unit

    fun onPickerDismiss() = Unit

    fun onFrameRateSelected(frameRate: Int) = Unit

    fun onAspectRatioSelected(aspectRatio: String) = Unit

    fun onStylusPressureChange(enabled: Boolean) = Unit

    internal companion object {
        const val LOG_TAG = "Settings"
    }
}
