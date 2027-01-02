package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (Roborazzi). The six images named like a design image (docs/features/lessons/design/screens/) use
 * the English texts of the design and the data of its text table ([designState]), under the 28 dp of the design's
 * status bar. The navigation bar belongs to :app (it has its own AppNavigationBar images), so the screen reaches the
 * bottom of the image. The ads are the fixed ones of [FakeLessonsAdSlots]. Every image is taken with the clock stopped, at a fixed
 * time: the loading state must not depend on an effect that runs on. The dialogs are windows of their own, so their images capture the whole screen.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
@OptIn(ExperimentalTestApi::class, ExperimentalRoborazziApi::class)
class LessonsScreenScreenshotTest {
    @Test
    fun list_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = false, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_list_light.png")
    }

    @Test
    fun list_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = true, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_list_dark.png")
    }

    @Test
    fun loading_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(LessonsUiState.Loading, darkTheme = false, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_loading_light.png")
    }

    @Test
    fun loading_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(LessonsUiState.Loading, darkTheme = true, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_loading_dark.png")
    }

    @Test
    fun error_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(LessonsUiState.Error, darkTheme = false, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_error_light.png")
    }

    @Test
    fun error_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(LessonsUiState.Error, darkTheme = true, top = STATUS_BAR) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_error_dark.png")
    }

    /** The whole library on a low screen: one lesson done, one in progress, a title of two lines. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun list_small() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(libraryState(), darkTheme = false) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_list_small.png")
    }

    /** The same screen scrolled to the first ad cell, beside a lesson card and over the bottom bar. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun listGridAd_small() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent {
            // Scrolled from the start: a scroll action waits for ever with the clock stopped.
            Frame(libraryState(), darkTheme = false, gridState = rememberLazyGridState(FIRST_AD))
        }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onNodeWithTag(LessonsTestTags.gridAd(0)).assertIsDisplayed()
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_listGridAd_small.png")
    }

    /**
     * A phone on its side: the screen gets the 640 x 232 dp the status bar (24 dp) and the navigation bars of the app
     * and of the system (80 and 24 dp) leave it, so the title and the filters share a row.
     */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun list_landscape() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(libraryState(), darkTheme = false, top = 24.dp, bottom = 104.dp) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_list_landscape.png")
    }

    /** Unfolded phone (spec lessons, question 16): three columns beside the 96 dp of the navigation rail of :app. */
    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun list_light_unfolded() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(libraryState(), darkTheme = false, start = RAIL) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        onRoot().captureRoboImage("src/test/screenshots/LessonsScreen_list_light_unfolded.png")
    }

    @Test
    fun opening_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = false, top = STATUS_BAR, opening = OPENING) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_opening_light.png")
    }

    @Test
    fun opening_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = true, top = STATUS_BAR, opening = OPENING) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_opening_dark.png")
    }

    @Test
    fun openFailed_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = false, top = STATUS_BAR, opening = FAILED) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_open-failed_light.png")
    }

    @Test
    fun openFailed_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = true, top = STATUS_BAR, opening = FAILED) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_open-failed_dark.png")
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun openFailed_small() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(libraryState(), darkTheme = false, opening = FAILED) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_open-failed_small.png")
    }

    @Test
    fun openBroken_light() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = false, top = STATUS_BAR, opening = BROKEN) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_open-broken_light.png")
    }

    @Test
    fun openBroken_dark() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(designState(), darkTheme = true, top = STATUS_BAR, opening = BROKEN) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_open-broken_dark.png")
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun openBroken_small() = runComposeUiTest {
        mainClock.autoAdvance = false
        setContent { Frame(libraryState(), darkTheme = false, opening = BROKEN) }
        mainClock.advanceTimeBy(CAPTURE_AT_MILLIS)
        captureScreenRoboImage("src/test/screenshots/LessonsScreen_open-broken_small.png")
    }

    private fun libraryState(): LessonsUiState.Ready = readyState { card ->
        when (card.lessonId) {
            "bouncing-ball" -> card.copy(done = true)
            "squash-and-stretch" -> card.copy(progress = 0.5f)
            "pendulum" -> card.copy(title = "A lesson title long enough to need two lines")
            else -> card
        }
    }.let { state ->
        state.copy(sections = state.sections.map { it.copy(doneCount = it.cards.count { card -> card.done }) })
    }

    /**
     * The screen in the space the app shell leaves it: [top] stands for the status bar (on the background, as the app
     * draws edge to edge), [bottom] and [start] for the navigation bar and rail of :app, on their colour.
     */
    @Composable
    private fun Frame(
        uiState: LessonsUiState,
        darkTheme: Boolean,
        top: Dp = 0.dp,
        bottom: Dp = 0.dp,
        start: Dp = 0.dp,
        opening: LessonOpeningUi? = null,
        gridState: LazyGridState = rememberLazyGridState(),
    ) {
        val cards = (uiState as? LessonsUiState.Ready)?.sections.orEmpty().flatMap { it.cards }
        val thumbnails = remember { cards.associate { it.thumbnailKey to fakeThumbnail() } }
        AppTheme(darkTheme = darkTheme) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(start = start, bottom = bottom)
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = top),
            ) {
                LessonsScreen(
                    uiState = uiState,
                    thumbnails = thumbnails,
                    onSelectGroup = {},
                    onLessonClick = {},
                    onRetry = {},
                    onThumbnailNeeded = {},
                    gridState = gridState,
                    opening = opening,
                    adSlots = remember { FakeLessonsAdSlots() },
                )
            }
        }
    }

    private companion object {
        const val CAPTURE_AT_MILLIS = 500L

        /** Place of the first ad cell in the grid: after a header and four cards. */
        const val FIRST_AD = 5
        val OPENING = LessonOpeningUi.Opening("bouncing-ball", "Bouncing ball")
        val FAILED = LessonOpeningUi.Failed("bouncing-ball", "Bouncing ball")
        val BROKEN = LessonOpeningUi.Broken("bouncing-ball", "Bouncing ball")
        val STATUS_BAR = 28.dp
        val RAIL = 96.dp
    }
}
