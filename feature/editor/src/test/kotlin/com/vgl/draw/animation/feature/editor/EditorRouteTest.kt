package com.vgl.draw.animation.feature.editor

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.navigation.EditorDestination
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [EditorRoute] with a real [EditorViewModel] over a repository in memory, inside a [NavHost] with the real
 * [EditorDestination]: the view model reads the project id from the saved state navigation fills, so a wrong key
 * opens nothing here. The activity is a [ComponentActivity], so it can be built again as on a rotation. NATIVE graphics:
 * the fake repository hands out real `ImageBitmap`s.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private var backCalls = 0
    private var disabledCalls = 0

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            NavHost(
                navController = rememberNavController(),
                startDestination = EditorDestination(SAMPLE_PROJECT_ID.value),
            ) {
                composable<EditorDestination> {
                    val viewModel = viewModel {
                        EditorViewModel(createSavedStateHandle(), repository, flags, analytics, logger)
                    }
                    EditorRoute(onBack = { backCalls++ }, onDisabled = { disabledCalls++ }, viewModel = viewModel)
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

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** The message shows a short time after [action]; the clock is stopped so it does not hide by itself. */
    private fun assertMessageAfter(text: String, action: () -> Unit) {
        composeRule.mainClock.autoAdvance = false
        assertTrue("no message before", !hasText(text))
        action()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue("message \"$text\" shown", hasText(text))
    }

    @Test
    fun recreate_keepsFrameAndTool() {
        show()
        // The project of the destination opened: its name and first frame show.
        composeRule.onNodeWithText("Bouncing ball", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Frame 1 / 48 · saved", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.frame(0)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).assertIsSelected()

        composeRule.onNodeWithTag(EditorTestTags.frame(1)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.FILL)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.FILL)).assertIsSelected()

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Frame 2 / 48 · saved", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.frame(0)).assertIsNotSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.FILL)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).assertIsNotSelected()
        // One opening, counted once.
        assertEquals(1, analytics.events.count { it.name == "project_open" })
        assertEquals(0, disabledCalls)
    }

    @Test
    fun comingSoon_showsMessage() {
        show()
        assertMessageAfter("Coming soon") {
            composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        }
    }

    @Test
    fun frameFailed_showsMessage() {
        repository.failFrames = setOf(1)
        show()
        assertMessageAfter("Couldn't show this frame.") {
            composeRule.onNodeWithTag(EditorTestTags.frame(1)).performClick()
        }
    }

    @Test
    fun back_callsOnBack() {
        show()
        assertEquals(0, backCalls)
        composeRule.onNodeWithTag(EditorTestTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun disabled_callsOnDisabledOnce() {
        flags[FeatureFlag.EDITOR] = false
        show()
        assertEquals(1, disabledCalls)
        assertEquals(0, repository.opens)
        assertTrue(!exists(EditorTestTags.CANVAS))

        // Another flag changes and the screen draws again: no second call.
        flags[FeatureFlag.EXPORT] = false
        composeRule.waitForIdle()
        flags[FeatureFlag.EXPORT] = true
        composeRule.waitForIdle()
        assertEquals(1, disabledCalls)
        assertEquals(0, backCalls)
    }

    private companion object {
        const val SNACKBAR_WAIT_MILLIS = 500L
    }
}
