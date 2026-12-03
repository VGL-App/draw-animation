package com.vgl.draw.animation.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests of the Settings screen while the backup is written, named like the design images
 * `SettingsScreen_backing-up_*`. The progress indicator never stops, so the clock is stopped and the image taken at a
 * fixed time; a class of its own, because the other screenshot tests capture a lambda. Same data as
 * `SettingsScreen_default_*`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsBackingUpScreenshotTest {
    @Test
    @OptIn(ExperimentalTestApi::class)
    fun backingUp_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(darkTheme = false) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/SettingsScreen_backing-up_light.png")
    }

    @Test
    @OptIn(ExperimentalTestApi::class)
    fun backingUp_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(darkTheme = true) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/SettingsScreen_backing-up_dark.png")
    }

    @Composable
    private fun Frame(darkTheme: Boolean) {
        AppTheme(darkTheme = darkTheme) {
            Box(Modifier.fillMaxSize()) {
                SettingsScreen(
                    uiState = SettingsUiState.Ready(
                        frameRate = 12,
                        aspectRatio = "9:16",
                        stylusPressure = true,
                        picker = null,
                        backup = BackupRow.RUNNING,
                    ),
                    versionName = "1.0.0",
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onFrameRateClick = {},
                    onCanvasClick = {},
                    onStylusPressureChange = {},
                    onBackupClick = {},
                    onRestoreClick = {},
                    onAdPrivacyClick = {},
                    onPrivacyPolicyClick = {},
                    onRateClick = {},
                    onFrameRateSelected = {},
                    onAspectRatioSelected = {},
                    onPickerDismiss = {},
                    bottomBar = fakeBottomBar(),
                )
            }
        }
    }

    private companion object {
        const val CAPTURE_AT_MILLIS = 500L
    }
}
