package com.vgl.draw.animation.feature.lessons

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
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
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.data.LessonOpenResult
import com.vgl.draw.animation.feature.lessons.navigation.LessonDoneDestination
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [LessonDoneRoute] in a `NavHost`, with a real [LessonDoneViewModel] that reads its lesson and its project from the
 * saved state navigation fills, as in [LessonsRouteTest]. The fake ad stays on screen until the test ends it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
class LessonDoneRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeLessonsRepository()
    private val store = FakeLessonProgressStore(CallLog(), repository.progressState)
    private val results = FakeLessonResults(store)
    private val opener = FakeLessonOpener()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val opened = mutableListOf<ProjectId>()
    private val exported = mutableListOf<ProjectId>()
    private var closes = 0
    private var comingSoon = 0
    private var adCalls = 0
    private val adFinishes = mutableListOf<() -> Unit>()

    /** Set by a test that leaves for another screen, as the app shell does. */
    private var goTo: ((String) -> Unit)? = null

    private val events: List<String> get() = analytics.events.map { it.name }

    @Before
    fun startLesson() {
        repository.progressState.value = LessonProgress(inProgress = mapOf("bouncing-ball" to attempt(step = 5)))
    }

    private val fakeAd: @Composable (() -> Unit) -> () -> Unit = { onFinished ->
        val current = rememberUpdatedState(onFinished)
        remember {
            {
                adCalls++
                adFinishes += { current.value() }
            }
        }
    }

    private fun NavGraphBuilder.lessonDone() {
        composable<LessonDoneDestination> {
            val viewModel = viewModel {
                LessonDoneViewModel(
                    savedState = createSavedStateHandle(),
                    repository = repository,
                    results = results,
                    opener = opener,
                    featureFlags = flags,
                    analytics = analytics,
                    logger = RecordingAppLogger(),
                )
            }
            LessonDoneRoute(
                onClose = { closes++ },
                onOpenLesson = {
                    opened += it
                    goTo?.invoke("editor")
                    true
                },
                onExport = {
                    exported += it
                    goTo?.invoke("export")
                },
                onComingSoon = { comingSoon++ },
                viewModel = viewModel,
                nextAd = fakeAd,
                doneNative = { FakeNative(it) },
            )
        }
    }

    private lateinit var nav: NavHostController

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            nav = rememberNavController()
            NavHost(nav, startDestination = LessonDoneDestination("bouncing-ball", testProjectId(9).value)) {
                lessonDone()
                composable("editor") {}
                composable("export") {}
            }
        }
    }

    /** The one content lambda of the test, set again after a recreation, as the app sets one content in `onCreate`. */
    private val content: @Composable () -> Unit = { Content() }

    private fun show() {
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun step() = composeRule.mainClock.advanceTimeBy(CLOCK_STEP)

    /** The click of a button, taken now and run later: the test rule finds no node in an activity not resumed. */
    private fun clickOf(tag: String): () -> Boolean =
        composeRule.onNodeWithTag(tag).fetchSemanticsNode().config[SemanticsActions.OnClick].action!!

    /** Taps "Next lesson" without waiting for idle: the spinner of the dialog runs on until the gate opens. */
    private fun tapNext(): CompletableDeferred<LessonOpenResult> {
        val gate = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { gate.await() }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(LessonDoneTestTags.NEXT).performClick()
        step()
        return gate
    }

    private fun CompletableDeferred<LessonOpenResult>.finish(n: Int = 1) {
        composeRule.runOnUiThread { complete(LessonOpenResult.Ready(testProjectId(n), resumed = false)) }
        step()
    }

    private fun finishAd(index: Int = adFinishes.lastIndex) {
        composeRule.runOnUiThread { adFinishes[index]() }
        step()
    }

    @Test
    fun export_ownProject_closeCloses() {
        show()
        composeRule.onNodeWithText("Lesson 1 · Bouncing ball").assertExists()
        composeRule.onNodeWithTag(LessonDoneTestTags.EXPORT).performClick()
        assertEquals(listOf(testProjectId(9)), exported)
        composeRule.onNodeWithTag(LessonDoneTestTags.CLOSE).performClick()
        assertEquals(1, closes)
        assertEquals("no ad on the way out", 0, adCalls)
    }

    @Test
    fun next_adThenOpen() {
        show()
        tapNext().finish()
        assertEquals(1, adCalls)
        assertEquals(emptyList<ProjectId>(), opened)
        assertTrue("the dialog covers the screen", exists(LessonsTestTags.OPEN_DIALOG))
        assertEquals(listOf("lesson_complete"), events)

        finishAd()
        assertEquals(listOf(testProjectId(1)), opened)
        assertEquals(listOf("lesson_complete", "lesson_start"), events)
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
        // A second onFinished opens nothing more.
        finishAd()
        assertEquals(1, opened.size)
        assertEquals(2, events.size)
    }

    @Test
    fun next_twiceFast_oneLesson() {
        show()
        val gate = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { gate.await() }
        composeRule.mainClock.autoAdvance = false
        val next = clickOf(LessonDoneTestTags.NEXT)
        composeRule.runOnUiThread {
            next()
            next()
        }
        step()
        gate.finish()
        assertEquals(listOf("squash-and-stretch"), opener.calls)
        assertEquals(1, adCalls)
        finishAd()
        assertEquals(1, opened.size)
    }

    @Test
    fun nextThenExport_sameFrame_onlyOne() {
        show()
        val gate = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { gate.await() }
        composeRule.mainClock.autoAdvance = false
        val next = clickOf(LessonDoneTestTags.NEXT)
        val export = clickOf(LessonDoneTestTags.EXPORT)
        composeRule.runOnUiThread {
            next()
            export()
        }
        step()
        assertEquals(listOf("squash-and-stretch"), opener.calls)
        assertEquals(emptyList<ProjectId>(), exported)
        // Ready, and waiting under the ad: still not.
        gate.finish()
        composeRule.runOnUiThread { export() }
        assertEquals(emptyList<ProjectId>(), exported)
        // Control: the same tap exports once the lesson has opened.
        finishAd()
        composeRule.runOnUiThread { export() }
        assertEquals(listOf(testProjectId(9)), exported)
    }

    /** The buttons still take taps while the screen animates away, below RESUMED. */
    @Test
    fun tapWhileLeaving_opensNothing() {
        show()
        goTo = { nav.navigate(it) }
        val buttons = listOf(LessonDoneTestTags.EXPORT, LessonDoneTestTags.NEXT, LessonDoneTestTags.CLOSE)
            .map(::clickOf)
        composeRule.mainClock.autoAdvance = false
        composeRule.runOnUiThread { buttons.first()() }
        assertEquals("control: the Export screen opens", listOf(testProjectId(9)), exported)
        composeRule.runOnUiThread { buttons.forEach { it() } }
        step()
        assertTrue("control: still fading out", exists(LessonDoneTestTags.SCREEN))
        composeRule.runOnUiThread { buttons.forEach { it() } }
        assertEquals(1, exported.size)
        assertEquals(emptyList<String>(), opener.calls)
        assertEquals(0, closes)
    }

    @Test
    fun lessonOpens_dialogGoneWhileFadingOut() {
        show()
        goTo = { nav.navigate(it) }
        tapNext().finish()
        assertTrue("control: the dialog is up under the ad", exists(LessonsTestTags.OPEN_DIALOG))
        finishAd()
        assertEquals("editor", nav.currentDestination?.route)
        assertTrue("control: still fading out", exists(LessonDoneTestTags.SCREEN))
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
    }

    @Test
    fun nextFails_noAd_retry() {
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        show()
        composeRule.onNodeWithTag(LessonDoneTestTags.NEXT).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(LessonsTestTags.OPEN_RETRY))
        assertEquals(0, adCalls)

        opener.openFor = { LessonOpenResult.Ready(testProjectId(1), resumed = false) }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(LessonsTestTags.OPEN_RETRY).performClick()
        step()
        assertEquals(1, adCalls)
        finishAd()
        assertEquals(listOf(testProjectId(1)), opened)
    }

    @Test
    fun nextBroken_startOver_opens() {
        opener.openFor = { LessonOpenResult.Broken }
        show()
        composeRule.onNodeWithTag(LessonDoneTestTags.NEXT).performClick()
        composeRule.waitForIdle()
        assertTrue(exists(LessonsTestTags.OPEN_START_OVER))
        assertEquals(0, adCalls)

        opener.openFor = { LessonOpenResult.Ready(testProjectId(1), resumed = false) }
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(LessonsTestTags.OPEN_START_OVER).performClick()
        step()
        assertEquals(listOf("squash-and-stretch", "squash-and-stretch"), opener.calls)
        assertEquals(listOf(false, true), opener.startOvers)
        assertEquals(1, adCalls)
        finishAd()
        assertEquals(listOf(testProjectId(1)), opened)
        assertEquals("one ad", 1, adCalls)
    }

    @Test
    fun cancel_staysHere() {
        show()
        val gate = tapNext()
        assertTrue(exists(LessonsTestTags.OPEN_DIALOG))
        Espresso.pressBack()
        step()
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
        gate.finish()
        assertEquals(0, adCalls)
        assertEquals(emptyList<ProjectId>(), opened)
        assertTrue(exists(LessonDoneTestTags.SCREEN))
        assertFalse(composeRule.activity.isFinishing)
    }

    @Test
    fun recreate_keepsScreen_noSecondEvent() {
        show()
        assertEquals(listOf("lesson_complete"), events)
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Lesson 1 · Bouncing ball").assertExists()
        composeRule.onNodeWithTag(LessonDoneTestTags.NEXT).assertExists()
        assertEquals(listOf("lesson_complete"), events)
    }

    @Test
    fun recreate_underAd_opensOnce() {
        show()
        tapNext().finish()
        assertEquals(1, adCalls)
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        repeat(3) { step() }
        assertEquals("opened without another ad", 1, adCalls)
        assertEquals(listOf(testProjectId(1)), opened)
        // The onFinished of the composition left behind opens nothing.
        finishAd(index = 0)
        assertEquals(1, opened.size)
        assertEquals(listOf("lesson_complete", "lesson_start"), events)
    }

    @Test
    fun openFinishesInBackground_noAdOnReturn() {
        show()
        val gate = tapNext()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.runOnUiThread { gate.complete(LessonOpenResult.Ready(testProjectId(1), resumed = false)) }
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        step()
        assertEquals(listOf(testProjectId(1)), opened)
        assertEquals(0, adCalls)
    }

    @Test
    fun editorOff_asksForComingSoon() {
        flags.editor.value = false
        show()
        composeRule.onNodeWithTag(LessonDoneTestTags.NEXT).performClick()
        composeRule.waitForIdle()
        assertEquals(1, comingSoon)
        assertEquals(0, adCalls)
        assertFalse(exists(LessonsTestTags.OPEN_DIALOG))
        assertTrue(exists(LessonDoneTestTags.SCREEN))
    }

    @Test
    fun notSaved_retrySaves() {
        results.beforeComplete = { throw IOException("disk full") }
        show()
        assertTrue(exists(LessonDoneTestTags.NOT_SAVED))
        assertEquals(emptyList<String>(), events)
        results.beforeComplete = {}
        composeRule.onNodeWithTag(LessonDoneTestTags.SAVE_RETRY).performClick()
        composeRule.waitForIdle()
        assertFalse(exists(LessonDoneTestTags.NOT_SAVED))
        assertEquals(listOf("lesson_complete"), events)
    }

    private companion object {
        const val CLOCK_STEP = 200L
    }
}
