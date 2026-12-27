package com.vgl.draw.animation.feature.export

import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.data.ExportRunResult
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.navigation.ExportDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [ExportRoute] with a real [ExportViewModel] over a repository in memory, inside a [NavHost] with the real
 * [ExportDestination]: the view model reads the project id from the saved state navigation fills, so a wrong key
 * opens nothing here. The activity is a [ComponentActivity], so it can be built again as on a rotation.
 *
 * The rewarded ad is a fake [ExportUnlock] that always asks ([starts] counts the questions) and never answers by
 * itself: the test answers through [onGranted], the callback the route handed over. With [realUnlock] the route keeps
 * its own, which has no ads controller here and so grants at once, as with the placement switched off.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExportRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeExportRepository()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val runner = FakeExportRunner()
    private var closeCalls = 0
    private var realUnlock = false
    private var starts = 0

    /** What the route handed to the unlock of its latest composition. */
    private var onGranted: ((Boolean) -> Unit)? = null
    private var unlockedGiven: Boolean? = null

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            NavHost(
                navController = rememberNavController(),
                startDestination = ExportDestination(SAMPLE_PROJECT_ID.value),
            ) {
                composable<ExportDestination> {
                    val viewModel = viewModel {
                        ExportViewModel(createSavedStateHandle(), repository, analytics, logger, runner, { 0L })
                    }
                    if (realUnlock) {
                        ExportRoute(
                            onClose = { closeCalls++ },
                            viewModel = viewModel,
                            mrec = { FakeMrec(it) },
                            waitMrec = { FakeMrec(it) },
                        )
                    } else {
                        ExportRoute(
                            onClose = { closeCalls++ },
                            viewModel = viewModel,
                            unlock = { unlocked, granted ->
                                SideEffect {
                                    onGranted = granted
                                    unlockedGiven = unlocked
                                }
                                ExportUnlock(adRequired = true, start = { starts++ })
                            },
                            mrec = { FakeMrec(it) },
                            waitMrec = { FakeMrec(it) },
                        )
                    }
                }
            }
        }
    }

    /**
     * The one content lambda of the test, set at start and after the recreation, as the app sets one content in
     * `onCreate`: the keys of saved state follow where the content lambda is written.
     */
    private val content: @Composable () -> Unit = { Content() }

    private fun show() {
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun recreate() {
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun format(format: ExportFormat) = composeRule.onNodeWithTag(ExportTestTags.format(format))

    private fun quality(resolution: Resolution) = composeRule.onNodeWithTag(ExportTestTags.quality(resolution))

    private fun watermark() = composeRule.onNodeWithTag(ExportTestTags.WATERMARK)

    private fun tap(format: ExportFormat) {
        format(format).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun tapWatermark() {
        watermark().performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun grant(adWatched: Boolean) {
        composeRule.runOnUiThread { onGranted!!.invoke(adWatched) }
        composeRule.waitForIdle()
    }

    private fun badges() = composeRule.onAllNodesWithTag(ExportTestTags.AD_BADGE, useUnmergedTree = true)

    /** The screen as it opens: MP4, 1080p, watermark on, the extras locked behind an ad. */
    private fun assertDefaultsLocked() {
        format(ExportFormat.MP4).assertIsSelected()
        (ExportFormat.entries - ExportFormat.MP4).forEach { format(it).assertIsNotSelected() }
        quality(Resolution.P1080).assertIsSelected()
        watermark().assertIsOn()
        badges().assertCountEquals(2)
        composeRule.onNodeWithTag(ExportTestTags.START).assertTextEquals("Export MP4")
    }

    @Test
    fun opens_projectOfDestination() {
        show()
        assertTrue(hasText("Bouncing ball"))
        assertTrue(hasText("48 frames · 12 fps · 4.0 s"))
        assertDefaultsLocked()
        assertEquals(1, repository.opens)
        assertEquals(false, unlockedGiven)
    }

    @Test
    fun close_callsOnClose() {
        show()
        assertEquals(0, closeCalls)
        composeRule.onNodeWithTag(ExportTestTags.CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(1, closeCalls)
    }

    @Test
    fun freeChoices_change() {
        show()
        assertDefaultsLocked()
        tap(ExportFormat.GIF)
        format(ExportFormat.GIF).assertIsSelected()
        format(ExportFormat.MP4).assertIsNotSelected()
        composeRule.onNodeWithTag(ExportTestTags.START).assertTextEquals("Export GIF")

        quality(Resolution.P720).performScrollTo().performClick()
        composeRule.waitForIdle()
        quality(Resolution.P720).assertIsSelected()
        quality(Resolution.P1080).assertIsNotSelected()
        format(ExportFormat.GIF).assertIsSelected()

        tap(ExportFormat.MP4)
        format(ExportFormat.MP4).assertIsSelected()
        format(ExportFormat.GIF).assertIsNotSelected()
        // No free choice asks for an ad.
        assertEquals(0, starts)
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun lockedOptions_askFirst() {
        show()
        assertDefaultsLocked()
        tap(ExportFormat.PNG_SEQUENCE)
        assertEquals(1, starts)
        assertDefaultsLocked()

        tap(ExportFormat.TRANSPARENT_GIF)
        assertEquals(2, starts)
        assertDefaultsLocked()

        tapWatermark()
        assertEquals(3, starts)
        assertDefaultsLocked()
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun granted_appliesAndUnlocks() {
        show()
        tap(ExportFormat.PNG_SEQUENCE)
        assertEquals(1, starts)
        grant(adWatched = true)
        format(ExportFormat.PNG_SEQUENCE).assertIsSelected()
        format(ExportFormat.MP4).assertIsNotSelected()
        composeRule.onNodeWithTag(ExportTestTags.START).assertTextEquals("Export PNGs")
        badges().assertCountEquals(0)
        assertTrue(!hasText("Turn off by watching one ad"))
        assertEquals(true, unlockedGiven)

        // The others without asking, back and forth.
        tapWatermark()
        watermark().assertIsOff()
        tap(ExportFormat.TRANSPARENT_GIF)
        format(ExportFormat.TRANSPARENT_GIF).assertIsSelected()
        tap(ExportFormat.GIF)
        tap(ExportFormat.PNG_SEQUENCE)
        format(ExportFormat.PNG_SEQUENCE).assertIsSelected()
        tapWatermark()
        watermark().assertIsOn()
        tapWatermark()
        watermark().assertIsOff()
        assertEquals(1, starts)
        assertEquals(
            listOf(AnalyticsEvent("export_option_unlock_rewarded", mapOf("option" to "png_sequence"))),
            analytics.events,
        )
    }

    @Test
    fun recreate_keepsChoicesAndUnlock() {
        show()
        tap(ExportFormat.TRANSPARENT_GIF)
        grant(adWatched = true)
        quality(Resolution.P720).performScrollTo().performClick()
        tapWatermark()
        format(ExportFormat.TRANSPARENT_GIF).assertIsSelected()
        quality(Resolution.P720).assertIsSelected()
        watermark().assertIsOff()

        recreate()

        format(ExportFormat.TRANSPARENT_GIF).assertIsSelected()
        format(ExportFormat.MP4).assertIsNotSelected()
        quality(Resolution.P720).assertIsSelected()
        quality(Resolution.P1080).assertIsNotSelected()
        watermark().assertIsOff()
        badges().assertCountEquals(0)
        composeRule.onNodeWithTag(ExportTestTags.START).assertTextEquals("Export transparent GIF")
        assertEquals(true, unlockedGiven)
        // Still unlocked: the other extra without asking.
        tap(ExportFormat.PNG_SEQUENCE)
        format(ExportFormat.PNG_SEQUENCE).assertIsSelected()
        assertEquals(1, starts)
        assertEquals(1, analytics.events.size)
        // One screen, opened once.
        assertEquals(1, repository.opens)
    }

    @Test
    fun grantAfterRecreate_applied() {
        show()
        tap(ExportFormat.PNG_SEQUENCE)
        assertEquals(1, starts)
        val ofOldScreen = onGranted!!

        // The ad covers the screen, the activity is built again under it, and only then the reward comes, to the
        // screen that asked; the dialog of the new screen reports it once more.
        recreate()
        assertDefaultsLocked()
        composeRule.runOnUiThread {
            ofOldScreen(true)
            ofOldScreen(true)
        }
        composeRule.waitForIdle()

        format(ExportFormat.PNG_SEQUENCE).assertIsSelected()
        format(ExportFormat.MP4).assertIsNotSelected()
        badges().assertCountEquals(0)
        tapWatermark()
        watermark().assertIsOff()
        assertEquals(1, starts)
        assertEquals(
            listOf(AnalyticsEvent("export_option_unlock_rewarded", mapOf("option" to "png_sequence"))),
            analytics.events,
        )
    }

    @Test
    fun notGranted_nothingChanges() {
        show()
        tap(ExportFormat.PNG_SEQUENCE)
        assertEquals(1, starts)
        // "No, thanks", or the ad closed before the reward: no answer comes.
        assertDefaultsLocked()

        // Asked again at the next tap, also for another extra.
        tap(ExportFormat.PNG_SEQUENCE)
        assertEquals(2, starts)
        tapWatermark()
        assertEquals(3, starts)
        assertDefaultsLocked()
        assertTrue(analytics.events.isEmpty())

        // Control: the answer changes it, with the option tapped last.
        grant(adWatched = true)
        watermark().assertIsOff()
        format(ExportFormat.MP4).assertIsSelected()
        badges().assertCountEquals(0)
    }

    @Test
    fun noAdNeeded_appliesAtOnce() {
        realUnlock = true
        show()
        // No ad would be asked for: no mark.
        badges().assertCountEquals(0)
        assertTrue(!hasText("Turn off by watching one ad"))
        watermark().assertIsOn()

        tapWatermark()
        watermark().assertIsOff()
        tap(ExportFormat.PNG_SEQUENCE)
        format(ExportFormat.PNG_SEQUENCE).assertIsSelected()
        tap(ExportFormat.TRANSPARENT_GIF)
        format(ExportFormat.TRANSPARENT_GIF).assertIsSelected()
        // No dialog asked anything.
        assertTrue(!hasText("Watch ad"))
        assertTrue(!hasText("Unlock extra options?"))
        assertTrue(analytics.events.isEmpty())
    }

    private fun tapExport() {
        composeRule.onNodeWithTag(ExportTestTags.START).performClick()
        composeRule.waitForIdle()
    }

    private fun exporting(): Boolean =
        composeRule.onAllNodesWithTag(ExportTestTags.PROGRESS).fetchSemanticsNodes().isNotEmpty()

    private fun end(result: ExportRunResult) {
        composeRule.runOnUiThread { runner.runs.last().result.complete(result) }
        composeRule.waitForIdle()
    }

    private fun pressBack() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    /** False: the system Back goes on to the host of the screen. */
    private fun backTaken(): Boolean =
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.hasEnabledCallbacks() }

    private fun keepsScreenOn(): Boolean {
        fun any(view: View): Boolean = view.keepScreenOn ||
            (view is ViewGroup && (0 until view.childCount).any { any(view.getChildAt(it)) })
        return composeRule.runOnUiThread { any(composeRule.activity.window.decorView) }
    }

    @Test
    fun done_showsComingSoon() {
        show()
        assertEquals("leftovers", 1, runner.discards)
        composeRule.mainClock.autoAdvance = false
        assertTrue("no message before", !hasText("Coming soon"))
        composeRule.onNodeWithTag(ExportTestTags.START).performClick()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertEquals(1, runner.runs.size)
        assertTrue("no message while exporting", !hasText("Coming soon"))
        assertTrue(exporting())

        composeRule.runOnUiThread { runner.runs.single().result.complete(EMPTY_DONE) }
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue("message shown", hasText("Coming soon"))
        // The files are gone, the screen is back at the same choices.
        assertEquals(2, runner.discards)
        composeRule.onNodeWithTag(ExportTestTags.START).assertTextEquals("Export MP4")
        assertEquals(0, closeCalls)
    }

    @Test
    fun cancelButton_backToOptions() {
        show()
        tap(ExportFormat.GIF)
        tapExport()
        assertTrue(exporting())
        composeRule.onNodeWithTag(ExportTestTags.CANCEL).performClick()
        composeRule.waitForIdle()
        assertTrue(runner.runs.single().cancelled)
        format(ExportFormat.GIF).assertIsSelected()
        assertEquals(0, closeCalls)
    }

    @Test
    fun back_whileExporting_cancels() {
        show()
        assertTrue("control: Back is the host's before", !backTaken())
        tapExport()
        assertTrue(backTaken())
        pressBack()
        assertTrue(runner.runs.single().cancelled)
        assertTrue(!exporting())
        assertDefaultsLocked()
        assertEquals(0, closeCalls)
        assertTrue("the next Back is the host's", !backTaken())
    }

    @Test
    fun error_backToEditor_closes() {
        show()
        tapExport()
        end(ExportRunResult.Failed(ExportFailure.Other))
        assertTrue(hasText("Export didn't finish"))
        assertTrue("Back is the host's", !backTaken())
        composeRule.onNodeWithTag(ExportTestTags.ERROR_BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, closeCalls)
        composeRule.onNodeWithTag(ExportTestTags.CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(2, closeCalls)

        composeRule.onNodeWithTag(ExportTestTags.ERROR_RETRY).performClick()
        composeRule.waitForIdle()
        assertTrue(exporting())
        assertEquals(2, runner.runs.size)
    }

    @Test
    fun leaveApp_stops_noticeOnReturn() {
        show()
        tapExport()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        assertTrue(runner.runs.single().cancelled)
        composeRule.mainClock.autoAdvance = false
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue(!exporting())
        assertTrue("notice", hasText(STOPPED))
        composeRule.mainClock.advanceTimeBy(SNACKBAR_LONG_MILLIS)
        assertTrue("notice gone", !hasText(STOPPED))

        // Leaving again with nothing running says nothing.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue("no second notice", !hasText(STOPPED))
    }

    /** An ad for coming back covers the screen as soon as the user is back: the notice waits for its end. */
    @Test
    fun noticeCovered_showsAgain() {
        show()
        tapExport()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.mainClock.autoAdvance = false
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue(hasText(STOPPED))
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_LONG_MILLIS)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue("notice again", hasText(STOPPED))
        composeRule.mainClock.advanceTimeBy(SNACKBAR_LONG_MILLIS)
        assertTrue("then gone", !hasText(STOPPED))
    }

    @Test
    fun noticeShowing_exportAgain_noticeGone() {
        show()
        tapExport()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.mainClock.autoAdvance = false
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue(hasText(STOPPED))
        composeRule.onNodeWithTag(ExportTestTags.START).performClick()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertEquals(2, runner.runs.size)
        assertTrue(exporting())
        assertTrue(!hasText(STOPPED))
    }

    @Test
    fun recreate_keepsExporting() {
        show()
        tapExport()
        composeRule.runOnUiThread { runner.runs.single().frameDone(29, 48) }
        composeRule.waitForIdle()
        assertTrue(hasText("Frame 29 of 48"))
        recreate()
        assertTrue(!runner.runs.single().cancelled)
        assertTrue(hasText("Frame 29 of 48"))
        assertTrue(!hasText(STOPPED))
        // Control: the new screen still drives the same export.
        composeRule.onNodeWithTag(ExportTestTags.CANCEL).performClick()
        composeRule.waitForIdle()
        assertTrue(runner.runs.single().cancelled)
    }

    @Test
    fun keepsScreenOn_onlyWhileExporting() {
        show()
        assertTrue(!keepsScreenOn())
        tapExport()
        assertTrue(keepsScreenOn())
        end(ExportRunResult.Failed(ExportFailure.Other))
        assertTrue(!keepsScreenOn())
    }

    private companion object {
        const val SNACKBAR_WAIT_MILLIS = 500L
        const val SNACKBAR_LONG_MILLIS = 11_000L
        const val STOPPED = "Export stopped because you left the app. Tap Export to start again."
    }
}
