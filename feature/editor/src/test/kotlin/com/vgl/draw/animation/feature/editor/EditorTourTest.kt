package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.ProjectKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The tour of the drawing screen in [EditorViewModel] (plan T-038, section 4; spec editor, KB-17). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorTourTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository().apply { tourSeen = false }
    private val logger = RecordingAppLogger()

    private fun newState() = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))

    private fun TestScope.newViewModel(
        savedState: SavedStateHandle = newState(),
        effects: MutableList<EditorEffect> = mutableListOf(),
    ): EditorViewModel {
        val viewModel = EditorViewModel(
            savedState,
            repository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            logger,
            FakeSoundSource(),
            FakeVoiceRecorder(),
            FakeSoundPlayer(),
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel
    }

    private fun EditorViewModel.ready() = uiState.value as EditorUiState.Ready

    @Test
    fun firstOpen_nineSteps_thenClosed_neverAgain() = runTest {
        val viewModel = newViewModel()
        val seen = mutableListOf<TourStep?>()
        repeat(9) {
            seen += viewModel.ready().tour
            assertEquals("not kept before the end", 0, repository.tourMarks)
            viewModel.onTourNext()
        }
        assertEquals(TourStep.entries.toList(), seen)
        assertNull(viewModel.ready().tour)
        assertEquals(1, repository.tourMarks)
        assertNull("another opening", newViewModel().ready().tour)
    }

    @Test
    fun skip_atAnyStep_closesAtOnce_neverAgain() = runTest {
        TourStep.entries.forEach { step ->
            repository.tourSeen = false
            val viewModel = newViewModel()
            repeat(step.ordinal) { viewModel.onTourNext() }
            assertEquals(step, viewModel.ready().tour)
            viewModel.onTourSkip()
            assertNull("at $step", viewModel.ready().tour)
            assertNull("another opening, after $step", newViewModel().ready().tour)
        }
    }

    @Test
    fun seen_orLesson_noTour() = runTest {
        // Control: the same repository shows it for a regular project.
        assertEquals(TourStep.DRAW, newViewModel().ready().tour)
        repository.project = sampleProject(kind = ProjectKind.Lesson("lesson-1", step = 1))
        assertNull("a lesson", newViewModel().ready().tour)
        repository.project = sampleProject()
        repository.tourSeen = true
        assertNull("seen", newViewModel().ready().tour)
    }

    @Test
    fun replay_closesMenu_fromStepOne_noMessage() = runTest {
        repository.tourSeen = true
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        viewModel.onSheetOpen(EditorSheet.MORE)
        viewModel.onReplayTour()
        assertNull(viewModel.ready().sheet)
        assertEquals(TourStep.DRAW, viewModel.ready().tour)
        viewModel.onTourNext()
        viewModel.onTourSkip()
        viewModel.onReplayTour()
        assertEquals("from step 1 again", TourStep.DRAW, viewModel.ready().tour)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun replay_whileFramesSelected_endsTheSelection() = runTest {
        repository.tourSeen = true
        val viewModel = newViewModel()
        viewModel.onFrameLongPress(1)
        assertNotNull("control", viewModel.ready().frameSelection)
        viewModel.onReplayTour()
        assertNull(viewModel.ready().frameSelection)
        assertEquals(TourStep.DRAW, viewModel.ready().tour)
    }

    @Test
    fun appStopped_comesBackAtItsStep_notAfterTheEnd() = runTest {
        val saved = newState()
        val viewModel = newViewModel(saved)
        viewModel.onTourNext()
        viewModel.onTourNext()
        assertEquals(TourStep.LAYERS, newViewModel(saved).ready().tour)
        viewModel.onTourSkip()
        assertNull(newViewModel(saved).ready().tour)
    }

    /** "Skip tour", then the screen is left at once: the mark still reaches the device. */
    @Test
    fun screenLeftWhileMarking_stillMarked() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.tourMarkGate = gate
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { newViewModel() } }
        val viewModel = ViewModelProvider.create(store, factory)[EditorViewModel::class]
        viewModel.onTourSkip()
        store.clear()
        assertEquals("control: not written yet", 0, repository.tourMarks)
        gate.complete(Unit)
        runCurrent()
        assertEquals(1, repository.tourMarks)
    }

    @Test
    fun appStopped_noSheetComesBackUnderTheTour() = runTest {
        val sheet = "sheet" to EditorSheet.BRUSH.name
        val id = "projectId" to SAMPLE_PROJECT_ID.value
        repository.tourSeen = true
        assertEquals("control", EditorSheet.BRUSH, newViewModel(SavedStateHandle(mapOf(id, sheet))).ready().sheet)
        val restored = newViewModel(SavedStateHandle(mapOf(id, sheet, "tour" to TourStep.PLAY.name))).ready()
        assertEquals(TourStep.PLAY, restored.tour)
        assertNull(restored.sheet)
    }

    /** The mark could not be written: this opening does not show the tour again, the next one does. */
    @Test
    fun markFails_closedForThisOpening_kindLogged() = runTest {
        repository.tourMarkFails = true
        val saved = newState()
        val viewModel = newViewModel(saved)
        viewModel.onTourSkip()
        assertNull(viewModel.ready().tour)
        viewModel.open()
        assertNull("\"Try again\" of this opening", viewModel.ready().tour)
        assertNull("the app stopped by the system", newViewModel(saved).ready().tour)
        val lines = logger.entries.map { it.message }
        assertTrue("$lines", "Tour: not saved: IOException" in lines)
        assertTrue("$lines", lines.none { "cannot write" in it })
        assertEquals("the next opening", TourStep.DRAW, newViewModel().ready().tour)
    }
}
