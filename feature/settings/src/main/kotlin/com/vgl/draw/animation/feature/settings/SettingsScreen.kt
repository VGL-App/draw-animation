package com.vgl.draw.animation.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.navigation.compose.hiltViewModel
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.BottomAdBarScaffold

// Skeleton for the tests written first (plan T-016, step 3).
@Composable
internal fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    privacyOptions: @Composable () -> (() -> Unit)? = { null },
    bottomBar: @Composable (content: @Composable (PaddingValues) -> Unit) -> Unit = {
        BottomAdBarScaffold(AdPlacement.SETTINGS_BOTTOM, content = it)
    },
    onLeftApp: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    Box(Modifier.fillMaxSize().testTag(SettingsTestTags.SCREEN))
}

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    versionName: String,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onFrameRateClick: () -> Unit,
    onCanvasClick: () -> Unit,
    onStylusPressureChange: (Boolean) -> Unit,
    onBackupClick: () -> Unit,
    onRestoreClick: () -> Unit,
    onAdPrivacyClick: (() -> Unit)?,
    onPrivacyPolicyClick: () -> Unit,
    onRateClick: () -> Unit,
    onFrameRateSelected: (Int) -> Unit,
    onAspectRatioSelected: (String) -> Unit,
    onPickerDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    bottomBar: @Composable (content: @Composable (PaddingValues) -> Unit) -> Unit = {
        BottomAdBarScaffold(AdPlacement.SETTINGS_BOTTOM, content = it)
    },
    scrollState: ScrollState = rememberScrollState(),
) {
    Box(modifier.fillMaxSize().testTag(SettingsTestTags.SCREEN))
}

/** Tags of the Settings screen, also resource ids for UI Automator. */
object SettingsTestTags {
    const val SCREEN = "settings_screen"
    const val BACK = "settings_back"
    const val CONTENT = "settings_content"
    const val FRAME_RATE = "settings_frame_rate"
    const val CANVAS = "settings_canvas"
    const val STYLUS = "settings_stylus"
    const val BACKUP = "settings_backup"
    const val RESTORE = "settings_restore"
    const val AUTOSAVE = "settings_autosave"
    const val AD_PRIVACY = "settings_ad_privacy"
    const val PRIVACY_POLICY = "settings_privacy_policy"
    const val RATE = "settings_rate"
    const val VERSION = "settings_version"
    const val PICKER = "settings_picker"
    const val PICKER_CANCEL = "settings_picker_cancel"
    const val OPTION_PREFIX = "settings_option_"

    /** The tag of the picker choice [value] ("24", "16:9"). */
    fun option(value: String): String = OPTION_PREFIX + value
}
