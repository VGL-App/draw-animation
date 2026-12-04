package com.vgl.draw.animation.navigation

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.navigation.compose.composable
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.navigation.LessonsDestination
import com.vgl.draw.animation.feature.loading.navigation.LoadingDestination
import com.vgl.draw.animation.feature.onboarding.navigation.OnboardingDestination
import com.vgl.draw.animation.feature.projects.ProjectCardUi
import com.vgl.draw.animation.feature.projects.ProjectsScreen
import com.vgl.draw.animation.feature.projects.ProjectsTestTags
import com.vgl.draw.animation.feature.projects.ProjectsUiState
import com.vgl.draw.animation.feature.projects.navigation.NewProjectDestination
import com.vgl.draw.animation.feature.projects.navigation.ProjectsDestination
import com.vgl.draw.animation.feature.sample.navigation.SampleDestination
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The app shell on a wide window, like an unfolded phone, and across folding and unfolding (spec projects, KB-12;
 * plan T-014). The list is the real [ProjectsScreen] with 30 projects (no ads: tests have no ads controller); the other
 * destinations are fakes, as in [AppNavHostTest]. Fold and unfold change the window size, then build the activity
 * again and set the same content lambda, as `MainActivity` does in `onCreate` (no `configChanges`).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
class AppNavHostFoldTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var loadingRuns = 0
    private val lessonsEnabled = mutableStateOf(true)
    private var gridState: LazyGridState? = null

    private val cards = (1..PROJECT_COUNT).map { n ->
        ProjectCardUi(
            id = projectId(n),
            name = "Project $n",
            frameCount = 1,
            fps = 12,
            updatedAtMillis = 1_000L + n,
            readable = true,
        )
    }

    private val screens = AppScreens(
        loading = { onFinished ->
            composable<LoadingDestination> {
                LaunchedEffect(Unit) {
                    loadingRuns++
                    onFinished()
                }
            }
        },
        // Onboarding hands over at once, as the real one does with its flag off or once completed (plan T-015).
        onboarding = { callbacks ->
            composable<OnboardingDestination> {
                LaunchedEffect(Unit) { callbacks.onFinished() }
            }
        },
        projects = { callbacks ->
            composable<ProjectsDestination> {
                val state = rememberLazyGridState()
                gridState = state
                ProjectsScreen(
                    uiState = ProjectsUiState.List(cards, showSettingsButton = true),
                    thumbnails = emptyMap(),
                    snackbarHostState = remember { SnackbarHostState() },
                    onNewProject = callbacks.onNewProject,
                    onProjectClick = {},
                    onOpenLessons = {},
                    onOpenSettings = {},
                    onImport = {},
                    gridState = state,
                )
            }
        },
        newProject = { callbacks ->
            composable<NewProjectDestination> {
                Box(Modifier.fillMaxSize().testTag(NEW_PROJECT)) {
                    Box(Modifier.size(48.dp).testTag(FAKE_CLOSE).clickable { callbacks.onClose() })
                }
            }
        },
        sample = {
            composable<SampleDestination> { Box(Modifier.fillMaxSize().testTag(SAMPLE)) }
        },
        lessons = {
            composable<LessonsDestination> { Box(Modifier.fillMaxSize().testTag(LESSONS)) }
        },
    )

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) { AppNavHost(lessonsEnabled = lessonsEnabled.value, screens = screens) }
    }

    /** The one content lambda, set at start and after each recreation (the keys of rememberSaveable follow it). */
    private val content: @Composable () -> Unit = { Content() }

    private fun show() {
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    /** Folds or unfolds: the window takes [qualifiers], then the activity is built again with the same content. */
    private fun resize(qualifiers: String) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun back() {
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow

    private fun dp(px: Float): Float = with(composeRule.density) { px.toDp().value }

    private fun assertNearDp(message: String, expectedDp: Float, actualPx: Float) {
        val actual = dp(actualPx)
        assertTrue("$message: expected $expectedDp dp, was $actual dp", abs(expectedDp - actual) <= 1f)
    }

    private val isCard = SemanticsMatcher("a project card") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith(CARD_TAG_PREFIX) == true
    }

    /** Tags of the cards on screen, with their unclipped top and left in the root, in reading order. */
    private fun visibleCards(): List<Triple<String, Float, Float>> = composeRule.onAllNodes(isCard)
        .fetchSemanticsNodes()
        .map { node -> Triple(node.config[SemanticsProperties.TestTag], node.positionInRoot.y, node.positionInRoot.x) }
        .filter { (tag, _, _) -> composeRule.onNodeWithTag(tag).isDisplayed() }
        .sortedWith(compareBy({ it.second }, { it.third }))

    private fun firstVisibleCard(): String = visibleCards().first().first

    /** How many cards on screen are on the row of the first one. */
    private fun firstRowCount(): Int {
        val cardsOnScreen = visibleCards()
        val top = cardsOnScreen.first().second
        return cardsOnScreen.count { abs(it.second - top) < 1f }
    }

    private fun scrollGridTo(index: Int) {
        composeRule.onNodeWithTag(ProjectsTestTags.GRID).performScrollToIndex(index)
        composeRule.waitForIdle()
    }

    private fun assertKeepsProjectInView(index: Int, expectedCard: Int) {
        lessonsEnabled.value = true
        show()
        scrollGridTo(index)
        val card = cardTag(expectedCard)
        // Control: on the phone the scroll put this card first.
        assertEquals(card, firstVisibleCard())

        resize(UNFOLDED)
        composeRule.onNodeWithTag(card).assertIsDisplayed()
        assertEquals("cards on the first row", 3, firstRowCount())

        resize(PHONE)
        composeRule.onNodeWithTag(card).assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = PHONE)
    fun unfold_keepsProjectInView_index8() {
        assertKeepsProjectInView(index = 8, expectedCard = 7)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun unfold_keepsProjectInView_index4() {
        assertKeepsProjectInView(index = 4, expectedCard = 3)
    }

    @Test
    @Config(qualifiers = PHONE)
    fun unfold_keepsNewProjectScreen() {
        lessonsEnabled.value = true
        show()
        composeRule.onNodeWithTag(ProjectsTestTags.NEW).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(NEW_PROJECT))

        resize(UNFOLDED)
        assertTrue(exists(NEW_PROJECT))
        assertEquals(1, loadingRuns)
        assertFalse(exists(APP_NAVIGATION_RAIL_TAG))

        back()
        assertTrue(exists(ProjectsTestTags.SCREEN))
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))
    }

    @Test
    fun landscapePhone_keepsBottomBar() {
        lessonsEnabled.value = true
        show()
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))

        // An unfolded phone turned on its side is still wide: the condition does not follow the orientation.
        resize("en-w841dp-h673dp-land-xxhdpi")
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))

        resize("en-w891dp-h411dp-land-xxhdpi")
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        assertFalse(exists(APP_NAVIGATION_RAIL_TAG))
        val card1 = composeRule.onNodeWithTag(cardTag(1)).fetchSemanticsNode()
        val card2 = composeRule.onNodeWithTag(cardTag(2)).fetchSemanticsNode()
        assertTrue("cards 1 and 2 on one row", abs(card1.positionInRoot.y - card2.positionInRoot.y) < 1f)
        assertTrue("card 1 ${dp(card1.size.width.toFloat())} dp wide", dp(card1.size.width.toFloat()) > 400f)
        assertTrue("card 2 ${dp(card2.size.width.toFloat())} dp wide", dp(card2.size.width.toFloat()) > 400f)
    }

    @Test
    @Config(qualifiers = "en-w600dp-h480dp-xxhdpi", fontScale = 2.0f)
    fun rail_fitsLowestWindow() {
        lessonsEnabled.value = true
        show()
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))
        val lessons = composeRule.onNodeWithText("Lessons").fetchSemanticsNode().boundsInWindow
        val windowBottom = composeRule.onRoot().fetchSemanticsNode().boundsInWindow.bottom
        assertTrue("Lessons item bottom ${lessons.bottom} within $windowBottom", lessons.bottom <= windowBottom)
    }

    @Test
    fun unfolded_railBesideContent() {
        lessonsEnabled.value = true
        show()
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        val rail = bounds(APP_NAVIGATION_RAIL_TAG)
        assertNearDp("rail left", 0f, rail.left)
        assertNearDp("rail right", 96f, rail.right)
        assertNearDp("rail height", 841f, rail.height)
        val screen = bounds(ProjectsTestTags.SCREEN)
        assertNearDp("content left", 96f, screen.left)
        assertNearDp("content right", 673f, screen.right)

        resize(PHONE)
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        assertFalse(exists(APP_NAVIGATION_RAIL_TAG))
    }

    @Test
    fun lessonsFlagTurnsOff_railDisappears() {
        lessonsEnabled.value = true
        show()
        scrollGridTo(8)
        val firstItem = gridState!!.firstVisibleItemIndex
        // Control: the rail is there and the content starts after it.
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))
        assertNearDp("content left with the rail", 96f, bounds(ProjectsTestTags.SCREEN).left)

        lessonsEnabled.value = false
        composeRule.waitForIdle()
        assertFalse(exists(APP_NAVIGATION_RAIL_TAG))
        assertNearDp("content left", 0f, bounds(ProjectsTestTags.SCREEN).left)
        assertEquals(firstItem, gridState!!.firstVisibleItemIndex)
    }

    @Test
    fun unfolded_insetsAddedOnce() {
        lessonsEnabled.value = true
        show()
        dispatchInsets(top = 28.dp, bottom = 24.dp, cutoutStart = 30.dp)
        val rail = bounds(APP_NAVIGATION_RAIL_TAG)
        assertNearDp("rail left", 0f, rail.left)
        assertNearDp("rail right", 126f, rail.right)
        val screen = bounds(ProjectsTestTags.SCREEN)
        assertNearDp("content left", 126f, screen.left)
        assertNearDp("content top", 28f, screen.top)
        assertNearDp("content bottom", 817f, screen.bottom)
    }

    @Test
    fun railLessonsTab_opensLessons_foldKeepsIt() {
        lessonsEnabled.value = true
        show()
        // Control: the list is beside the rail, with its tab selected.
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))
        assertFalse(exists(LESSONS))
        composeRule.onNodeWithText("Projects").assertIsSelected()

        composeRule.onNodeWithText("Lessons").performClick()
        composeRule.waitForIdle()
        assertTrue(exists(LESSONS))
        assertFalse(exists(ProjectsTestTags.SCREEN))
        assertTrue(exists(APP_NAVIGATION_RAIL_TAG))
        assertFalse(exists(APP_NAVIGATION_BAR_TAG))
        composeRule.onNodeWithText("Lessons").assertIsSelected()
        composeRule.onNodeWithText("Projects").assertIsNotSelected()
        val screen = bounds(LESSONS)
        assertNearDp("content left", 96f, screen.left)
        assertNearDp("content right", 673f, screen.right)

        // Folded: the same screen, over the bottom bar.
        resize(PHONE)
        assertTrue(exists(LESSONS))
        assertEquals(1, loadingRuns)
        assertTrue(exists(APP_NAVIGATION_BAR_TAG))
        assertFalse(exists(APP_NAVIGATION_RAIL_TAG))
        composeRule.onNodeWithText("Lessons").assertIsSelected()
        assertNearDp("content left", 0f, bounds(LESSONS).left)
        assertNearDp("content bottom at bar top", dp(bounds(APP_NAVIGATION_BAR_TAG).top), bounds(LESSONS).bottom)
        assertNearDp("content right", 411f, bounds(LESSONS).right)

        back()
        assertTrue(exists(ProjectsTestTags.SCREEN))
        assertFalse(exists(LESSONS))
        composeRule.onNodeWithText("Projects").assertIsSelected()
    }

    /**
     * Robolectric gives the window no insets. Sends a status bar of [top], a navigation bar of [bottom] and a display
     * cutout of [cutoutStart] on the left, drawn edge to edge as `MainActivity` does. `dispatchNavigationBarInsets`
     * of NavigationBarInsets.kt sends only a bottom inset.
     */
    private fun dispatchInsets(top: Dp, bottom: Dp, cutoutStart: Dp) {
        val px = { value: Dp -> with(composeRule.density) { value.roundToPx() } }
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, px(top), 0, 0))
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(bottom)))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(px(cutoutStart), 0, 0, 0))
            .build()
        composeRule.activityRule.scenario.onActivity { activity ->
            WindowCompat.setDecorFitsSystemWindows(activity.window, false)
            ViewCompat.dispatchApplyWindowInsets(activity.window.decorView, insets)
        }
        composeRule.waitForIdle()
    }

    private companion object {
        const val PHONE = "en-w411dp-h891dp-xxhdpi"
        const val UNFOLDED = "en-w673dp-h841dp-xxhdpi"
        const val PROJECT_COUNT = 30
        const val SAMPLE = "sample_screen"
        const val NEW_PROJECT = "new_project_screen"
        const val FAKE_CLOSE = "fake_new_project_close"
        const val LESSONS = "lessons_screen"
        const val CARD_TAG_PREFIX = "project_card_"

        fun projectId(n: Int): ProjectId = ProjectId("00000000-0000-4000-8000-%012d".format(n))

        fun cardTag(n: Int): String = ProjectsTestTags.card(projectId(n))
    }
}
