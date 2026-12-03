package com.vgl.draw.animation.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests of the Settings screen (Roborazzi). `SettingsScreen_default_*` are named like the design images:
 * version "1.0.0", the "Ad privacy choices" row, the bottom bar drawn with a fake small native ad. The picker opens a
 * window of its own, which the lambda capture does not see: its frames draw the screen, a scrim and the very card the
 * dialog wraps ([PickerDialogCard]).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsScreenScreenshotTest {
    @Test
    fun default_light() {
        captureRoboImage("src/test/screenshots/SettingsScreen_default_light.png") { Frame(darkTheme = false) }
    }

    @Test
    fun default_dark() {
        captureRoboImage("src/test/screenshots/SettingsScreen_default_dark.png") { Frame(darkTheme = true) }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun default_small() {
        captureRoboImage("src/test/screenshots/SettingsScreen_default_small.png") { Frame(darkTheme = false) }
    }

    @Test
    fun frameRatePicker_light() {
        captureRoboImage("src/test/screenshots/SettingsScreen_frameRatePicker_light.png") {
            Frame(darkTheme = false, picker = true)
        }
    }

    @Test
    fun frameRatePicker_dark() {
        captureRoboImage("src/test/screenshots/SettingsScreen_frameRatePicker_dark.png") {
            Frame(darkTheme = true, picker = true)
        }
    }

    @Test
    fun noProjects_light() {
        captureRoboImage("src/test/screenshots/SettingsScreen_no-projects_light.png") {
            Frame(darkTheme = false, backup = BackupRow.NO_PROJECTS)
        }
    }

    @Test
    fun noProjects_dark() {
        captureRoboImage("src/test/screenshots/SettingsScreen_no-projects_dark.png") {
            Frame(darkTheme = true, backup = BackupRow.NO_PROJECTS)
        }
    }

    @Composable
    private fun Frame(darkTheme: Boolean, picker: Boolean = false, backup: BackupRow = BackupRow.AVAILABLE) {
        AppTheme(darkTheme = darkTheme) {
            Box(Modifier.fillMaxSize()) {
                SettingsScreen(
                    uiState = SettingsUiState.Ready(12, "9:16", stylusPressure = true, picker = null, backup = backup),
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
                if (picker) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA)))
                    Box(
                        Modifier.fillMaxSize().padding(horizontal = DIALOG_MARGIN),
                        contentAlignment = Alignment.Center,
                    ) {
                        PickerDialogCard(
                            title = "Default frame rate",
                            options = listOf(6, 8, 12, 15, 24, 30).map {
                                PickerOption("$it", "$it fps", selected = it == 12)
                            },
                            onSelect = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
    }

    private companion object {
        // The Material 3 dialog scrim.
        const val SCRIM_ALPHA = 0.32f
        val DIALOG_MARGIN = 48.dp
    }
}
