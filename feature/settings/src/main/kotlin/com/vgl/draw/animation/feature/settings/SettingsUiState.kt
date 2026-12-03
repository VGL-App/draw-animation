package com.vgl.draw.animation.feature.settings

/** What the Settings screen shows (spec settings, KB-1 to KB-4). */
sealed interface SettingsUiState {
    /** The stored values are not read yet: only the top bar is drawn. */
    data object Loading : SettingsUiState

    /**
     * The stored values: [frameRate] is one of `DeviceSettingsValues.FRAME_RATES`, [aspectRatio] one of
     * `DeviceSettingsValues.ASPECT_RATIOS`. [picker] is the picker dialog open now, null when none is open.
     */
    data class Ready(
        val frameRate: Int,
        val aspectRatio: String,
        val stylusPressure: Boolean,
        val picker: SettingsPicker?,
    ) : SettingsUiState
}

/** The two picker dialogs of the "Drawing" group. */
enum class SettingsPicker { FRAME_RATE, CANVAS }

/** One-time events for the screen. */
sealed interface SettingsEffect {
    /** A value was not written: the screen shows a message, the row keeps the stored value. */
    data object SaveFailed : SettingsEffect

    /** The Settings flag turned off while the screen is open: the screen closes (plan T-016, question 4). */
    data object Close : SettingsEffect
}
