package com.vgl.draw.animation.feature.export

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (Roborazzi) of the options of the Export screen. The two named after the design images in
 * docs/features/export/design/screens/ use the English texts of the design, leave the design's 28 dp for the status
 * bar at the top, and show the design's project with the extras still locked behind an ad. The ad is a box of
 * 300 x 250 dp drawn as the design's slot; the preview is the ball of the design.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExportScreenScreenshotTest {
    @Test
    fun options_light() {
        captureRoboImage("src/test/screenshots/ExportScreen_options_light.png") {
            Screen(darkTheme = false, statusBar = DesignStatusBar)
        }
    }

    @Test
    fun options_dark() {
        captureRoboImage("src/test/screenshots/ExportScreen_options_dark.png") {
            Screen(darkTheme = true, statusBar = DesignStatusBar)
        }
    }

    /** The low frame, as it opens: the content scrolls under the pinned button. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun options_small() {
        captureRoboImage("src/test/screenshots/ExportScreen_options_small.png") {
            Screen(darkTheme = false)
        }
    }

    /** The low frame scrolled to the end: the watermark row is whole above the pinned button. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun options_small_end() {
        captureRoboImage("src/test/screenshots/ExportScreen_options_small_end.png") {
            Screen(darkTheme = false, scrollState = ScrollState(Int.MAX_VALUE))
        }
    }

    /** A phone on its side: a lower top bar, the button close to the bottom. */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun options_landscape() {
        captureRoboImage("src/test/screenshots/ExportScreen_options_landscape.png") {
            Screen(darkTheme = false)
        }
    }

    /** A foldable opened: one column as wide as the design, centred (spec export, question 12). */
    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun options_unfolded() {
        captureRoboImage("src/test/screenshots/ExportScreen_options_unfolded.png") {
            Screen(darkTheme = false)
        }
    }

    @Composable
    private fun Screen(darkTheme: Boolean, statusBar: Dp = 0.dp, scrollState: ScrollState = rememberScrollState()) {
        AppTheme(darkTheme = darkTheme) {
            Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                Spacer(Modifier.height(statusBar))
                ExportScreen(
                    uiState = optionsState(preview = remember { ballPreview() }),
                    adRequired = true,
                    snackbarHostState = remember { SnackbarHostState() },
                    onClose = {},
                    onRetry = {},
                    onFormatClick = {},
                    onResolutionClick = {},
                    onWatermarkChange = {},
                    onExport = {},
                    mrec = { DesignMrec(it) },
                    scrollState = scrollState,
                )
            }
        }
    }

    /** The MREC slot of the design: 300 x 250 dp, with the design's label. */
    @Composable
    private fun DesignMrec(modifier: Modifier) {
        Box(
            modifier = modifier
                .size(300.dp, 250.dp)
                .background(MaterialTheme.colorScheme.surfaceContainerLow, RoundedCornerShape(4.dp))
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(4.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = "Banner MREC 300 × 250",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }

    private companion object {
        /** Height of the status bar on the design images. */
        val DesignStatusBar = 28.dp
    }
}
