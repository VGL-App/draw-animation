package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Undo and redo of [EditorViewModel] over a repository in memory (plan T-021, section 4; spec editor, KB-11). The
 * canvas is 1080 x 1920 and the project has one layer; "frame 1" is index 0. NATIVE graphics: strokes are drawn into
 * real bitmaps, and the patches of the steps are real PNG.
 *
 * The first stroke on an empty cell keeps no pixels (its patch is "empty"), so only the strokes after it are packed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorUndoTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))
    private val ink = brush.argb

    private fun TestScope.newViewModel(): Pair<EditorViewModel, List<EditorEffect>> {
        val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val viewModel =
            EditorViewModel(
                savedState,
                repository,
                flags,
                analytics,
                logger,
                FakeSoundSource(),
                FakeVoiceRecorder(),
                FakeSoundPlayer(),
            )
        val effects = mutableListOf<EditorEffect>()
        // The state is shared while collected (WhileSubscribed), as the screen does.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** Stroke A of the tests: from (100, 100) to (300, 300) through (200, 200). */
    private fun line() = Stroke(brush, listOf(point(100f, 100f), point(200f, 200f), point(300f, 300f)))

    /** From x = 100 to x = 900 at height [y]. */
    private fun horizontal(y: Float) = Stroke(brush, listOf(point(100f, y), point(900f, y)))

    /** The pixel of the one cell of frame [frameIndex]; transparent while the cell has no image. */
    private fun pixel(x: Int, y: Int, frameIndex: Int = 0): Int =
        repository.contentOf(frameIndex).layers.single().bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    private fun assertInk(message: String, x: Int, y: Int, frameIndex: Int = 0) {
        assertEquals("$message at ($x, $y)", Integer.toHexString(ink), Integer.toHexString(pixel(x, y, frameIndex)))
    }

    private fun assertClear(message: String, x: Int, y: Int, frameIndex: Int = 0) {
        assertEquals("$message at ($x, $y)", "0", Integer.toHexString(pixel(x, y, frameIndex)))
    }

    /** The log lines of undo and redo, in order. */
    private fun historyLogs(): List<Pair<LogLevel, String>> =
        logger.entries.filter { it.message.startsWith("Undo") || it.message.startsWith("Redo") }
            .map { it.level to it.message }

    @Test
    fun stroke_enablesUndo() = runTest {
        val (viewModel, _) = newViewModel()
        assertFalse(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)

        viewModel.onStroke(sampleFrameId(1), line())
        assertTrue(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
    }

    @Test
    fun undo_removesStroke_enablesRedo() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        assertInk("the stroke", 200, 200)

        viewModel.onUndoClick()
        assertClear("after undo", 200, 200)
        assertEquals(2, viewModel.ready().revision)
        assertFalse(viewModel.ready().canUndo)
        assertTrue(viewModel.ready().canRedo)
        // For developers only, with nothing of what was drawn.
        assertEquals(listOf(LogLevel.DEBUG to "Undo: stroke"), historyLogs())
    }

    @Test
    fun redo_bringsStrokeBack() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onUndoClick()
        assertClear("after undo", 200, 200)

        viewModel.onRedoClick()
        assertInk("after redo", 200, 200)
        assertTrue(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
        assertEquals(LogLevel.DEBUG to "Redo: stroke", historyLogs().lastOrNull())
        assertEquals("Redo: stroke", logger.entries.last().message)
    }

    @Test
    fun strokeAfterUndo_dropsRedo() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onUndoClick()
        // Control: stroke A can be redone.
        assertTrue(viewModel.ready().canRedo)

        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        assertFalse(viewModel.ready().canRedo)

        val revision = viewModel.ready().revision
        viewModel.onRedoClick()
        assertEquals(revision, viewModel.ready().revision)
        assertClear("stroke A stays undone", 200, 200)
    }

    @Test
    fun fiftyStrokes_allUndone() = runTest {
        val (viewModel, _) = newViewModel()
        repeat(50) { viewModel.onStroke(sampleFrameId(1), horizontal(100f + 20f * it)) }
        assertEquals(50, viewModel.ready().revision)
        assertInk("the first stroke", 500, 100)
        assertInk("the last stroke", 500, 1080)

        repeat(50) { viewModel.onUndoClick() }
        // Back to the cell as read: no image at all (plan T-061; before, an empty image).
        assertNull(repository.contentOf(0).layers.single().bitmap)
        assertFalse(viewModel.ready().canUndo)
        assertTrue(viewModel.ready().canRedo)
    }

    @Test
    fun fiftyOneStrokes_oldestStays() = runTest {
        val (viewModel, _) = newViewModel()
        repeat(51) { viewModel.onStroke(sampleFrameId(1), horizontal(100f + 20f * it)) }

        repeat(50) { viewModel.onUndoClick() }
        assertFalse(viewModel.ready().canUndo)
        // The history keeps 50 steps: the first stroke can no longer be taken back, the second one was.
        assertInk("the first stroke", 500, 100)
        assertClear("the second stroke", 500, 120)
    }

    @Test
    fun nothingToUndo_changesNothing() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onUndoClick()
        viewModel.onRedoClick()
        assertEquals(0, viewModel.ready().revision)
        assertTrue(historyLogs().isEmpty())
        assertEquals(listOf(0), repository.rendered)

        // Control: with a stroke to take back, undo draws again.
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onUndoClick()
        assertEquals(2, viewModel.ready().revision)
    }

    @Test
    fun undo_strokeOfAnotherFrame_opensItAndUndoes() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onFrameClick(4)
        assertEquals(4, viewModel.ready().frameIndex)

        viewModel.onUndoClick()
        assertEquals(0, viewModel.ready().frameIndex)
        assertSame(repository.contentOf(0), viewModel.ready().frame)
        assertClear("after undo", 200, 200)
        assertTrue(viewModel.ready().canRedo)

        viewModel.onFrameClick(4)
        viewModel.onRedoClick()
        assertEquals(0, viewModel.ready().frameIndex)
        assertInk("after redo", 200, 200)
    }

    @Test
    fun undo_frameFails_keepsStep() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onFrameClick(4)
        repository.failFrames = setOf(0)

        viewModel.onUndoClick()
        assertEquals(listOf<EditorEffect>(EditorEffect.FrameFailed), effects)
        assertEquals(0, viewModel.ready().frameIndex)
        assertNull(viewModel.ready().frame)
        assertTrue(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)

        // The frame can be read again: the next undo reads it and takes the stroke back.
        repository.failFrames = emptySet()
        viewModel.onUndoClick()
        assertEquals(listOf(0, 4, 0, 0), repository.rendered)
        assertClear("after the second undo", 200, 200)
        assertTrue(viewModel.ready().canRedo)
    }

    @Test
    fun undo_whileStepFrameIsRead_waitsThenUndoes() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onFrameClick(4)
        repository.hold(0)
        viewModel.onFrameClick(0)

        viewModel.onUndoClick()
        assertInk("while the frame is read", 200, 200)

        repository.release(0)
        // The read already running was waited for: no second one.
        assertEquals(listOf(0, 4, 0), repository.rendered)
        assertClear("after the read", 200, 200)
        assertTrue(viewModel.ready().canRedo)
    }

    @Test
    fun undo_whileFramePacking_waitsThenUndoes() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        repository.holdPack()
        viewModel.onFrameClick(4)

        viewModel.onUndoClick()
        assertEquals(0, viewModel.ready().frameIndex)
        assertNull(viewModel.ready().frame)
        assertInk("while the frame is packed", 200, 200)

        repository.releasePack()
        assertSame(repository.contentOf(0), viewModel.ready().frame)
        assertEquals(setOf(sampleLayerId(1)), repository.editedGiven[0]?.keys)
        assertClear("after the packing", 200, 200)
    }

    @Test
    fun undo_otherFramePickedMeanwhile_keepsStep() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onFrameClick(4)
        repository.hold(0)

        viewModel.onUndoClick()
        viewModel.onFrameClick(7)
        repository.release(0)

        assertEquals(7, viewModel.ready().frameIndex)
        assertSame(repository.contentOf(7), viewModel.ready().frame)
        assertTrue(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
        assertInk("the stroke of the frame left", 200, 200)
    }

    @Test
    fun undo_otherFramePickedWhileUnpacking_keepsStep() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        // The second stroke is packed: undoing it has to unpack.
        assertEquals(1, repository.patchPacks)
        repository.holdPatch()

        viewModel.onUndoClick()
        assertEquals(1, repository.patchUnpacks)
        viewModel.onFrameClick(4)
        repository.releasePatch()

        assertEquals(4, viewModel.ready().frameIndex)
        assertInk("the stroke of the frame left", 300, 600)
        assertTrue(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
    }

    @Test
    fun undoAgain_unpacksAgain() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))

        viewModel.onUndoClick()
        assertEquals(1, repository.patchUnpacks)
        viewModel.onRedoClick()
        assertInk("after redo", 300, 600)

        // The step undone was packed again: its pixels do not stay raw in memory, so this undo unpacks once more.
        viewModel.onUndoClick()
        assertEquals(2, repository.patchUnpacks)
        assertClear("the stroke undone again", 300, 600)
        assertInk("stroke A", 200, 200)
    }

    @Test
    fun undoGivenUpWhileUnpacking_packsAgain() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        repository.holdPatch()
        viewModel.onUndoClick()
        viewModel.onFrameClick(4)
        repository.releasePatch()
        assertEquals(1, repository.patchUnpacks)
        assertTrue(viewModel.ready().canUndo)

        // The undo given up packed its step again: back on the frame, undoing it unpacks once more.
        viewModel.onFrameClick(0)
        viewModel.onUndoClick()
        assertEquals(2, repository.patchUnpacks)
        assertClear("the stroke undone", 300, 600)
        assertInk("stroke A", 200, 200)
    }

    @Test
    fun undoTwiceQuickly_inOrder() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        // Only the second stroke: the patch of the first one is an empty cell, with nothing to pack.
        assertEquals(1, repository.patchPacks)
        val both = checkNotNull(repository.contentOf(0).layers.single().bitmap).copy(Bitmap.Config.ARGB_8888, false)
        repository.holdPatch()

        viewModel.onUndoClick()
        viewModel.onUndoClick()
        repository.releasePatch()

        // Back to the cell as read: no image at all (plan T-061; before, an empty image).
        assertNull(repository.contentOf(0).layers.single().bitmap)
        assertFalse(viewModel.ready().canUndo)

        viewModel.onRedoClick()
        viewModel.onRedoClick()
        assertTrue(both.sameAs(repository.contentOf(0).layers.single().bitmap))
    }

    @Test
    fun strokeWhileUndoRuns_committedAfter() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        repository.holdPatch()

        viewModel.onUndoClick()
        // A vertical stroke through the horizontal one, done while the undo still unpacks.
        viewModel.onStroke(sampleFrameId(1), Stroke(brush, listOf(point(500f, 400f), point(500f, 800f))))
        repository.releasePatch()

        assertClear("the stroke undone", 300, 600)
        assertInk("the new stroke", 500, 500)
        // Where both crossed: the patch of the undo did not go over the new stroke.
        assertInk("the new stroke over the undone one", 500, 600)
        assertFalse(viewModel.ready().canRedo)

        // The history holds stroke A and the new one.
        viewModel.onUndoClick()
        viewModel.onUndoClick()
        assertFalse(viewModel.ready().canUndo)
    }

    @Test
    fun strokeWhileUndoOpensOtherFrame_dropped() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onFrameClick(4)
        repository.hold(0)

        viewModel.onUndoClick()
        // The finger was still down on frame 5 when undo left it.
        viewModel.onStroke(sampleFrameId(5), line())
        repository.release(0)

        assertEquals(0, viewModel.ready().frameIndex)
        assertNull(repository.contentOf(4).layers.single().bitmap)
        assertFalse(viewModel.ready().canUndo)
        assertTrue(viewModel.ready().canRedo)
    }

    @Test
    fun undoBeforePacked_usesRawPatch() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        repository.holdPatch()
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))

        viewModel.onUndoClick()
        assertEquals(0, repository.patchUnpacks)
        assertClear("the stroke undone", 300, 600)
        assertInk("stroke A", 200, 200)

        repository.releasePatch()
        assertClear("after the packing", 300, 600)

        viewModel.onRedoClick()
        assertInk("after redo", 300, 600)
    }

    @Test
    fun unreadablePatch_dropsStep() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        repository.patchesUnreadable = true
        val revision = viewModel.ready().revision

        viewModel.onUndoClick()
        assertInk("the stroke that cannot be undone", 300, 600)
        assertEquals(revision, viewModel.ready().revision)
        assertEquals(listOf(LogLevel.WARN to "Undo: stroke dropped"), historyLogs())
        assertTrue(viewModel.ready().canUndo)

        // The step is gone from the history: the next undo takes stroke A back.
        viewModel.onUndoClick()
        assertClear("stroke A", 200, 200)
        assertTrue(viewModel.ready().canRedo)
    }

    @Test
    fun openAgain_clearsHistory() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        // Control: there is something to undo.
        assertTrue(viewModel.ready().canUndo)
        repository.holdPatch()

        viewModel.onUndoClick()
        viewModel.open()
        repository.releasePatch()

        assertFalse(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
        assertInk("the stroke of the undo that waited", 300, 600)

        val revision = viewModel.ready().revision
        viewModel.onUndoClick()
        assertEquals(revision, viewModel.ready().revision)
        assertInk("after an undo with nothing to undo", 300, 600)
        assertInk("stroke A", 200, 200)
    }

    @Test
    fun openAgain_twoUndosWaiting_noneApplied() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        viewModel.onStroke(sampleFrameId(1), horizontal(800f))
        // Control: there is something to undo.
        assertTrue(viewModel.ready().canUndo)
        repository.holdPatch()

        // The second undo waits for the first one, which unpacks.
        viewModel.onUndoClick()
        viewModel.onUndoClick()
        viewModel.open()
        repository.releasePatch()

        assertInk("the third stroke", 300, 800)
        assertInk("the second stroke", 300, 600)
        assertFalse(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
    }

    @Test
    fun undo_afterSave_marksUnsavedAndSavesAgain() = runTest {
        val (viewModel, _) = newViewModel()
        val cell = repository.contentOf(0).layers.single()
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        assertFalse(cell.edited)

        viewModel.onUndoClick()
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertTrue(cell.edited)

        advanceTimeBy(25_001)
        assertEquals(2, repository.saves.size)
        assertNotNull(repository.saves[1][sampleFrameId(1)]?.get(sampleLayerId(1)))
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun strokeThenUndo_oneSaveAfter25Seconds() = runTest {
        val (viewModel, _) = newViewModel()
        // Two strokes: undoing the second leaves the first, so the cell still has to be written (plan T-061).
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        advanceTimeBy(10_000)
        viewModel.onUndoClick()
        assertClear("after undo", 500, 600)
        assertInk("the first stroke", 200, 200)
        assertTrue(repository.saves.isEmpty())

        // 25 seconds after the stroke, not after the undo.
        advanceTimeBy(15_001)
        assertEquals(1, repository.saves.size)
        assertNotNull(repository.saves.single()[sampleFrameId(1)]?.get(sampleLayerId(1)))

        advanceTimeBy(60_000)
        assertEquals(1, repository.saves.size)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun undoFirstStroke_cellWithoutFile_nothingWritten() = runTest {
        val (viewModel, _) = newViewModel()
        val cell = repository.contentOf(0).layers.single()
        viewModel.onStroke(sampleFrameId(1), line())
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)

        // The cell had no file and nothing of it was taken for saving: it is back to no image at all.
        viewModel.onUndoClick()
        assertNull(cell.bitmap)
        assertFalse(cell.edited)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        assertTrue(viewModel.ready().canRedo)

        advanceTimeBy(25_001)
        viewModel.onBackground()
        assertTrue(repository.calls.isEmpty())

        // Control: redo draws the stroke again, and it is written.
        viewModel.onRedoClick()
        assertInk("after redo", 200, 200)
        viewModel.onBackground()
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun undoFirstStroke_afterFrameLeft_writesClearedCell() = runTest {
        val (viewModel, _) = newViewModel()
        val cell = repository.contentOf(0).layers.single()
        viewModel.onStroke(sampleFrameId(1), line())
        // Leaving the frame packs the stroke; the PNG waits in memory to be written.
        viewModel.onFrameClick(4)
        viewModel.onFrameClick(0)
        val packed = repository.editedGiven[0]?.get(sampleLayerId(1))
        assertNotNull(packed)

        // That PNG holds the stroke: undo has to write over it, so the cleared cell is kept and written.
        viewModel.onUndoClick()
        assertClear("after undo", 200, 200)
        assertNotNull(cell.bitmap)
        assertTrue(cell.edited)
        viewModel.onBackground()
        val written = repository.saves.single()[sampleFrameId(1)]?.get(sampleLayerId(1))
        assertNotNull(written)
        assertTrue("the cleared cell, not the PNG with the stroke", written !== packed)
    }

    @Test
    fun strokeWithoutMemoryForUndo_drawnNotUndoable() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        assertTrue(viewModel.ready().canUndo)

        // No memory to keep the pixels under the stroke: it is drawn all the same, and the app goes on.
        repository.areaCopyFails = true
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        assertInk("the stroke", 500, 600)
        assertEquals(2, viewModel.ready().revision)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        // Nothing before it can be undone either: its pixels would come back over the new stroke.
        assertFalse(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
        assertEquals(
            listOf("Undo: history cleared (no memory)"),
            logger.entries.filter { it.level == LogLevel.WARN }.map { it.message },
        )

        viewModel.onUndoClick()
        assertInk("the first stroke stays", 200, 200)
        assertInk("the stroke stays", 500, 600)
        assertTrue(effects.isEmpty())

        // The stroke is saved as any other.
        viewModel.onBackground()
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun patchPackFails_stepStillUndone() = runTest {
        val (viewModel, _) = newViewModel()
        repository.patchPackFails = true
        viewModel.onStroke(sampleFrameId(1), line())
        // The patch of the second stroke holds pixels; packing them fails, and the raw pixels stay.
        viewModel.onStroke(sampleFrameId(1), horizontal(600f))
        assertEquals(1, repository.patchPacks)
        assertEquals(
            listOf("Undo: patch not packed"),
            logger.entries.filter { it.level == LogLevel.WARN }.map { it.message },
        )

        viewModel.onUndoClick()
        assertClear("after undo", 500, 600)
        assertInk("the first stroke", 200, 200)
        assertEquals(0, repository.patchUnpacks)
    }
}
