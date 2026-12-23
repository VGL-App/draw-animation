package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The hold of frames in [EditorViewModel] (plan T-031, section 4; spec editor, KB-9, KB-11): [sampleProject] with 6
 * frames; the project opens on frame 1 (index 0). Frames 2 to 4 (indexes 1 to 3) are selected with a long press and
 * a drag, as on the timeline of T-030, and the "Hold frame" sheet is opened.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorHoldTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository(sampleProject(frameCount = 6))
    private val logger = RecordingAppLogger()
    private var savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))

    private fun TestScope.newViewModel(): EditorViewModel {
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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect {} }
        return viewModel
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun EditorViewModel.holds(): List<Int> = ready().project.frames.map { it.hold }

    private fun TestScope.selectTwoToFour(viewModel: EditorViewModel) {
        viewModel.onFrameLongPress(1)
        viewModel.onFrameRangeSelect(1, 3)
        viewModel.onSheetOpen(EditorSheet.HOLD)
        runCurrent()
    }

    private fun line() = Stroke(
        brush,
        listOf(StrokePoint(100f, 100f, 1f), StrokePoint(200f, 200f, 1f), StrokePoint(300f, 300f, 1f)),
    )

    @Test
    fun holdSheet_opensOnlyWithSelection() = runTest {
        val viewModel = newViewModel()
        viewModel.onSheetOpen(EditorSheet.HOLD)
        assertNull(viewModel.ready().sheet)

        // Control: with frames selected it opens.
        selectTwoToFour(viewModel)
        assertEquals(EditorSheet.HOLD, viewModel.ready().sheet)
    }

    @Test
    fun holdChange_setsHoldOfSelected_oneStep_closesSheetAndSelection() = runTest {
        val viewModel = newViewModel()
        selectTwoToFour(viewModel)
        assertFalse(viewModel.ready().canUndo)
        val ids = viewModel.ready().project.frames.map { it.id }

        viewModel.onHoldChange(3)
        runCurrent()

        assertEquals(listOf(1, 3, 3, 3, 1, 1), viewModel.holds())
        assertEquals(ids, viewModel.ready().project.frames.map { it.id })
        assertTrue(viewModel.ready().canUndo)
        assertEquals(0, viewModel.ready().frameIndex)
        // As every change of frames (plan T-030): the selection ends, and its sheet with it.
        assertNull(viewModel.ready().frameSelection)
        assertNull(viewModel.ready().sheet)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertTrue(logger.entries.any { it.message == "Frames: hold=3 count=3" })
    }

    /**
     * A hold chosen while "Duplicate frames" of the same selection still reads its cells (stack trial of T-030 and
     * T-031): the hold waits, then is set on the frames selected when it was chosen, as "Delete frames" of T-030; the
     * copies, made before it, keep the hold they had. Two steps.
     */
    @Test
    fun duplicateThenHold_queued_holdsFramesSelectedWhenChosen() = runTest {
        repository.holdReadCells()
        val viewModel = newViewModel()
        viewModel.onFrameLongPress(1)
        viewModel.onFrameRangeSelect(1, 3)
        viewModel.onFramesDuplicate()
        viewModel.onSheetOpen(EditorSheet.HOLD)
        runCurrent()

        viewModel.onHoldChange(3)
        runCurrent()
        assertEquals("nothing yet", listOf(1, 1, 1, 1, 1, 1), viewModel.holds())
        repository.releaseReadCells()
        runCurrent()

        assertEquals(listOf(1, 3, 3, 3, 1, 1, 1, 1, 1), viewModel.holds())
        viewModel.onUndoClick()
        assertEquals("the undo takes back the hold, not the copies", List(9) { 1 }, viewModel.holds())
    }

    @Test
    fun sameHold_noStep_noWrite() = runTest {
        val viewModel = newViewModel()
        selectTwoToFour(viewModel)

        viewModel.onHoldChange(1)
        runCurrent()

        assertEquals(listOf(1, 1, 1, 1, 1, 1), viewModel.holds())
        assertFalse(viewModel.ready().canUndo)
        advanceTimeBy(25_001)
        assertTrue(repository.savedFrames.isEmpty())
    }

    @Test
    fun noSelection_ignored() = runTest {
        val viewModel = newViewModel()
        viewModel.onHoldChange(2)
        runCurrent()
        assertEquals(listOf(1, 1, 1, 1, 1, 1), viewModel.holds())
        assertFalse(viewModel.ready().canUndo)
    }

    @Test
    fun outOfRange_coerced() = runTest {
        val viewModel = newViewModel()
        selectTwoToFour(viewModel)
        viewModel.onHoldChange(9)
        runCurrent()
        assertEquals(listOf(1, 4, 4, 4, 1, 1), viewModel.holds())
    }

    @Test
    fun undoHold_restores_redoSetsAgain() = runTest {
        val viewModel = newViewModel()
        selectTwoToFour(viewModel)
        viewModel.onHoldChange(3)
        runCurrent()

        viewModel.onUndoClick()
        runCurrent()
        assertEquals(listOf(1, 1, 1, 1, 1, 1), viewModel.holds())
        assertEquals(0, viewModel.ready().frameIndex)
        assertFalse(viewModel.ready().canUndo)

        viewModel.onRedoClick()
        runCurrent()
        assertEquals(listOf(1, 3, 3, 3, 1, 1), viewModel.holds())
        assertEquals(0, viewModel.ready().frameIndex)
    }

    @Test
    fun holdChange_savedByNextRound() = runTest {
        val viewModel = newViewModel()
        selectTwoToFour(viewModel)
        viewModel.onHoldChange(2)
        runCurrent()

        advanceTimeBy(25_001)
        assertEquals(1, repository.savedFrames.size)
        assertEquals(listOf(1, 2, 2, 2, 1, 1), repository.savedFrames.single().map { it.hold })
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)

        // Control: a stroke since, but no new hold: the next round does not write the frames again.
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        assertEquals(1, repository.savedFrames.size)
    }

    @Test
    fun selectionClosed_closesHoldSheet() = runTest {
        val viewModel = newViewModel()
        selectTwoToFour(viewModel)
        assertEquals(EditorSheet.HOLD, viewModel.ready().sheet)

        viewModel.onFrameSelectionClose()
        runCurrent()
        assertNull(viewModel.ready().frameSelection)
        assertNull(viewModel.ready().sheet)

        // The same after "Delete frames", which ends the selection too.
        selectTwoToFour(viewModel)
        viewModel.onFramesDelete()
        runCurrent()
        assertNull(viewModel.ready().frameSelection)
        assertNull(viewModel.ready().sheet)

        // Control: another sheet stays when the selection closes.
        viewModel.onFrameLongPress(0)
        viewModel.onSheetOpen(EditorSheet.ONION)
        viewModel.onFrameSelectionClose()
        runCurrent()
        assertEquals(EditorSheet.ONION, viewModel.ready().sheet)
    }

    @Test
    fun recreated_holdSheetNotRestored() = runTest {
        savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value, "sheet" to "HOLD"))
        assertNull(newViewModel().ready().sheet)

        // Control: another sheet comes back.
        savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value, "sheet" to "ONION"))
        assertEquals(EditorSheet.ONION, newViewModel().ready().sheet)
    }
}
