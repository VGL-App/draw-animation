package com.vgl.draw.animation.feature.lessons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.content.LessonLoadFailure
import com.vgl.draw.animation.core.lessons.progress.CompletedLesson
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.feature.lessons.data.LessonOpenResult
import java.io.IOException
import java.lang.reflect.Proxy
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * [LessonDoneViewModel] over fakes that share one progress state: a lesson marked done shows in the progress the
 * view model reads (plan T-053, section 4). The lesson done is started at 1 000 ms and marked done at 61 000 ms.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LessonDoneViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeLessonsRepository()
    private val store = FakeLessonProgressStore(CallLog(), repository.progressState)
    private val results = FakeLessonResults(store)
    private val opener = FakeLessonOpener()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private fun savedState(lessonId: String = BALL) =
        SavedStateHandle(mapOf("lessonId" to lessonId, "projectId" to testProjectId(9).value))

    private fun viewModel(savedState: SavedStateHandle = savedState()) = LessonDoneViewModel(
        savedState = savedState,
        repository = repository,
        results = results,
        opener = opener,
        featureFlags = flags,
        analytics = analytics,
        logger = logger,
    )

    /** Puts [lessonId] at its last step, and [done] among the lessons done. */
    private fun start(lessonId: String = BALL, done: Collection<String> = emptyList()) {
        repository.progressState.value = LessonProgress(
            completed = done.associateWith { CompletedLesson(testProjectId(2).value) },
            inProgress = mapOf(lessonId to attempt(step = 5)),
        )
    }

    private fun LessonDoneViewModel.ready(): LessonDoneUiState.Ready {
        val state = uiState.value
        assertTrue("shows the result: $state", state is LessonDoneUiState.Ready)
        return state as LessonDoneUiState.Ready
    }

    private fun completed(lessonId: String, group: String, durationMs: Long = 60_000L) = AnalyticsEvent(
        "lesson_complete",
        mapOf("lesson_id" to lessonId, "group" to group, "duration_ms" to durationMs.toString()),
    )

    /** An image that no test reads: the interface alone, without native graphics. */
    private fun image(): ImageBitmap = Proxy.newProxyInstance(
        ImageBitmap::class.java.classLoader,
        arrayOf(ImageBitmap::class.java),
    ) { proxy, method, args ->
        when (method.name) {
            "equals" -> proxy === args[0]
            "hashCode" -> System.identityHashCode(proxy)
            "toString" -> "image"
            else -> error("not used")
        }
    } as ImageBitmap

    @Test
    fun ready_fromProject() = runTest {
        start()
        val preview = CompletableDeferred<ImageBitmap?>()
        results.previewFor = { preview.await() }
        val viewModel = viewModel()
        runCurrent()

        val animation = AnimationUi(
            preview = null,
            frameCount = 12,
            seconds = 1.0,
            aspectRatio = 9f / 16f,
            background = Color(ProjectBackgroundColors.WHITE),
        )
        val state = LessonDoneUiState.Ready(
            number = 1,
            name = "Bouncing ball",
            animation = animation,
            next = "Squash and stretch",
            allDone = false,
            canExport = true,
            notSaved = false,
        )
        assertEquals("shows before the picture is drawn", state, viewModel.uiState.value)
        assertEquals(listOf(testProjectId(9)), results.projectCalls)
        assertEquals(testProjectId(9), viewModel.projectId)

        val image = image()
        preview.complete(image)
        runCurrent()
        assertSame(image, viewModel.ready().animation!!.preview)
        assertEquals(state.copy(animation = animation.copy(preview = image)), viewModel.uiState.value)
    }

    @Test
    fun ready_shapeAndBackground() = runTest {
        start()
        results.projectFor = {
            doneProject(
                aspectRatio = AspectRatio.LANDSCAPE_16_9,
                background = Background.Solid(BackgroundColor.BLUE),
            )
        }
        val animation = viewModel().also { runCurrent() }.ready().animation!!
        assertEquals(16f / 9f, animation.aspectRatio, 0.001f)
        assertEquals(Color(ProjectBackgroundColors.BLUE), animation.background)
    }

    @Test
    fun longTitle_notCut() = runTest {
        start()
        val title = "A lesson title that is forty letters now"
        assertEquals(40, title.length)
        repository.state.value = LessonLibraryState.Ready(
            TEST_VERSION,
            testIndex(testLessons.map { if (it.id == BALL) it.copy(title = title) else it }),
        )
        val state = viewModel().also { runCurrent() }.ready()
        assertEquals(title, state.name)
        assertEquals(1, state.number)
    }

    @Test
    fun seconds_countHolds() = runTest {
        start()
        results.projectFor = { doneProject(holds = listOf(1, 2, 4), frameRate = FrameRate.FPS_8) }
        val animation = viewModel().also { runCurrent() }.ready().animation!!
        assertEquals(3, animation.frameCount)
        assertEquals(0.875, animation.seconds, 0.0001)

        results.projectFor = { doneProject(holds = listOf(1, 2, 9), frameRate = FrameRate.FPS_8) }
        assertEquals(0.875, viewModel().also { runCurrent() }.ready().animation!!.seconds, 0.0001)
    }

    @Test
    fun opened_marksDoneAndLogsOnce() = runTest {
        start()
        val savedState = savedState()
        viewModel(savedState)
        runCurrent()
        assertEquals(listOf(BALL), results.completeCalls)
        assertEquals(setOf(BALL), repository.progressState.value.completed.keys)
        assertEquals(emptySet<String>(), repository.progressState.value.inProgress.keys)
        assertEquals(listOf(completed(BALL, "basics")), analytics.events)

        // The system stopped the app and the user comes back.
        viewModel(savedState)
        runCurrent()
        assertEquals("asked again", 2, results.completeCalls.size)
        assertEquals("no second event", 1, analytics.events.size)
    }

    @Test
    fun doneAgain_logsAgain() = runTest {
        start()
        viewModel()
        runCurrent()
        assertEquals(1, analytics.events.size)

        store.start(BALL, attempt(step = 5).copy(startedAtMillis = 31_000L))
        viewModel()
        runCurrent()
        assertEquals(
            listOf(completed(BALL, "basics"), completed(BALL, "basics", durationMs = 30_000L)),
            analytics.events,
        )
    }

    @Test
    fun closedAtOnce_stillMarked() = runTest {
        start()
        val gate = CompletableDeferred<Unit>()
        results.beforeComplete = { gate.await() }
        // The lesson list comes only after the screen is gone, too.
        val library = repository.state.value
        repository.state.value = null
        val owner = ViewModelStore()
        owner.put("done", viewModel())
        runCurrent()
        assertEquals(listOf(BALL), results.completeCalls)

        owner.clear()
        assertEquals("control: not marked yet", emptySet<String>(), repository.progressState.value.completed.keys)
        gate.complete(Unit)
        runCurrent()
        assertEquals(setOf(BALL), repository.progressState.value.completed.keys)
        repository.state.value = library
        runCurrent()
        assertEquals(listOf(completed(BALL, "basics")), analytics.events)
    }

    @Test
    fun markFails_retryMarks() = runTest {
        start()
        results.beforeComplete = { throw IOException("disk full") }
        val viewModel = viewModel()
        runCurrent()
        assertTrue(viewModel.ready().notSaved)
        assertEquals("the rest of the screen shows", "Squash and stretch", viewModel.ready().next)
        assertEquals(emptyList<AnalyticsEvent>(), analytics.events)

        // Fails again: still says so.
        viewModel.onSaveRetry()
        runCurrent()
        assertEquals(2, results.completeCalls.size)
        assertTrue(viewModel.ready().notSaved)

        // Two quick taps try once.
        val gate = CompletableDeferred<Unit>()
        results.beforeComplete = { gate.await() }
        viewModel.onSaveRetry()
        viewModel.onSaveRetry()
        runCurrent()
        assertEquals(3, results.completeCalls.size)
        assertTrue("until it is saved", viewModel.ready().notSaved)
        gate.complete(Unit)
        runCurrent()
        assertFalse(viewModel.ready().notSaved)
        assertEquals(listOf(completed(BALL, "basics")), analytics.events)

        // Nothing left to save.
        viewModel.onSaveRetry()
        runCurrent()
        assertEquals(3, results.completeCalls.size)
    }

    @Test
    fun exportFlag_hidesButton() = runTest {
        start()
        flags.export.value = false
        val viewModel = viewModel()
        runCurrent()
        assertFalse(viewModel.ready().canExport)
        flags.export.value = true
        runCurrent()
        assertTrue(viewModel.ready().canExport)
        flags.export.value = false
        runCurrent()
        assertFalse(viewModel.ready().canExport)
    }

    @Test
    fun next_crossesGroups() = runTest {
        start("flip-book-loop", done = listOf("stick-figure-walk"))
        repository.state.value = LessonLibraryState.Ready("v7", testIndex(mixedLessons()))
        opener.openFor = { LessonOpenResult.Ready(testProjectId(3), resumed = false) }
        val viewModel = viewModel(savedState("flip-book-loop"))
        runCurrent()
        assertEquals(5, viewModel.ready().number)
        assertEquals("Stick figure walk", viewModel.ready().next)

        viewModel.onNext()
        viewModel.onNext()
        runCurrent()
        assertEquals(listOf("stick-figure-walk"), opener.calls)
        assertEquals(listOf("v7"), opener.versions)
        assertEquals(LessonOpeningUi.Opening("stick-figure-walk", "Stick figure walk"), viewModel.opening.value)
        assertEquals(
            LessonToOpen(testProjectId(3), "stick-figure-walk", "motion", resumed = false),
            viewModel.ready.value,
        )
        viewModel.onLessonOpened()
        assertNull(viewModel.ready.value)
        assertNull(viewModel.opening.value)
        assertEquals(
            AnalyticsEvent(
                "lesson_start",
                mapOf("lesson_id" to "stick-figure-walk", "group" to "motion", "resumed" to "false"),
            ),
            analytics.events.last(),
        )
    }

    @Test
    fun editorOff_comingSoon() = runTest {
        start()
        flags.editor.value = false
        val viewModel = viewModel()
        var comingSoon = 0
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.comingSoon.collect { comingSoon++ }
        }
        runCurrent()
        viewModel.onNext()
        runCurrent()
        assertEquals(1, comingSoon)
        assertEquals(emptyList<String>(), opener.calls)
        assertNull(viewModel.opening.value)
        assertEquals("Squash and stretch", viewModel.ready().next)
    }

    private val otherLessons = testLessons.map { it.id } - LAST

    @Test
    fun lastLesson_allDone() = runTest {
        start(LAST, done = otherLessons)
        val gate = CompletableDeferred<Unit>()
        results.beforeComplete = { gate.await() }
        val viewModel = viewModel(savedState(LAST))
        runCurrent()
        assertEquals(18, viewModel.ready().number)
        assertEquals("Fireworks", viewModel.ready().name)
        assertNull(viewModel.ready().next)
        assertFalse("not marked yet", viewModel.ready().allDone)

        gate.complete(Unit)
        runCurrent()
        assertTrue(viewModel.ready().allDone)
        // Nothing to open.
        viewModel.onNext()
        runCurrent()
        assertEquals(emptyList<String>(), opener.calls)
    }

    @Test
    fun lastLesson_notAllDone_noClaim() = runTest {
        start(LAST, done = otherLessons - "jump")
        val viewModel = viewModel(savedState(LAST))
        runCurrent()
        assertTrue("control: marked", LAST in repository.progressState.value.completed)
        assertNull(viewModel.ready().next)
        assertFalse(viewModel.ready().allDone)
    }

    @Test
    fun markFails_lastLesson_noClaim() = runTest {
        start(LAST, done = otherLessons)
        results.beforeComplete = { throw IOException("disk full") }
        val viewModel = viewModel(savedState(LAST))
        runCurrent()
        assertTrue(viewModel.ready().notSaved)
        assertFalse(viewModel.ready().allDone)

        results.beforeComplete = {}
        viewModel.onSaveRetry()
        runCurrent()
        assertFalse(viewModel.ready().notSaved)
        assertTrue(viewModel.ready().allDone)
    }

    /** The screen without the lesson in a list: the project's name, no next lesson, one event of an unknown group. */
    private fun TestScope.assertShowsWithoutList(viewModel: LessonDoneViewModel) {
        val state = viewModel.ready()
        assertNull(state.number)
        assertEquals(doneProject().name, state.name)
        assertEquals(12, state.animation!!.frameCount)
        assertNull(state.next)
        assertFalse(state.allDone)
        assertTrue(state.canExport)
        assertEquals(listOf(completed(BALL, "unknown")), analytics.events)
        viewModel.onNext()
        runCurrent()
        assertEquals(emptyList<String>(), opener.calls)
        analytics.events.clear()
    }

    @Test
    fun libraryUnavailable_stillShows() = runTest {
        // Every other lesson is done: still nothing is claimed about a list that cannot be read.
        val others = testLessons.map { it.id } - BALL
        start(done = others)
        repository.state.value = LessonLibraryState.Unavailable(LessonLoadFailure.NETWORK)
        assertShowsWithoutList(viewModel().also { runCurrent() })

        // Still loading after two seconds.
        start(done = others)
        repository.libraryFor = {
            flow {
                emit(LessonLibraryState.Loading)
                awaitCancellation()
            }
        }
        val waiting = viewModel()
        advanceTimeBy(1_900)
        assertEquals(LessonDoneUiState.Loading, waiting.uiState.value)
        assertEquals("marked without waiting", setOf(BALL) + others, repository.progressState.value.completed.keys)
        advanceTimeBy(200)
        assertShowsWithoutList(waiting)

        // A newer list without this lesson.
        start(done = others)
        repository.libraryFor = {
            flow { emit(LessonLibraryState.Ready("v2", testIndex(testLessons.filter { it.id != BALL }))) }
        }
        assertShowsWithoutList(viewModel().also { runCurrent() })
    }

    @Test
    fun library_keptWhileOpen() = runTest {
        start()
        val viewModel = viewModel()
        runCurrent()
        repository.state.value = LessonLibraryState.Ready("v2", testIndex(testLessons.filter { it.id != BALL }))
        repository.progressState.update { it.copy(completed = it.completed + ("jump" to CompletedLesson("p"))) }
        runCurrent()
        assertEquals("Squash and stretch", viewModel.ready().next)
        viewModel.onNext()
        assertEquals(listOf(TEST_VERSION), opener.versions)
    }

    @Test
    fun projectUnreadable_nextStillWorks() = runTest {
        start()
        results.projectFor = { null }
        val viewModel = viewModel()
        runCurrent()
        val state = viewModel.ready()
        assertNull(state.animation)
        assertFalse(state.canExport)
        assertEquals(1, state.number)
        assertEquals("Bouncing ball", state.name)
        assertEquals(listOf(completed(BALL, "basics")), analytics.events)
        viewModel.onNext()
        assertEquals(listOf("squash-and-stretch"), opener.calls)
    }

    @Test
    fun logs_noNamesNoIds() = runTest {
        start()
        val viewModel = viewModel()
        runCurrent()
        results.projectFor = { null }
        results.beforeComplete = { throw IOException("disk full") }
        viewModel()
        runCurrent()
        val lines = logger.entries.map { it.message }
        assertTrue("$lines", "done: marked" in lines)
        assertTrue("$lines", "done: preview not read" in lines)
        assertTrue("$lines", "done: project not read" in lines)
        assertTrue("$lines", "done: not saved IOException" in lines)
        val private = listOf("Bouncing", BALL, testProjectId(9).value, viewModel.ready().name!!)
        assertTrue("$lines", lines.none { line -> private.any { it in line } })
    }

    private companion object {
        const val BALL = "bouncing-ball"
        const val LAST = "fireworks"
    }
}
