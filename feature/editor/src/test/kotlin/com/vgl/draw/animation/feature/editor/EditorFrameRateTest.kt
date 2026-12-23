package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The frame rate of [EditorViewModel] (plan T-031, section 4; spec editor, KB-9): [sampleProject], 48 frames at
 * 12 fps; the project opens on frame 1 (index 0).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorFrameRateTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val logger = RecordingAppLogger()
    private val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))

    private fun TestScope.newViewModel(): Pair<EditorViewModel, List<EditorEffect>> {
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
        val effects = mutableListOf<EditorEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun line() = Stroke(
        brush,
        listOf(StrokePoint(100f, 100f, 1f), StrokePoint(200f, 200f, 1f), StrokePoint(300f, 300f, 1f)),
    )

    @Test
    fun change_changesProjectAtOnce_notAStep() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onSheetOpen(EditorSheet.FRAME_RATE)

        viewModel.onFrameRateChange(FrameRate.FPS_24)

        assertEquals(FrameRate.FPS_24, viewModel.ready().project.frameRate)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        // A setting of the project, as the onion skin: no step to undo, the sheet stays open.
        assertFalse(viewModel.ready().canUndo)
        assertEquals(EditorSheet.FRAME_RATE, viewModel.ready().sheet)
        assertTrue(logger.entries.any { it.message == "FrameRate: fps=24" })
    }

    @Test
    fun sameRate_changesNothing() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameRateChange(FrameRate.FPS_12)

        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        advanceTimeBy(25_001)
        assertTrue(repository.frameRateSaves.isEmpty())
        assertFalse(logger.entries.any { it.message.startsWith("FrameRate:") })
    }

    @Test
    fun change_writtenByNextRound_once() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameRateChange(FrameRate.FPS_8)

        advanceTimeBy(25_001)
        assertEquals(listOf(FrameRate.FPS_8), repository.frameRateSaves)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        // The cells and the layers are not written for it.
        assertTrue(repository.saves.isEmpty())
        assertTrue(repository.savedLayers.isEmpty())

        // Control: a stroke since, but no new rate: the next round does not write the rate again.
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        assertEquals(1, repository.frameRateSaves.size)
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun change_saveFails_retriedAndReported() = runTest {
        repository.saveFrameRateOutcome = SaveOutcome.FAILED
        try {
            val (viewModel, effects) = newViewModel()
            viewModel.onFrameRateChange(FrameRate.FPS_30)
            advanceTimeBy(25_001)

            assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
            assertEquals(listOf(EditorEffect.SaveFailed(SaveOutcome.FAILED, leaving = false)), effects)
            assertTrue(logger.entries.any { it.message == "Save: FRAME_RATE_FAILED trigger=TIMER" })

            repository.saveFrameRateOutcome = SaveOutcome.SAVED
            advanceTimeBy(25_001)
            assertEquals(listOf(FrameRate.FPS_30, FrameRate.FPS_30), repository.frameRateSaves)
            assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        } finally {
            // Left FAILED, the timer would try again for ever.
            repository.saveFrameRateOutcome = SaveOutcome.SAVED
        }
    }

    @Test
    fun change_thenBack_writtenBeforeLeaving() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onFrameRateChange(FrameRate.FPS_15)

        viewModel.onBackClick()

        assertEquals(listOf(FrameRate.FPS_15), repository.frameRateSaves)
        assertTrue(effects.contains(EditorEffect.Leave))
    }

    @Test
    fun change_saveGone_backLeaves() = runTest {
        repository.saveFrameRateOutcome = SaveOutcome.GONE
        val (viewModel, effects) = newViewModel()
        viewModel.onFrameRateChange(FrameRate.FPS_6)

        viewModel.onBackClick()

        assertEquals(EditorEffect.SaveFailed(SaveOutcome.GONE, leaving = true), effects.first())
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
    }

    @Test
    fun recreatedViewModel_readsSavedRate() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameRateChange(FrameRate.FPS_24)
        advanceTimeBy(25_001)

        val (again, _) = newViewModel()
        assertEquals(FrameRate.FPS_24, again.ready().project.frameRate)
    }
}
