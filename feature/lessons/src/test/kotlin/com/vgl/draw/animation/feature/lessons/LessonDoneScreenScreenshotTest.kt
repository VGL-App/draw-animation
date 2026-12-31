package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.ads.NativeAdAssets
import com.vgl.draw.animation.core.ads.NativeAdCard
import com.vgl.draw.animation.core.ads.NativeAdSize
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (Roborazzi). The four images named like a design image (docs/features/lessons/design/screens/) use
 * the English texts and the data of the design, under the 28 dp of its status bar. The ad is a fixed [NativeAdCard].
 * Every image is taken with the clock stopped, at a fixed time.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
@OptIn(ExperimentalTestApi::class)
class LessonDoneScreenScreenshotTest {
    @Test
    fun default_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(doneState(), darkTheme = false, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonDoneScreen_default_light.png")
    }

    @Test
    fun default_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(doneState(), darkTheme = true, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonDoneScreen_default_dark.png")
    }

    @Test
    fun lastLesson_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(lastState(), darkTheme = false, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonDoneScreen_last-lesson_light.png")
    }

    @Test
    fun lastLesson_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(lastState(), darkTheme = true, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonDoneScreen_last-lesson_dark.png")
    }

    /** The most a low screen can hold: a long title, the ad and the message about the progress. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun default_small() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            Frame(
                doneState { it.copy(name = "A lesson title too long for the top bar", notSaved = true) },
                darkTheme = false,
            )
        }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonDoneScreen_default_small.png")
    }

    /** A phone on its side, under its status bar: the two buttons share a row. */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun default_landscape() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(doneState(), darkTheme = false, top = 24.dp) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonDoneScreen_default_landscape.png")
    }

    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun default_light_unfolded() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(doneState(), darkTheme = false) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonDoneScreen_default_light_unfolded.png")
    }

    @Composable
    private fun Frame(uiState: LessonDoneUiState.Ready, darkTheme: Boolean, top: Dp = 0.dp) {
        val preview = remember { designPreview() }
        AppTheme(darkTheme = darkTheme) {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(top = top)) {
                LessonDoneScreen(
                    uiState = uiState.copy(animation = uiState.animation?.copy(preview = preview)),
                    onClose = {},
                    onNext = {},
                    onExport = {},
                    onSaveRetry = {},
                    doneNative = { NativeAdCard(DesignNative, NativeAdSize.MEDIUM, it) },
                )
            }
        }
    }

    /** The picture of the design, 100 x 178 dp: a ball on a ground line, on white (context/LessonDoneScreen_*). */
    private fun designPreview(): ImageBitmap {
        val image = ImageBitmap(300, 534)
        val canvas = Canvas(image)
        canvas.drawRect(Rect(0f, 0f, 300f, 534f), Paint().apply { color = Color.White })
        canvas.drawRect(Rect(24f, 438f, 276f, 444f), Paint().apply { color = Color(0xFF1A1C22) })
        canvas.drawCircle(Offset(150f, 402f), 36f, Paint().apply { color = Color(0xFF2F6FE0) })
        return image
    }

    private companion object {
        const val CAPTURE_AT_MILLIS = 500L
        val STATUS_BAR = 28.dp
        val DesignNative = NativeAdAssets(
            headline = "Sponsored app name",
            advertiser = "Advertiser",
            body = null,
            callToAction = "Install",
            icon = null,
            hasMedia = true,
        )
    }
}
