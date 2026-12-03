package com.vgl.draw.animation.feature.onboarding

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * [OnboardingRoute] with a real [OnboardingViewModel] over fakes, in a [ComponentActivity] so that the activity can
 * be stopped and built again. The test holds the view model, as the activity's store keeps it across a recreation.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeOnboardingRepository()
    private val flags = FakeFeatureFlags(onboarding = true)
    private var finishedCalls = 0

    private fun newViewModel() = OnboardingViewModel(repository, flags, RecordingAnalytics(), RecordingAppLogger())

    private var viewModel by mutableStateOf<OnboardingViewModel?>(null)

    @Composable
    private fun Content() {
        val current = viewModel ?: return
        AppTheme(darkTheme = false) {
            key(current) { OnboardingRoute(onFinished = { finishedCalls++ }, viewModel = current) }
        }
    }

    /**
     * The one content lambda of the test, set on the activity at start and after each recreation, as the app sets
     * one content in `onCreate` (the keys of `rememberSaveable` follow where the lambda is written).
     */
    private val content: @Composable () -> Unit = { Content() }

    private fun show() {
        viewModel = newViewModel()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun recreate() {
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun tap() {
        composeRule.onNodeWithTag(OnboardingTestTags.BUTTON).performClick()
        composeRule.waitForIdle()
    }

    /** One frame of the stopped clock, with idle waits so that a page change reaches the screen. */
    private fun frame() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    private fun runFor(millis: Long) = repeat((millis / FRAME_MILLIS).toInt()) { frame() }

    private fun hasText(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun fourTaps_finish() {
        show()
        assertTrue(hasText("1 / 4"))
        repeat(3) { tap() }
        assertTrue(hasText("4 / 4"))
        assertEquals(0, finishedCalls)

        tap()
        assertEquals(1, finishedCalls)
        assertEquals(1, repository.writes)
    }

    @Test
    fun fastNextTaps_reachLastPageOnePerTap() {
        show()
        composeRule.mainClock.autoAdvance = false
        // Control: two taps go two pages, never more.
        repeat(2) {
            composeRule.onNodeWithTag(OnboardingTestTags.BUTTON).performClick()
            runFor(TAP_GAP_MILLIS)
        }
        runFor(SETTLE_MILLIS)
        assertTrue("two taps", hasText("3 / 4"))

        viewModel = newViewModel()
        runFor(SETTLE_MILLIS)
        assertTrue("new entry", hasText("1 / 4"))
        repeat(3) { tapIndex ->
            composeRule.onNodeWithTag(OnboardingTestTags.BUTTON).performClick()
            if (tapIndex < 2) runFor(TAP_GAP_MILLIS)
        }
        runFor(SETTLE_MILLIS)
        assertTrue("three taps", hasText("4 / 4"))
        assertEquals(0, finishedCalls)
    }

    @Test
    fun recreate_keepsPage() {
        show()
        // Control: the first page before the taps.
        assertTrue(hasText("1 / 4"))
        tap()
        tap()
        assertTrue(hasText("3 / 4"))

        recreate()
        assertTrue(hasText("3 / 4"))
        assertEquals(0, finishedCalls)
    }

    @Test
    fun backgroundThenResume_keepsPage() {
        show()
        tap()
        assertTrue(hasText("2 / 4"))

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertTrue(hasText("2 / 4"))
        assertEquals(0, finishedCalls)
    }

    @Test
    fun backOnFirstPage_finishesActivity_notCompleted() {
        show()
        assertTrue(hasText("1 / 4"))
        assertFalse(composeRule.activity.isFinishing)
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue(composeRule.activity.isFinishing)
        assertEquals(0, repository.writes)
        assertEquals(0, finishedCalls)
    }

    @Test
    fun skip_callsOnFinishedOnce() {
        repository.stored.value = true
        show()
        assertEquals(1, finishedCalls)
        assertFalse(exists(OnboardingTestTags.PAGER))
    }

    @Test
    fun finishedThenStoreTrue_callsOnFinishedOnce() {
        show()
        repeat(3) { tap() }
        tap()
        // The store now reads true (Skip) and Finished came too: one call.
        assertTrue(repository.stored.value)
        assertEquals(1, finishedCalls)
    }

    private companion object {
        const val FRAME_MILLIS = 16L
        const val TAP_GAP_MILLIS = 160L
        const val SETTLE_MILLIS = 1_600L
    }
}
