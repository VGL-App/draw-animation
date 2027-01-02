package com.vgl.draw.animation.feature.lessons

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.content.LessonLoadFailure
import com.vgl.draw.animation.core.lessons.progress.CompletedLesson
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.lessons.data.LessonOpenResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Unit tests of [LessonsViewModel] over [FakeLessonsRepository]. The states are recorded by a collector on an
 * unconfined dispatcher, and the fake changes one state at a time, so no state between two changes is skipped.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LessonsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeLessonsRepository()
    private val logger = RecordingAppLogger()

    private val opener = FakeLessonOpener()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()

    private fun viewModel(savedState: SavedStateHandle = SavedStateHandle()) = LessonsViewModel(
        savedState = savedState,
        repository = repository,
        opener = opener,
        featureFlags = flags,
        analytics = analytics,
        logger = logger,
    )

    /** Every state of [viewModel] from now on, the current one first. */
    private fun TestScope.statesOf(viewModel: LessonsViewModel): List<LessonsUiState> {
        val states = mutableListOf<LessonsUiState>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect { states += it } }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.thumbnails.collect {} }
        runCurrent()
        return states
    }

    private fun LessonsViewModel.ready(): LessonsUiState.Ready {
        val state = uiState.value
        assertTrue("the list shows: $state", state is LessonsUiState.Ready)
        return state as LessonsUiState.Ready
    }

    private fun LessonsViewModel.cards(): List<LessonCardUi> = ready().sections.flatMap { it.cards }

    private fun LessonsViewModel.card(lessonId: String): LessonCardUi = cards().single { it.lessonId == lessonId }

    private fun LessonsViewModel.section(groupId: String): LessonSectionUi = ready().sections.single {
        it.id == groupId
    }

    private fun ready(version: String = TEST_VERSION) = LessonLibraryState.Ready(version, testIndex())

    private fun image(): ImageBitmap = FakeImageBitmap()

    @Test
    fun ready_listsEveryLessonInOrder() = runTest {
        // The index lists the lessons with the groups mixed: the screen orders them by group, then by the index.
        repository.state.value = LessonLibraryState.Ready(TEST_VERSION, testIndex(mixedLessons()))
        val viewModel = viewModel()
        statesOf(viewModel)

        val state = viewModel.ready()
        assertEquals(testGroups.map { LessonFilterUi(it.id, it.title) }, state.filters)
        assertNull(state.selectedGroup)
        assertEquals(listOf("basics", "motion", "characters", "effects"), state.sections.map { it.id })
        assertEquals(listOf("Basics", "Motion", "Characters", "Effects"), state.sections.map { it.title })
        assertEquals(listOf(5, 4, 5, 4), state.sections.map { it.lessonCount })
        assertEquals(listOf(5, 4, 5, 4), state.sections.map { it.cards.size })
        assertEquals(testLessons.map { it.id }, viewModel.cards().map { it.lessonId })
        assertEquals(18, viewModel.cards().map { it.lessonId }.toSet().size)
        assertEquals(
            listOf(1, 2, 3, 4, 5, 1, 2, 3, 4, 1, 2, 3, 4, 5, 1, 2, 3, 4),
            viewModel.cards().map { it.number },
        )
        val card = viewModel.card("stick-figure-walk")
        assertEquals(
            LessonCardUi(
                lessonId = "stick-figure-walk",
                thumbnailKey = "v1/stick-figure-walk",
                groupTitle = "Motion",
                number = 1,
                title = "Stick figure walk",
                minutes = 8,
                frameCount = 24,
                done = false,
                progress = null,
            ),
            card,
        )
    }

    @Test
    fun progress_doneAndHalfway() = runTest {
        repository.progressState.value = LessonProgress(
            completed = mapOf(
                "bouncing-ball" to CompletedLesson("p1"),
                // Done, then started again: still only "Done".
                "pendulum" to CompletedLesson("p3"),
            ),
            inProgress = mapOf(
                // Step 3 of 6.
                "squash-and-stretch" to attempt(step = 2, stepCount = 6),
                "pendulum" to attempt(step = 1, stepCount = 6),
            ),
        )
        val viewModel = viewModel()
        statesOf(viewModel)

        assertTrue(viewModel.card("bouncing-ball").done)
        assertNull(viewModel.card("bouncing-ball").progress)
        assertEquals(false, viewModel.card("squash-and-stretch").done)
        assertEquals(0.5f, viewModel.card("squash-and-stretch").progress!!, 0.0001f)
        assertEquals(false, viewModel.card("ease-in-and-out").done)
        assertNull(viewModel.card("ease-in-and-out").progress)
        assertTrue(viewModel.card("pendulum").done)
        assertNull(viewModel.card("pendulum").progress)
        assertEquals(2, viewModel.section("basics").doneCount)
        assertEquals(5, viewModel.section("basics").lessonCount)
        assertEquals(0, viewModel.section("motion").doneCount)

        // The progress changes while the screen is open: the lesson in progress is done, one of Motion too.
        repository.progressState.value = LessonProgress(
            completed = mapOf(
                "bouncing-ball" to CompletedLesson("p1"),
                "pendulum" to CompletedLesson("p3"),
                "squash-and-stretch" to CompletedLesson("p2"),
                "jump" to CompletedLesson("p4"),
            ),
        )
        runCurrent()
        assertTrue(viewModel.card("squash-and-stretch").done)
        assertNull(viewModel.card("squash-and-stretch").progress)
        assertEquals(3, viewModel.section("basics").doneCount)
        assertEquals(1, viewModel.section("motion").doneCount)
        assertEquals(4, viewModel.section("motion").lessonCount)
    }

    @Test
    fun group_filtersThenAll() = runTest {
        val viewModel = viewModel()
        statesOf(viewModel)
        // Control: "All" first.
        assertNull(viewModel.ready().selectedGroup)
        assertEquals(18, viewModel.cards().size)

        viewModel.onSelectGroup("motion")
        runCurrent()
        assertEquals("motion", viewModel.ready().selectedGroup)
        assertEquals(listOf("motion"), viewModel.ready().sections.map { it.id })
        assertEquals(
            listOf("stick-figure-walk", "blink-and-look", "jump", "falling-leaf"),
            viewModel.cards().map { it.lessonId },
        )
        // Every filter button stays.
        assertEquals(4, viewModel.ready().filters.size)

        viewModel.onSelectGroup(null)
        runCurrent()
        assertNull(viewModel.ready().selectedGroup)
        assertEquals(testLessons.map { it.id }, viewModel.cards().map { it.lessonId })
    }

    @Test
    fun savedGroupGone_showsAll() = runTest {
        val savedState = SavedStateHandle(mapOf("group" to "effects"))
        val viewModel = viewModel(savedState)
        statesOf(viewModel)
        // Control: a saved group that is in the list shows alone.
        assertEquals("effects", viewModel.ready().selectedGroup)
        assertEquals(listOf("effects"), viewModel.ready().sections.map { it.id })

        // A newer list has no such group any more.
        val groups = testGroups.filter { it.id != "effects" }
        val lessons = testLessons.filter { it.groupId != "effects" }
        repository.state.value = LessonLibraryState.Ready(
            "v2",
            LessonIndex(groups, lessons),
        )
        runCurrent()
        assertNull(viewModel.ready().selectedGroup)
        assertEquals(listOf("basics", "motion", "characters"), viewModel.ready().sections.map { it.id })
        assertEquals(14, viewModel.cards().size)
    }

    @Test
    fun newViewModel_sameSavedState_keepsGroup() = runTest {
        val savedState = SavedStateHandle()
        val first = viewModel(savedState)
        statesOf(first)
        // Control: nothing chosen, nothing saved.
        assertNull(first.ready().selectedGroup)
        // `getStateFlow` puts its key in the handle with the default, so the values are read, not the keys.
        assertEquals(emptyList<Any>(), savedState.keys().mapNotNull { savedState.get<Any?>(it) })
        first.onSelectGroup("characters")
        runCurrent()

        // What the system keeps when it stops the app, given to a new view model.
        val restored = SavedStateHandle(savedState.keys().associateWith { savedState.get<Any?>(it) })
        val second = viewModel(restored)
        statesOf(second)
        assertEquals("characters", second.ready().selectedGroup)
        assertEquals(listOf("characters"), second.ready().sections.map { it.id })
    }

    @Test
    fun loading_thenReady() = runTest {
        repository.state.value = null
        val viewModel = viewModel()
        val states = statesOf(viewModel)
        assertEquals(listOf<LessonsUiState>(LessonsUiState.Starting), states)

        repository.state.value = LessonLibraryState.Loading
        runCurrent()
        assertEquals(LessonsUiState.Loading, viewModel.uiState.value)

        repository.state.value = ready()
        runCurrent()
        assertEquals(18, viewModel.cards().size)
        assertEquals(3, states.size)
        assertEquals(1, repository.libraryCollects)
    }

    @Test
    fun eachFailure_isError() = runTest {
        assertEquals(4, LessonLoadFailure.entries.size)
        LessonLoadFailure.entries.forEach { failure ->
            val repository = FakeLessonsRepository()
            val viewModel = LessonsViewModel(SavedStateHandle(), repository, opener, flags, analytics, logger)
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
            runCurrent()
            // Control: the list shows before the failure.
            assertTrue("$failure: ready first", viewModel.uiState.value is LessonsUiState.Ready)

            repository.state.value = LessonLibraryState.Unavailable(failure)
            runCurrent()
            assertEquals("$failure", LessonsUiState.Error, viewModel.uiState.value)
        }
    }

    @Test
    fun retry_showsLoadingThenList() = runTest {
        val second = CompletableDeferred<LessonLibraryState>()
        repository.libraryFor = { n ->
            if (n ==
                1
            ) {
                flowOf(LessonLibraryState.Unavailable(LessonLoadFailure.NETWORK))
            } else {
                flow { emit(second.await()) }
            }
        }
        val viewModel = viewModel()
        val states = statesOf(viewModel)
        assertEquals(LessonsUiState.Error, viewModel.uiState.value)
        assertEquals(1, repository.libraryCollects)

        viewModel.onRetry()
        runCurrent()
        assertEquals(LessonsUiState.Loading, viewModel.uiState.value)
        assertEquals(2, repository.libraryCollects)

        second.complete(ready())
        runCurrent()
        assertEquals(18, viewModel.cards().size)
        assertEquals(LessonsUiState.Error, states[0])
        assertEquals(LessonsUiState.Loading, states[1])
        assertEquals(3, states.size)
        assertTrue(
            "the retry is logged: ${logger.entries}",
            logger.entries.any { it.tag == "Lessons" && it.message.contains("retry") },
        )
    }

    @Test
    fun retryTwice_loadsOnce() = runTest {
        // The second load hangs: it reports no failure a second tap could be about.
        repository.libraryFor = { n ->
            if (n ==
                1
            ) {
                flowOf(LessonLibraryState.Unavailable(LessonLoadFailure.OTHER))
            } else {
                flow { awaitCancellation() }
            }
        }
        val viewModel = viewModel()
        statesOf(viewModel)
        assertEquals(LessonsUiState.Error, viewModel.uiState.value)
        assertEquals(1, repository.libraryCollects)

        viewModel.onRetry()
        viewModel.onRetry()
        runCurrent()
        assertEquals(2, repository.libraryCollects)
        assertEquals(LessonsUiState.Loading, viewModel.uiState.value)

        viewModel.onRetry()
        runCurrent()
        assertEquals(2, repository.libraryCollects)
    }

    @Test
    fun retry_failsAgain_canRetryAgain() = runTest {
        repository.libraryFor = { n ->
            if (n < 3) flowOf(LessonLibraryState.Unavailable(LessonLoadFailure.NETWORK)) else flowOf(ready())
        }
        val viewModel = viewModel()
        statesOf(viewModel)
        assertEquals(LessonsUiState.Error, viewModel.uiState.value)

        viewModel.onRetry()
        runCurrent()
        assertEquals(2, repository.libraryCollects)
        assertEquals(LessonsUiState.Error, viewModel.uiState.value)

        viewModel.onRetry()
        runCurrent()
        assertEquals(3, repository.libraryCollects)
        assertEquals(18, viewModel.cards().size)
    }

    @Test
    fun retry_whileReady_doesNothing() = runTest {
        val viewModel = viewModel()
        val states = statesOf(viewModel)
        assertEquals(18, viewModel.cards().size)
        assertEquals(1, repository.libraryCollects)

        viewModel.onRetry()
        runCurrent()
        assertEquals(1, repository.libraryCollects)
        assertEquals(1, states.size)

        // Control: after a failure the same call loads again.
        repository.state.value = LessonLibraryState.Unavailable(LessonLoadFailure.NOT_FOUND)
        runCurrent()
        assertEquals(LessonsUiState.Error, viewModel.uiState.value)
        viewModel.onRetry()
        runCurrent()
        assertEquals(2, repository.libraryCollects)
    }

    @Test
    fun cachedList_neverLoading() = runTest {
        // The list kept on the device comes first: Starting, then the list.
        repository.state.value = null
        val viewModel = viewModel()
        val states = statesOf(viewModel)
        repository.state.value = ready()
        runCurrent()
        assertEquals(2, states.size)
        assertEquals(LessonsUiState.Starting, states[0])
        assertTrue("${states[1]}", states[1] is LessonsUiState.Ready)

        // Control: a repository that reports Loading first puts it in the chain.
        val other = FakeLessonsRepository().apply { state.value = null }
        val otherViewModel = LessonsViewModel(SavedStateHandle(), other, opener, flags, analytics, logger)
        val otherStates = statesOf(otherViewModel)
        other.state.value = LessonLibraryState.Loading
        runCurrent()
        other.state.value = ready()
        runCurrent()
        assertEquals(3, otherStates.size)
        assertEquals(LessonsUiState.Starting, otherStates[0])
        assertEquals(LessonsUiState.Loading, otherStates[1])
        assertTrue("${otherStates[2]}", otherStates[2] is LessonsUiState.Ready)
    }

    @Test
    fun newerList_replacesList() = runTest {
        val viewModel = viewModel()
        statesOf(viewModel)
        // Control: the list kept on the device.
        assertEquals("v1/bouncing-ball", viewModel.card("bouncing-ball").thumbnailKey)
        assertEquals(18, viewModel.cards().size)

        // The background check finds a newer version: one lesson renamed, one gone.
        val lessons = testLessons.filter { it.id != "fireworks" }
            .map { if (it.id == "bouncing-ball") it.copy(title = "Bouncing ball 2") else it }
        repository.state.value = LessonLibraryState.Ready("v2", testIndex(lessons))
        runCurrent()
        assertEquals(17, viewModel.cards().size)
        assertEquals("Bouncing ball 2", viewModel.card("bouncing-ball").title)
        assertEquals("v2/bouncing-ball", viewModel.card("bouncing-ball").thumbnailKey)
        assertEquals(3, viewModel.section("effects").lessonCount)
        // The same collection: the list was not loaded again.
        assertEquals(1, repository.libraryCollects)
    }

    @Test
    fun thumbnail_loadsOnce() = runTest {
        val image = image()
        val pending = CompletableDeferred<ImageBitmap?>()
        repository.thumbnailFor = { pending.await() }
        val viewModel = viewModel()
        statesOf(viewModel)
        val card = viewModel.card("jump")
        assertEquals(emptyMap<String, ImageBitmap>(), viewModel.thumbnails.value)

        // The card asks again while the image loads, and again once it is there.
        viewModel.onThumbnailNeeded(card)
        viewModel.onThumbnailNeeded(card)
        runCurrent()
        assertEquals(listOf("v1/jump"), repository.thumbnailCalls)
        pending.complete(image)
        runCurrent()
        assertSame(image, viewModel.thumbnails.value["v1/jump"])
        viewModel.onThumbnailNeeded(card)
        runCurrent()
        assertEquals(listOf("v1/jump"), repository.thumbnailCalls)
        assertEquals(setOf("v1/jump"), viewModel.thumbnails.value.keys)
    }

    @Test
    fun thumbnail_failureTriedAgain() = runTest {
        val image = image()
        var result: ImageBitmap? = null
        repository.thumbnailFor = { result }
        val viewModel = viewModel()
        statesOf(viewModel)
        val card = viewModel.card("rain")

        viewModel.onThumbnailNeeded(card)
        runCurrent()
        assertEquals(listOf("v1/rain"), repository.thumbnailCalls)
        assertEquals(emptyMap<String, ImageBitmap>(), viewModel.thumbnails.value)

        // The card shows again: the image is asked for again, and kept once it loads.
        result = image
        viewModel.onThumbnailNeeded(card)
        runCurrent()
        assertEquals(listOf("v1/rain", "v1/rain"), repository.thumbnailCalls)
        assertSame(image, viewModel.thumbnails.value["v1/rain"])
    }

    private fun toOpen(n: Int, lessonId: String, group: String, resumed: Boolean = false) =
        LessonToOpen(testProjectId(n), lessonId, group, resumed)

    private fun TestScope.effectsOf(viewModel: LessonsViewModel): List<LessonsEffect> {
        val effects = mutableListOf<LessonsEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        return effects
    }

    @Test
    fun open_showsOpening_thenReady() = runTest {
        val gate = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { gate.await() }
        val viewModel = viewModel()
        assertNull(viewModel.opening.value)

        viewModel.onLessonClick("jump")
        val dialog = LessonOpeningUi.Opening("jump", "Jump")
        assertEquals(dialog, viewModel.opening.value)
        assertNull(viewModel.ready.value)

        gate.complete(LessonOpenResult.Ready(testProjectId(7), resumed = false))
        assertEquals(toOpen(7, "jump", "motion"), viewModel.ready.value)
        assertEquals("the dialog stays until the drawing screen shows", dialog, viewModel.opening.value)

        viewModel.onLessonOpened()
        assertNull(viewModel.opening.value)
        assertNull(viewModel.ready.value)
    }

    @Test
    fun openFails_retry_opens() = runTest {
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        val viewModel = viewModel()
        viewModel.onOpenRetry()
        assertEquals("nothing to retry", emptyList<String>(), opener.calls)

        viewModel.onLessonClick("jump")
        assertEquals(LessonOpeningUi.Failed("jump", "Jump"), viewModel.opening.value)
        assertNull(viewModel.ready.value)

        opener.openFor = { LessonOpenResult.Ready(testProjectId(7), resumed = false) }
        viewModel.onOpenRetry()
        assertEquals(listOf("jump", "jump"), opener.calls)
        assertEquals(toOpen(7, "jump", "motion"), viewModel.ready.value)
    }

    @Test
    fun openCancelled_backToList() = runTest {
        // An opener that does not stop when cancelled, as a blocked network read.
        val first = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { withContext(NonCancellable) { first.await() } }
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        viewModel.onOpenCancel()
        assertNull(viewModel.opening.value)

        val second = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { second.await() }
        viewModel.onLessonClick("rain")
        first.complete(LessonOpenResult.Ready(testProjectId(7), resumed = false))
        assertNull(viewModel.ready.value)
        assertEquals(LessonOpeningUi.Opening("rain", "Rain"), viewModel.opening.value)
        second.complete(LessonOpenResult.Ready(testProjectId(8), resumed = false))
        assertEquals(toOpen(8, "rain", "effects"), viewModel.ready.value)
    }

    @Test
    fun retry_lessonGoneFromList_dialogStays() = runTest {
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        repository.state.value =
            LessonLibraryState.Ready("v2", testIndex(testLessons.filterNot { it.id == "jump" }))
        viewModel.onOpenRetry()
        assertEquals(LessonOpeningUi.Failed("jump", "Jump"), viewModel.opening.value)
        assertEquals(1, opener.calls.size)
    }

    @Test
    fun failedCancelled_closesDialog() = runTest {
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        viewModel.onOpenCancel()
        assertNull(viewModel.opening.value)
        assertEquals(1, opener.calls.size)
    }

    @Test
    fun openBroken_startOver_opens() = runTest {
        opener.openFor = { LessonOpenResult.Broken }
        val viewModel = viewModel()
        viewModel.onOpenStartOver()
        assertEquals("nothing to start over", emptyList<String>(), opener.calls)

        viewModel.onLessonClick("jump")
        assertEquals(LessonOpeningUi.Broken("jump", "Jump"), viewModel.opening.value)
        assertNull(viewModel.ready.value)
        viewModel.onOpenRetry()
        assertEquals("Try again is for the other error", listOf("jump"), opener.calls)

        opener.openFor = { LessonOpenResult.Ready(testProjectId(7), resumed = false) }
        viewModel.onOpenStartOver()
        viewModel.onOpenStartOver()
        assertEquals(listOf("jump", "jump"), opener.calls)
        assertEquals(listOf(false, true), opener.startOvers)
        assertEquals(toOpen(7, "jump", "motion"), viewModel.ready.value)
        assertEquals(listOf("open: start over"), logger.entries.map { it.message }.filter { "start over" in it })
    }

    @Test
    fun startOver_fromFailed_doesNothing() = runTest {
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        viewModel.onOpenStartOver()
        assertEquals(LessonOpeningUi.Failed("jump", "Jump"), viewModel.opening.value)
        assertEquals(listOf("jump"), opener.calls)

        // Control: the same call works once the drawing is known to be broken, and "Try again" then opens as usual.
        opener.openFor = { LessonOpenResult.Broken }
        viewModel.onOpenRetry()
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        viewModel.onOpenStartOver()
        assertEquals(LessonOpeningUi.Failed("jump", "Jump"), viewModel.opening.value)
        viewModel.onOpenRetry()
        assertEquals(listOf(false, false, true, false), opener.startOvers)
    }

    @Test
    fun openBroken_cancel_changesNothing() = runTest {
        opener.openFor = { LessonOpenResult.Broken }
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        viewModel.onOpenCancel()
        assertNull(viewModel.opening.value)
        assertEquals(listOf(false), opener.startOvers)

        // Control: the lesson opens again, and can still start over.
        viewModel.onLessonClick("jump")
        assertEquals(LessonOpeningUi.Broken("jump", "Jump"), viewModel.opening.value)
        opener.openFor = { LessonOpenResult.Ready(testProjectId(7), resumed = false) }
        viewModel.onOpenStartOver()
        assertEquals(toOpen(7, "jump", "motion"), viewModel.ready.value)
    }

    @Test
    fun startOver_lessonGoneFromList_dialogStays() = runTest {
        opener.openFor = { LessonOpenResult.Broken }
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        repository.state.value =
            LessonLibraryState.Ready("v2", testIndex(testLessons.filterNot { it.id == "jump" }))
        viewModel.onOpenStartOver()
        assertEquals(LessonOpeningUi.Broken("jump", "Jump"), viewModel.opening.value)
        assertEquals(1, opener.calls.size)

        // Control: the same call starts over while the list has the lesson.
        repository.state.value = ready("v3")
        viewModel.onOpenStartOver()
        assertEquals(listOf(false, true), opener.startOvers)
        assertEquals(listOf(TEST_VERSION, "v3"), opener.versions)
    }

    @Test
    fun startOver_editorOff_comingSoon() = runTest {
        opener.openFor = { LessonOpenResult.Broken }
        val viewModel = viewModel()
        val effects = effectsOf(viewModel)
        viewModel.onLessonClick("jump")
        flags.editor.value = false
        viewModel.onOpenStartOver()
        assertEquals(listOf<LessonsEffect>(LessonsEffect.ComingSoon), effects)
        assertNull("the dialog leaves, so the message shows", viewModel.opening.value)
        assertEquals(listOf("jump"), opener.calls)
    }

    @Test
    fun cancelAfterReady_ignored() = runTest {
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        viewModel.onOpenCancel()
        assertEquals(toOpen(1, "jump", "motion"), viewModel.ready.value)
        assertEquals(LessonOpeningUi.Opening("jump", "Jump"), viewModel.opening.value)
    }

    @Test
    fun secondTap_ignored() = runTest {
        val gate = CompletableDeferred<LessonOpenResult>()
        opener.openFor = { gate.await() }
        val viewModel = viewModel()
        viewModel.onLessonClick("jump")
        viewModel.onLessonClick("rain")
        assertEquals("while opening", listOf("jump"), opener.calls)
        gate.complete(LessonOpenResult.Ready(testProjectId(7), resumed = false))
        viewModel.onLessonClick("rain")
        assertEquals("while ready", listOf("jump"), opener.calls)

        viewModel.onLessonOpened()
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        viewModel.onLessonClick("jump")
        viewModel.onLessonClick("rain")
        assertEquals("while the error shows", listOf("jump", "jump"), opener.calls)
        assertEquals("jump", viewModel.opening.value?.lessonId)
    }

    @Test
    fun opened_logsLessonStart() = runTest {
        val viewModel = viewModel()
        fun event(id: String, group: String, resumed: String) =
            AnalyticsEvent("lesson_start", mapOf("lesson_id" to id, "group" to group, "resumed" to resumed))

        viewModel.onLessonClick("jump")
        assertEquals("not before the drawing screen", emptyList<AnalyticsEvent>(), analytics.events)
        viewModel.onLessonOpened()
        viewModel.onLessonOpened()
        assertEquals(listOf(event("jump", "motion", "false")), analytics.events)

        opener.openFor = { LessonOpenResult.Ready(testProjectId(2), resumed = true) }
        viewModel.onLessonClick("rain")
        viewModel.onLessonOpened()
        assertEquals(event("rain", "effects", "true"), analytics.events.last())

        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        viewModel.onLessonClick("rain")
        viewModel.onOpenCancel()
        opener.openFor = { awaitCancellation() }
        viewModel.onLessonClick("rain")
        viewModel.onOpenCancel()
        viewModel.onLessonOpened()
        assertEquals(2, analytics.events.size)
    }

    @Test
    fun readyRestored_opensAndLogs() = runTest {
        val savedState = SavedStateHandle()
        opener.openFor = { LessonOpenResult.Ready(testProjectId(4), resumed = true) }
        viewModel(savedState).onLessonClick("jump")

        // The system stopped the app under the ad.
        val restored = viewModel(savedState)
        assertEquals(toOpen(4, "jump", "motion", resumed = true), restored.ready.value)
        restored.onLessonClick("rain")
        assertEquals("a tap opens nothing else", listOf("jump"), opener.calls)
        restored.onLessonOpened()
        restored.onLessonOpened()
        assertEquals(listOf("lesson_start"), analytics.events.map { it.name })
        assertNull(viewModel(savedState).ready.value)
    }

    @Test
    fun editorOff_comingSoon() = runTest {
        flags.editor.value = false
        val viewModel = viewModel()
        val effects = effectsOf(viewModel)
        viewModel.onLessonClick("jump")
        assertEquals(listOf<LessonsEffect>(LessonsEffect.ComingSoon), effects)
        assertNull(viewModel.opening.value)
        assertEquals(emptyList<String>(), opener.calls)

        flags.editor.value = true
        opener.openFor = { LessonOpenResult.Failed("pack NETWORK") }
        viewModel.onLessonClick("jump")
        assertEquals(listOf("jump"), opener.calls)

        flags.editor.value = false
        viewModel.onOpenRetry()
        assertEquals(listOf("jump"), opener.calls)
        assertEquals(2, effects.size)
        assertNull("the dialog leaves, so the message shows", viewModel.opening.value)
    }
}
