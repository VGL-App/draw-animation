package com.vgl.draw.animation.feature.lessons

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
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
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.data.LessonOpenResult
import com.vgl.draw.animation.feature.lessons.navigation.LessonsDestination
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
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
    private val opener = FakeLessonOpener()
    private val analytics = RecordingAnalytics()
    private val flags = FakeFeatureFlags()
    private val opened = mutableListOf<ProjectId>()
    private var comingSoon = 0

    /** False once the user left the screen, as the app shell then answers. */
    private var onLessons = true
    private var adCalls = 0

    /** Set by a test that leaves for another screen, as the app shell does; the others stay on the Lessons screen. */
    private var goToEditor: (() -> Unit)? = null

    /** The `onFinished` of every ad asked for; the fake ad stays on screen until the test calls it. */
    private val adFinishes = mutableListOf<() -> Unit>()

    private val fakeAd: @Composable (() -> Unit) -> () -> Unit = { onFinished ->
        val current = rememberUpdatedState(onFinished)
        remember {
            {
                adCalls++
                adFinishes += { current.value() }
            }
        }
    }

    private fun NavGraphBuilder.lessons() {
        composable<LessonsDestination> {
            val viewModel = viewModel {
                LessonsViewModel(createSavedStateHandle(), repository, opener, flags, analytics, logger)
            }
            LessonsRoute(
                onOpenLesson = {
                    if (onLessons) {
                        opened += it
                        goToEditor?.invoke()
                    }
                    onLessons
                },
                onComingSoon = { comingSoon++ },
                viewModel = viewModel,
                startAd = fakeAd,
            )
        }
    }

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            NavHost(navController = rememberNavController(), startDestination = LessonsDestination) {
                lessons()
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

    private fun tapCard(lessonId: String) {
        composeRule.onNodeWithTag(LessonsTestTags.card(lessonId)).performClick()
        composeRule.waitForIdle()
    }

    /** Opens the lesson without waiting for idle: the spinner of the dialog runs on until the test opens the gate. */
    private fun tapCardAndOpen(lessonId: String): CompletableDeferred<LessonOpenResult> {
        val gate = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { gate.await() }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(LessonsTestTags.card(lessonId)).performClick()
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        return gate
    }

    private fun finishAd(index: Int = adFinishes.lastIndex) {
        composeRule.runOnUiThread { adFinishes[index]() }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
    }

    /** The lesson is ready and the fake ad is up; the dialog stays, so the clock is moved by hand. */
    private fun tapCardUntilAd(lessonId: String, n: Int) {
        val gate = tapCardAndOpen(lessonId)
        composeRule.runOnUiThread { gate.complete(LessonOpenResult.Ready(testProjectId(n), resumed = false)) }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
    }

    @Test
    fun ad_thenOpen() {
        show()
        tapCardUntilAd("bouncing-ball", 1)
        assertEquals(1, adCalls)
        assertEquals(emptyList<ProjectId>(), opened)
        assertTrue("the dialog covers the list", exists(LessonsTestTags.OPEN_DIALOG))
        assertEquals(0, analytics.events.size)

        finishAd()
        assertEquals(listOf(testProjectId(1)), opened)
        assertEquals(1, analytics.events.size)
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
        // A second onFinished opens nothing more.
        finishAd()
        assertEquals(1, opened.size)
    }

    /** The Lessons screen still shows while it fades out, but its entry has stopped: the dialog must go all the same. */
    @Test
    fun editorOpens_dialogGoneWhileFadingOut() {
        lateinit var nav: NavHostController
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                nav = rememberNavController()
                NavHost(navController = nav, startDestination = LessonsDestination) {
                    lessons()
                    composable("editor") {}
                }
            }
        }
        composeRule.waitForIdle()
        goToEditor = { nav.navigate("editor") }
        tapCardUntilAd("bouncing-ball", 1)
        assertTrue("control: the dialog is up under the ad", exists(LessonsTestTags.OPEN_DIALOG))

        finishAd()
        assertEquals("editor", nav.currentDestination?.route)
        assertTrue("control: still fading out", exists(LessonsTestTags.SCREEN))
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
    }

    @Test
    fun secondLesson_adAgain() {
        show()
        for ((index, open) in listOf("bouncing-ball" to 1, "pendulum" to 2, "pendulum" to 2).withIndex()) {
            tapCardUntilAd(open.first, open.second)
            assertEquals(index + 1, adCalls)
            finishAd()
        }
        assertEquals(listOf(1, 2, 2).map(::testProjectId), opened)
        assertEquals(3, analytics.events.size)
    }

    @Test
    fun openFails_noAd() {
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        show()
        tapCard("bouncing-ball")
        assertTrue(exists(LessonsTestTags.OPEN_RETRY))
        assertEquals(0, adCalls)
        assertEquals(emptyList<ProjectId>(), opened)

        composeRule.onNodeWithTag(LessonsTestTags.OPEN_CANCEL).performClick()
        composeRule.waitForIdle()
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
        assertEquals(0, adCalls)
    }

    @Test
    fun broken_startOver_adOnce_thenOpen() {
        opener.openFor = { LessonOpenResult.Broken }
        show()
        tapCard("bouncing-ball")
        assertTrue(exists(LessonsTestTags.OPEN_START_OVER))
        assertEquals("no ad for the message", 0, adCalls)
        assertEquals(emptyList<ProjectId>(), opened)

        opener.openFor = { LessonOpenResult.Ready(testProjectId(1), resumed = false) }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(LessonsTestTags.OPEN_START_OVER).performClick()
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals(listOf(false, true), opener.startOvers)
        assertEquals(1, adCalls)
        assertEquals(emptyList<ProjectId>(), opened)

        finishAd()
        assertEquals(listOf(testProjectId(1)), opened)
        assertEquals(1, adCalls)
        val event = analytics.events.single()
        assertEquals("lesson_start", event.name)
        assertEquals("false", event.params["resumed"])
    }

    @Test
    fun cancel_noAd() {
        show()
        val gate = tapCardAndOpen("bouncing-ball")
        assertTrue(exists(LessonsTestTags.OPEN_DIALOG))
        Espresso.pressBack()
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
        composeRule.runOnUiThread { gate.complete(LessonOpenResult.Ready(testProjectId(1), resumed = false)) }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals(0, adCalls)
        assertEquals(emptyList<ProjectId>(), opened)
        assertFalse(composeRule.activity.isFinishing)
    }

    /** Recreates while the dialog's spinner runs: no wait for idle, the clock is moved by hand. */
    private fun recreateUnderDialog() {
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        repeat(3) { composeRule.mainClock.advanceTimeBy(CLOCK_STEP) }
    }

    @Test
    fun recreate_whileOpening_opensOnce() {
        show()
        val gate = tapCardAndOpen("bouncing-ball")
        recreateUnderDialog()
        assertTrue("the dialog is back", exists(LessonsTestTags.OPEN_DIALOG))
        composeRule.runOnUiThread { gate.complete(LessonOpenResult.Ready(testProjectId(1), resumed = false)) }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals(listOf("bouncing-ball"), opener.calls)
        assertEquals(1, adCalls)
        finishAd()
        assertEquals(listOf(testProjectId(1)), opened)
    }

    @Test
    fun recreate_underAd_opensOnce() {
        show()
        tapCardUntilAd("bouncing-ball", 1)
        assertEquals(1, adCalls)
        recreateUnderDialog()
        assertEquals("opened without another ad", 1, adCalls)
        assertEquals(listOf(testProjectId(1)), opened)
        assertEquals(1, analytics.events.size)

        // The next lesson waits under its own ad: the onFinished of the composition left behind does not open it.
        tapCardUntilAd("pendulum", 2)
        assertEquals(2, adCalls)
        finishAd(index = 0)
        assertEquals(listOf(testProjectId(1)), opened)
        finishAd()
        assertEquals(listOf(testProjectId(1), testProjectId(2)), opened)
    }

    @Test
    fun openFinishesInBackground_noAdOnReturn() {
        show()
        val gate = tapCardAndOpen("bouncing-ball")
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.runOnUiThread { gate.complete(LessonOpenResult.Ready(testProjectId(1), resumed = false)) }
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals(listOf(testProjectId(1)), opened)
        assertEquals(0, adCalls)
    }

    @Test
    fun editorOff_asksForComingSoon() {
        flags.editor.value = false
        show()
        tapCard("bouncing-ball")
        assertEquals(1, comingSoon)
        assertEquals(0, adCalls)
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
    }

    /** The list still takes taps while the screen animates away, below RESUMED: nothing opens over the new screen. */
    @Test
    fun tapWhileLeaving_opensNothing() {
        show()
        // Taken while resumed: the test rule finds no node in an activity that is not.
        val card = composeRule.onNodeWithTag(LessonsTestTags.card("bouncing-ball")).fetchSemanticsNode()
        val tap = card.config[SemanticsActions.OnClick].action!!
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.runOnUiThread { tap() }
        assertEquals(emptyList<String>(), opener.calls)
        // Control: the same tap opens the lesson once the screen is back.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        tapCardUntilAd("bouncing-ball", 1)
        assertEquals(listOf("bouncing-ball"), opener.calls)
    }

    /** Goes from an empty screen to the Lessons screen and stops the clock while it fades in, below RESUMED. */
    private fun navigateAndStopWhileEntering(): NavHostController {
        lateinit var nav: NavHostController
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                nav = rememberNavController()
                NavHost(navController = nav, startDestination = "list") {
                    composable("list") {}
                    lessons()
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { nav.navigate(LessonsDestination) }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals("still fading in", Lifecycle.State.STARTED, nav.currentBackStackEntry!!.lifecycle.currentState)
        return nav
    }

    @Test
    fun tapWhileEntering_opens() {
        navigateAndStopWhileEntering()
        composeRule.onNodeWithTag(LessonsTestTags.card("bouncing-ball")).performClick()
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals(listOf("bouncing-ball"), opener.calls)
        assertEquals(1, adCalls)
    }

    /** Back before the screen finished fading in: its entry stops without a pause, and the cards still take taps. */
    @Test
    fun tapAfterLeavingWhileEntering_opensNothing() {
        val nav = navigateAndStopWhileEntering()
        composeRule.runOnUiThread { nav.popBackStack() }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        // Control: the card is still there to tap.
        composeRule.onNodeWithTag(LessonsTestTags.card("bouncing-ball")).performClick()
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals(emptyList<String>(), opener.calls)
        assertEquals(0, adCalls)
    }

    @Test
    fun userLeftMeanwhile_noEvent() {
        onLessons = false
        show()
        tapCardUntilAd("bouncing-ball", 1)
        finishAd()
        assertEquals(emptyList<ProjectId>(), opened)
        assertEquals("nothing opened, nothing logged", 0, analytics.events.size)
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))

        // Nothing is stuck: the next tap opens its lesson.
        onLessons = true
        tapCardUntilAd("pendulum", 2)
        finishAd()
        assertEquals(listOf(testProjectId(2)), opened)
        assertEquals(1, analytics.events.size)
    }

    private companion object {
        const val CLOCK_STEP = 200L
    }
}
