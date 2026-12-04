package com.vgl.draw.animation.feature.lessons

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.lessons.navigation.LessonsDestination
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [LessonsRoute] in a `NavHost`, with a real [LessonsViewModel] over [FakeLessonsRepository], in a
 * [ComponentActivity] so that the activity can be stopped and built again. The view model comes from the store of
 * the back stack entry, as `hiltViewModel()` does, so it survives a recreation and gets the entry's saved state.
 * The window is a 360 x 640 phone; positions are in dp, from `positionInRoot`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
class LessonsRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeLessonsRepository()
    private val logger = RecordingAppLogger()
    private val clicked = mutableListOf<String>()

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            NavHost(navController = rememberNavController(), startDestination = LessonsDestination) {
                composable<LessonsDestination> {
                    val viewModel = viewModel { LessonsViewModel(createSavedStateHandle(), repository, logger) }
                    LessonsRoute(onLessonClick = { clicked += it }, viewModel = viewModel)
                }
            }
        }
    }

    /**
     * The one content lambda of the test, set on the activity at start and after each recreation, as the app sets one
     * content in `onCreate`: the keys of `rememberSaveable` follow where the content lambda is written.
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

    private fun toDp(px: Float): Float = px / composeRule.density.density

    private fun rectOf(node: SemanticsNodeInteraction): Rect {
        val semantics = node.fetchSemanticsNode()
        val size = semantics.size.toSize()
        return Rect(
            toDp(semantics.positionInRoot.x),
            toDp(semantics.positionInRoot.y),
            toDp(semantics.positionInRoot.x + size.width),
            toDp(semantics.positionInRoot.y + size.height),
        )
    }

    private fun rect(tag: String): Rect = rectOf(composeRule.onNodeWithTag(tag))

    private fun header(title: String): Rect =
        rectOf(composeRule.onNode(hasText(title) and hasAnyAncestor(hasTestTag(LessonsTestTags.GRID))))

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertTrue("$message: expected $expected dp, was $actual dp", abs(expected - actual) <= 1f)
    }

    private val isCard = SemanticsMatcher("a lesson card") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("lesson_card_") == true
    }

    private fun tapFilter(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun filterAfterScroll_startsAtTop() {
        show()
        val gridTop = rect(LessonsTestTags.GRID).top
        // Control: the list opens on the first group, right under the filters.
        assertNear("Basics header top", gridTop + 6f, header("Basics").top)

        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(14)
        composeRule.waitForIdle()
        assertFalse(exists(LessonsTestTags.card("bouncing-ball")))

        tapFilter(LessonsTestTags.filter("effects"))
        composeRule.onNodeWithTag(LessonsTestTags.filter("effects")).assertIsSelected()
        composeRule.onAllNodes(isCard).assertCountEquals(4)
        val effects = header("Effects")
        assertNear("Effects header top", gridTop + 6f, effects.top)
        val rain = rect(LessonsTestTags.card("rain"))
        assertNear("first card of the group under its header", effects.bottom + 12f, rain.top)
        composeRule.onNodeWithTag(LessonsTestTags.card("rain")).assertIsDisplayed()

        // Back to "All": the list starts at its first group, not at the group that was shown.
        tapFilter(LessonsTestTags.FILTER_ALL)
        composeRule.onNodeWithTag(LessonsTestTags.FILTER_ALL).assertIsSelected()
        assertNear("Basics header top", gridTop + 6f, header("Basics").top)
        composeRule.onNodeWithTag(LessonsTestTags.card("bouncing-ball")).assertIsDisplayed()
        assertFalse(exists(LessonsTestTags.card("rain")))
    }

    @Test
    fun recreate_keepsGroupAndScroll() {
        show()
        tapFilter(LessonsTestTags.filter("basics"))
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(5)
        composeRule.waitForIdle()
        // Control: one group shows, scrolled so that its header is off screen.
        composeRule.onNodeWithTag(LessonsTestTags.filter("basics")).assertIsSelected()
        composeRule.onAllNodes(hasText("Basics") and hasAnyAncestor(hasTestTag(LessonsTestTags.GRID)))
            .assertCountEquals(0)
        val before = rect(LessonsTestTags.card("flip-book-loop"))
        composeRule.onNodeWithTag(LessonsTestTags.card("flip-book-loop")).assertIsDisplayed()
        assertEquals(1, repository.libraryCollects)

        // The phone turns: the activity is built again.
        recreate()
        assertKept(before)

        // The user leaves the app and comes back.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertKept(before)
    }

    private fun assertKept(card: Rect) {
        composeRule.onNodeWithTag(LessonsTestTags.filter("basics")).assertIsSelected()
        composeRule.onNodeWithTag(LessonsTestTags.FILTER_ALL).assertIsNotSelected()
        assertFalse(exists(LessonsTestTags.card("stick-figure-walk")))
        composeRule.onNodeWithTag(LessonsTestTags.card("flip-book-loop")).assertIsDisplayed()
        val now = rect(LessonsTestTags.card("flip-book-loop"))
        assertNear("card top", card.top, now.top)
        assertNear("card left", card.left, now.left)
        composeRule.onAllNodes(hasText("Basics") and hasAnyAncestor(hasTestTag(LessonsTestTags.GRID)))
            .assertCountEquals(0)
        assertEquals("the list was collected once", 1, repository.libraryCollects)
    }
}
