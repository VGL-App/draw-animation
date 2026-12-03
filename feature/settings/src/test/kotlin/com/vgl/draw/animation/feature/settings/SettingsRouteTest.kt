package com.vgl.draw.animation.feature.settings

import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * [SettingsRoute] with the real view model and a fake repository: what a tap writes and shows, the links, the
 * messages, and the Settings flag. The privacy options action and the leaving-app mark are fakes.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeDeviceSettingsRepository()
    private val flags = FakeFeatureFlags()
    private val logger = RecordingAppLogger()
    private var backCalls = 0
    private var leftCalls = 0
    private var privacyCalls = 0

    @Composable
    private fun Content() {
        val viewModel = viewModel { SettingsViewModel(repository, flags, logger) }
        AppTheme(darkTheme = false) {
            SettingsRoute(
                onBack = { backCalls++ },
                viewModel = viewModel,
                privacyOptions = { { privacyCalls++ } },
                bottomBar = fakeBottomBar(),
                onLeftApp = { leftCalls++ },
            )
        }
    }

    /**
     * The one content lambda of the test, set on the activity at start and after each recreation, as the app sets one
     * content in `onCreate`.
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

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasMessage(text: String): Boolean =
        composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    /** The message shows a short time after [action]; the clock is stopped so it does not hide by itself. */
    private fun assertMessageAfter(text: String, action: () -> Unit) {
        composeRule.mainClock.autoAdvance = false
        assertFalse("no message before", hasMessage(text))
        action()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue("message \"$text\" shown", hasMessage(text))
        composeRule.mainClock.autoAdvance = true
    }

    private fun startedActivity(): Intent? =
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).nextStartedActivity

    @Test
    fun recreate_keepsValues() {
        repository.frameRate.value = 24
        repository.aspectRatio.value = "16:9"
        repository.stylus.value = false
        show()
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("24 fps"))
        composeRule.onNodeWithTag(SettingsTestTags.CANVAS).assert(hasText("16:9"))
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("Off"))
        tap(SettingsTestTags.FRAME_RATE)
        assertTrue(exists(SettingsTestTags.PICKER))

        recreate()
        assertTrue("picker still open", exists(SettingsTestTags.PICKER))
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("24 fps"))
        composeRule.onNodeWithTag(SettingsTestTags.CANVAS).assert(hasText("16:9"))
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("Off"))
    }

    @Test
    fun selectFrameRate_rowShowsNewValue() {
        show()
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("12 fps"))
        tap(SettingsTestTags.FRAME_RATE)
        composeRule.onNodeWithTag(SettingsTestTags.option("24")).performClick()
        composeRule.waitForIdle()
        assertFalse(exists(SettingsTestTags.PICKER))
        composeRule.onNodeWithTag(SettingsTestTags.FRAME_RATE).assert(hasText("24 fps"))
        assertEquals(24, repository.frameRate.value)
    }

    @Test
    fun stylusRow_togglesOffThenOn() {
        show()
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("On"))
        tap(SettingsTestTags.STYLUS)
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("Off"))
        assertEquals(false, repository.stylus.value)
        tap(SettingsTestTags.STYLUS)
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("On"))
        assertEquals(true, repository.stylus.value)
    }

    @Test
    fun adPrivacyRow_callsAction() {
        show()
        assertEquals(0, privacyCalls)
        tap(SettingsTestTags.AD_PRIVACY)
        assertEquals(1, privacyCalls)
    }

    @Test
    fun links_openTheirOwnAddress() {
        show()
        tap(SettingsTestTags.PRIVACY_POLICY)
        val policy = startedActivity()!!
        assertEquals(Intent.ACTION_VIEW, policy.action)
        assertEquals("https://studio.vgl.io.vn/privacy-policy", policy.dataString)

        tap(SettingsTestTags.RATE)
        val rate = startedActivity()!!
        assertEquals(Intent.ACTION_VIEW, rate.action)
        assertEquals("https://play.google.com/store/apps/details?id=com.vgl.draw.animation", rate.dataString)
        assertEquals("com.android.vending", rate.`package`)
        assertNull(startedActivity())
    }

    @Test
    fun linkOpened_marksLeavingApp() {
        show()
        assertEquals(0, leftCalls)
        tap(SettingsTestTags.PRIVACY_POLICY)
        assertEquals(1, leftCalls)
        tap(SettingsTestTags.RATE)
        assertEquals(2, leftCalls)
    }

    @Test
    fun noBrowser_showsMessage() {
        shadowOf(ApplicationProvider.getApplicationContext<android.app.Application>()).checkActivities(true)
        show()
        assertMessageAfter("Couldn't open the page.") { tap(SettingsTestTags.PRIVACY_POLICY) }
        assertEquals(0, leftCalls)
        tap(SettingsTestTags.RATE)
        assertEquals(0, leftCalls)
        assertNull(startedActivity())
    }

    @Test
    fun flagTurnsOff_callsOnBack() {
        show()
        assertEquals(0, backCalls)
        flags[FeatureFlag.SETTINGS] = false
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun backupRows_showComingSoon() {
        show()
        assertMessageAfter("Coming soon") { tap(SettingsTestTags.BACKUP) }
        composeRule.mainClock.advanceTimeBy(SNACKBAR_HIDE_MILLIS)
        composeRule.waitForIdle()
        assertMessageAfter("Coming soon") { tap(SettingsTestTags.RESTORE) }
        assertEquals(emptyList<String>(), repository.writes)
    }

    @Test
    fun backButton_callsOnBack() {
        show()
        assertEquals(0, backCalls)
        // The top bar does not scroll: a plain click.
        composeRule.onNodeWithTag(SettingsTestTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun saveFails_showsMessage() {
        repository.failWrites = true
        show()
        assertMessageAfter("Couldn't save. Try again.") { tap(SettingsTestTags.STYLUS) }
        composeRule.onNodeWithTag(SettingsTestTags.STYLUS).assert(hasText("On"))
    }

    private companion object {
        const val SNACKBAR_WAIT_MILLIS = 500L

        // Longer than a short Snackbar (4 s), so the first message is gone.
        const val SNACKBAR_HIDE_MILLIS = 5_000L
    }
}
