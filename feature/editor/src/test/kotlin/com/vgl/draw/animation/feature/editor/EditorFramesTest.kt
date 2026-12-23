package com.vgl.draw.animation.feature.editor

import android.graphics.Color
import android.graphics.PointF
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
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
import kotlinx.coroutines.test.runCurrent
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
 * Frames added, duplicated, copied, pasted and deleted by [EditorViewModel] (plan T-030, section 4; spec editor, KB-9,
 * KB-11). Frame `fN` is [sampleFrameId] N, index N - 1; the cells on the "disk" are bytes naming their frame and
 * layer. A round of the autosave is [round]. NATIVE graphics: strokes go into real bitmaps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorFramesTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository(sampleProject(frameCount = 3, onionEnabled = false))
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))

    private fun f(n: Int): FrameId = sampleFrameId(n)

    private fun l(n: Int): LayerId = sampleLayerId(n)

    /** A project of [frames] frames and [layers] layers, every cell on the disk as `disk-f<frame>-l<layer>`. */
    private fun useProject(frames: Int, layers: Int = 1, onion: OnionSkinSettings? = null): Project {
        val base = sampleProject(frameCount = frames, layerCount = layers, onionEnabled = false)
        val project = if (onion == null) base else base.copy(onionSkin = onion)
        repository.project = project
        for (frame in 1..frames) {
            repository.diskCells[f(frame)] = (1..layers).associate { l(it) to disk(frame, it) }
        }
        return project
    }

    private fun disk(frame: Int, layer: Int): ByteArray = "disk-f$frame-l$layer".toByteArray()

    private fun TestScope.newViewModel(): Pair<EditorViewModel, List<EditorEffect>> {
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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun EditorViewModel.ids(): List<FrameId> = ready().project.frames.map { it.id }

    /** One round of the autosave, from its timer. */
    private fun TestScope.round() {
        advanceTimeBy(EditorViewModel.AUTOSAVE_DELAY_MILLIS + 1)
        runCurrent()
    }

    /** The bytes the latest writes gave to [frame], by layer, comparable by value. */
    private fun written(frame: FrameId): Map<LayerId, List<Byte>> =
        repository.saves.mapNotNull { it[frame] }.fold(emptyMap<LayerId, ByteArray>()) { all, cells -> all + cells }
            .mapValues { it.value.toList() }

    private fun line() = Stroke(
        brush,
        listOf(StrokePoint(100f, 100f, 1f), StrokePoint(200f, 200f, 1f), StrokePoint(300f, 300f, 1f)),
    )

    private fun EditorViewModel.drawOnOpenFrame() {
        val frame = checkNotNull(ready().frame) { "the open frame is read" }
        onStroke(frame.frameId, line())
    }

    private fun EditorViewModel.inked(): Boolean {
        val cell = checkNotNull(ready().frame).layers.last()
        return Color.alpha(cell.bitmap?.getPixel(200, 200) ?: Color.TRANSPARENT) > 0
    }

    private fun EditorViewModel.select(from: Int, to: Int) {
        onFrameLongPress(from)
        onFrameRangeSelect(from, to)
    }

    @Test
    fun addFrame_insertsAfterCurrent_andOpensIt() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)

        viewModel.onAddFrame()

        val ids = viewModel.ids()
        assertEquals(4, ids.size)
        assertEquals(listOf(f(1), f(2)), ids.take(2))
        assertEquals(f(3), ids[3])
        val added = ids[2]
        assertFalse("a new id", added in listOf(f(1), f(2), f(3)))
        assertEquals(2, viewModel.ready().frameIndex)
        assertEquals(2, repository.rendered.last())
        assertEquals(added.value, savedState.get<String>(EditorViewModel.KEY_FRAME))
        assertNotNull("the new frame is open", viewModel.ready().frame)
        assertEquals(added, viewModel.ready().frame?.frameId)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertTrue(viewModel.ready().canUndo)
    }

    @Test
    fun addFrame_300Times_hasNoLimit() = runTest {
        useProject(frames = 1)
        val (viewModel, _) = newViewModel()
        repeat(300) { viewModel.onAddFrame() }
        assertEquals(301, viewModel.ids().size)
        assertEquals(300, viewModel.ready().frameIndex)
    }

    @Test
    fun longPress_entersSelection_withThatFrame() = runTest {
        useProject(frames = 6)
        val (viewModel, _) = newViewModel()

        viewModel.onFrameLongPress(2)

        assertEquals(FrameSelection(setOf(f(3)), anchor = f(3)), viewModel.ready().frameSelection)
        assertEquals("the open frame stays", 0, viewModel.ready().frameIndex)
        assertTrue(logger.entries.any { it.message == "Frames: select on" })
        viewModel.onFrameRangeSelect(2, 4)
        assertEquals(setOf(f(3), f(4), f(5)), viewModel.ready().frameSelection?.ids)
        viewModel.onFrameRangeSelect(2, 1)
        assertEquals("the range follows the finger back", setOf(f(2), f(3)), viewModel.ready().frameSelection?.ids)
        viewModel.onFrameSelectionClose()
        assertNull(viewModel.ready().frameSelection)
        assertTrue(logger.entries.any { it.message == "Frames: select off" })
    }

    @Test
    fun toggle_addsAndRemoves_lastOffClosesSelection() = runTest {
        useProject(frames = 6)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameLongPress(1)
        viewModel.onFrameToggle(4)
        assertEquals(setOf(f(2), f(5)), viewModel.ready().frameSelection?.ids)
        assertEquals("a tap does not open the frame", 0, viewModel.ready().frameIndex)
        viewModel.onFrameToggle(1)
        assertEquals(setOf(f(5)), viewModel.ready().frameSelection?.ids)
        viewModel.onFrameToggle(4)
        assertNull("the last check off closes the selection", viewModel.ready().frameSelection)
    }

    @Test
    fun duplicateRange_insertsCopiesAfterRange_inOrder_allLayers() = runTest {
        val project = useProject(frames = 12, layers = 3)
        repository.project = project.copy(
            frames = project.frames.mapIndexed { i, frame -> if (i == 3) frame.copy(hold = 3) else frame },
        )
        val (viewModel, effects) = newViewModel()

        viewModel.select(0, 9)
        viewModel.onFramesDuplicate()

        val ids = viewModel.ids()
        assertEquals(22, ids.size)
        assertEquals((1..10).map { f(it) }, ids.take(10))
        val copies = ids.subList(10, 20)
        assertTrue("new ids", copies.none { it in (1..12).map(::f) })
        assertEquals(listOf(f(11), f(12)), ids.takeLast(2))
        assertEquals("the copy keeps the hold", 3, viewModel.ready().project.frames[13].hold)
        assertEquals("the first copy is open", 10, viewModel.ready().frameIndex)
        assertNull("the selection closed", viewModel.ready().frameSelection)
        assertTrue(effects.isEmpty())

        round()
        copies.forEachIndexed { i, copy ->
            assertEquals(
                "copy of frame ${i + 1}",
                (1..3).associate { l(it) to disk(i + 1, it).toList() },
                written(copy),
            )
        }
        assertEquals("written before project.json gets them", listOf("save", "frames"), repository.calls)
    }

    @Test
    fun duplicate_openFrameWithUnsavedStrokes_copiesThem() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.drawOnOpenFrame()

        viewModel.onDuplicateFrame()

        val copy = viewModel.ids()[1]
        // The first packing is the duplicate's; leaving the frame for the copy packs it once more.
        val packed = repository.packedEdited.first()
        assertEquals(setOf(l(1)), packed.keys)
        round()
        assertEquals("the strokes, not the cell on the disk", packed.mapValues { it.value.toList() }, written(copy))
        assertTrue("the frame drawn on is written too", written(f(1)).containsKey(l(1)))
    }

    @Test
    fun duplicateFrame_insertsCopyAfterCurrent_andOpensIt() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)

        viewModel.onDuplicateFrame()

        val ids = viewModel.ids()
        assertEquals(4, ids.size)
        assertEquals(listOf(f(1), f(2)), ids.take(2))
        assertEquals(f(3), ids[3])
        assertEquals(2, viewModel.ready().frameIndex)
        round()
        assertEquals(mapOf(l(1) to disk(2, 1).toList()), written(ids[2]))
        assertTrue(logger.entries.any { it.message == "Frames: duplicate count=1" })
    }

    @Test
    fun copyThenPaste_insertsRangeAfterCurrent_inOrder_allLayers() = runTest {
        useProject(frames = 6, layers = 2)
        val (viewModel, _) = newViewModel()
        viewModel.select(1, 3)

        viewModel.onFramesCopy()

        assertEquals(3, viewModel.ready().copiedFrames)
        assertNull(viewModel.ready().frameSelection)
        assertEquals("copying changes no frame", (1..6).map(::f), viewModel.ids())
        viewModel.onFrameClick(4)
        viewModel.onFramesPaste()

        val ids = viewModel.ids()
        assertEquals(9, ids.size)
        assertEquals((1..5).map(::f), ids.take(5))
        assertEquals(f(6), ids[8])
        val pasted = ids.subList(5, 8)
        assertTrue(pasted.none { it in (1..6).map(::f) })
        assertEquals("the first frame pasted is open", 5, viewModel.ready().frameIndex)
        round()
        pasted.forEachIndexed { i, id ->
            assertEquals((1..2).associate { l(it) to disk(i + 2, it).toList() }, written(id))
        }
    }

    @Test
    fun paste_afterSourceDeleted_stillPastesCopy() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameLongPress(1)
        viewModel.onFramesCopy()
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDelete()
        assertEquals(listOf(f(1), f(3)), viewModel.ids())
        // The disk changes after copying: what was copied does not.
        repository.diskCells[f(2)] = mapOf(l(1) to "changed".toByteArray())

        viewModel.onFramesPaste()
        val first = viewModel.ids()[1]
        viewModel.onFramesPaste()
        // Pasted after the first paste, which was open.
        val second = viewModel.ids()[2]

        assertEquals(listOf(f(1), first, second, f(3)), viewModel.ids())
        assertTrue("two pastes, two sets of ids", first != second)
        round()
        assertEquals(mapOf(l(1) to disk(2, 1).toList()), written(first))
        assertEquals(mapOf(l(1) to disk(2, 1).toList()), written(second))
    }

    @Test
    fun copy_readFails_changesNothing_andTellsUser() = runTest {
        useProject(frames = 3)
        repository.readCellsFails = true
        val (viewModel, effects) = newViewModel()
        viewModel.onFrameLongPress(1)

        viewModel.onFramesCopy()

        assertEquals(0, viewModel.ready().copiedFrames)
        assertEquals(listOf(EditorEffect.FramesCopyFailed), effects)
        assertTrue(logger.entries.any { it.message == "Frames: COPY_FAILED IOException" })
        assertNotNull("the selection stays, to try again", viewModel.ready().frameSelection)

        viewModel.onFramesDuplicate()
        assertEquals((1..3).map(::f), viewModel.ids())
        assertEquals(listOf(EditorEffect.FramesCopyFailed, EditorEffect.FramesCopyFailed), effects)
        assertFalse("nothing to undo", viewModel.ready().canUndo)
        // Control: once the cells read, the same duplicate works.
        repository.readCellsFails = false
        viewModel.onFramesDuplicate()
        assertEquals(4, viewModel.ids().size)
    }

    @Test
    fun deleteSelected_removesThem_opensFrameBefore() = runTest {
        useProject(frames = 6)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(2)
        viewModel.select(2, 3)

        viewModel.onFramesDelete()

        assertEquals(listOf(f(1), f(2), f(5), f(6)), viewModel.ids())
        assertEquals("the open frame went: the one before it opens", 1, viewModel.ready().frameIndex)
        assertEquals(f(2), viewModel.ready().frame?.frameId)
        assertNull(viewModel.ready().frameSelection)
        assertTrue(logger.entries.any { it.message == "Frames: delete count=2" })
    }

    @Test
    fun deleteOther_keepsOpenFrame() = runTest {
        useProject(frames = 6)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(5)
        val open = viewModel.ready().frame
        val reads = repository.rendered.size
        viewModel.select(2, 3)

        viewModel.onFramesDelete()

        assertEquals(3, viewModel.ready().frameIndex)
        assertSame("the open frame stays in memory, not read again", open, viewModel.ready().frame)
        assertEquals(reads, repository.rendered.size)
        assertEquals(f(6).value, savedState.get<String>(EditorViewModel.KEY_FRAME))
    }

    @Test
    fun undoDelete_restoresFramesInPlace_andRedoRemovesAgain() = runTest {
        useProject(frames = 6)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(2)
        val open = viewModel.ready().frame
        viewModel.select(2, 3)
        viewModel.onFramesDelete()

        viewModel.onUndoClick()

        assertEquals((1..6).map(::f), viewModel.ids())
        assertEquals("the frame open before the delete", 2, viewModel.ready().frameIndex)
        assertSame(open, viewModel.ready().frame)
        assertTrue(viewModel.ready().canRedo)
        viewModel.onRedoClick()
        assertEquals(listOf(f(1), f(2), f(5), f(6)), viewModel.ids())
        assertEquals(1, viewModel.ready().frameIndex)
    }

    @Test
    fun undoAdd_removesFrame_opensPrevious() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)
        viewModel.onAddFrame()
        val added = viewModel.ids()[2]

        viewModel.onUndoClick()

        assertEquals((1..3).map(::f), viewModel.ids())
        assertEquals(1, viewModel.ready().frameIndex)
        assertFalse("one step", viewModel.ready().canUndo)
        viewModel.onRedoClick()
        assertEquals(listOf(f(1), f(2), added, f(3)), viewModel.ids())
        assertEquals(2, viewModel.ready().frameIndex)
    }

    @Test
    fun undoDuplicate_removesCopies() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.select(0, 1)
        viewModel.onFramesDuplicate()
        assertEquals(5, viewModel.ids().size)

        viewModel.onUndoClick()

        assertEquals((1..3).map(::f), viewModel.ids())
        assertEquals(0, viewModel.ready().frameIndex)
        assertFalse(viewModel.ready().canUndo)
    }

    @Test
    fun undoPaste_removesPasted() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameLongPress(2)
        viewModel.onFramesCopy()
        assertFalse("copying is no step", viewModel.ready().canUndo)
        viewModel.onFramesPaste()
        assertEquals(4, viewModel.ids().size)

        viewModel.onUndoClick()

        assertEquals((1..3).map(::f), viewModel.ids())
        assertFalse(viewModel.ready().canUndo)
        assertEquals("still copied", 1, viewModel.ready().copiedFrames)
    }

    @Test
    fun undoStrokeAfterUndoDelete_drawsOnRestoredFrame() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)
        viewModel.drawOnOpenFrame()
        assertTrue(viewModel.inked())
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDelete()
        assertEquals(f(1), viewModel.ready().frame?.frameId)

        viewModel.onUndoClick()
        assertEquals(f(2), viewModel.ready().frame?.frameId)
        assertTrue("the strokes came back with the frame", viewModel.inked())
        viewModel.onUndoClick()
        assertEquals(f(2), viewModel.ready().frame?.frameId)
        assertFalse("the stroke of the frame is undone", viewModel.inked())
        assertFalse(viewModel.ready().canUndo)
    }

    @Test
    fun deleteFrameWithUnsavedStrokes_cellsStillWritten_undoReadsThem() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)
        viewModel.drawOnOpenFrame()
        viewModel.onFrameClick(0)
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDelete()

        round()

        assertTrue("the strokes of the frame taken out are written", written(f(2)).containsKey(l(1)))
        assertEquals(listOf(f(1), f(3)), repository.savedFrames.single().map { it.id })
        viewModel.onUndoClick()
        assertEquals("the frame open at the delete stays open", f(1), viewModel.ready().frame?.frameId)
        round()
        assertEquals((1..3).map(::f), repository.savedFrames.last().map { it.id })
        // Opened again, the frame reads its cells from the disk, where the round before wrote them.
        viewModel.onFrameClick(1)
        assertEquals(f(2), viewModel.ready().frame?.frameId)
        assertTrue("nothing waits in memory", repository.editedGiven[1].orEmpty().isEmpty())
        assertTrue(repository.stored[f(2)].orEmpty().containsKey(l(1)))
    }

    @Test
    fun deleteOpenFrame_packFails_undoShowsStrokesFromMemory() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)
        viewModel.drawOnOpenFrame()
        val drawn = viewModel.ready().frame
        repository.packFails = true
        try {
            viewModel.onFrameLongPress(1)
            viewModel.onFramesDelete()
            round()
            assertEquals("strokes not packed fail the round", SaveStatus.FAILED, viewModel.ready().saveStatus)
            val reads = repository.rendered.size

            viewModel.onUndoClick()

            assertSame("the frame kept in memory shows again", drawn, viewModel.ready().frame)
            assertEquals(reads, repository.rendered.size)
            assertTrue(viewModel.inked())
        } finally {
            // Else the timer of a failed test tries again forever, 8 MB a copy, once the test ends.
            repository.packFails = false
        }
        round()
        assertTrue(written(f(2)).containsKey(l(1)))
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun addFrame_savesFramesAfterCells() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.drawOnOpenFrame()
        viewModel.onAddFrame()

        round()

        assertEquals(1, repository.savedFrames.size)
        assertEquals(viewModel.ids(), repository.savedFrames.single().map { it.id })
        assertTrue(repository.calls.indexOf("save") < repository.calls.indexOf("frames"))
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        assertTrue(logger.entries.any { it.message.startsWith("Save: frames ok") })
    }

    @Test
    fun saveFramesFails_keepsStale_andRetries() = runTest {
        useProject(frames = 3)
        repository.saveFramesOutcomes += SaveOutcome.FAILED
        val (viewModel, effects) = newViewModel()
        viewModel.onAddFrame()

        round()
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
        assertTrue(effects.any { it is EditorEffect.SaveFailed })
        round()

        assertEquals(2, repository.savedFrames.size)
        assertEquals(repository.savedFrames[0], repository.savedFrames[1])
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun cellsFail_framesWaitForTheirCells() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onDuplicateFrame()
        repository.outcomes += SaveOutcome.FAILED

        round()
        assertTrue(
            "project.json never names a copy whose cells are not written",
            repository.savedFrames.isEmpty(),
        )
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
        round()

        assertEquals(listOf("save", "save", "frames"), repository.calls)
        assertEquals(4, repository.savedFrames.single().size)
    }

    @Test
    fun noFrameChange_doesNotSaveFrames() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.drawOnOpenFrame()
        round()
        assertTrue(repository.saves.isNotEmpty())
        assertTrue(repository.savedFrames.isEmpty())
    }

    @Test
    fun addFrame_saveFramesFails_backStays_thenLeaves() = runTest {
        useProject(frames = 3)
        repository.saveFramesOutcomes += SaveOutcome.FAILED
        val (viewModel, effects) = newViewModel()
        viewModel.onAddFrame()

        viewModel.onBackClick()
        runCurrent()
        assertFalse("the screen stays", EditorEffect.Leave in effects)
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)

        viewModel.onBackClick()
        runCurrent()
        assertTrue(EditorEffect.Leave in effects)
    }

    @Test
    fun undoDelete_doesNotSaveLayers() = runTest {
        useProject(frames = 4)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDelete()
        round()
        viewModel.onUndoClick()

        round()

        assertEquals(2, repository.savedFrames.size)
        assertTrue(repository.savedLayers.isEmpty())
    }

    @Test
    fun duplicate_packFails_strokesStillSavedLater() = runTest {
        useProject(frames = 3)
        val (viewModel, effects) = newViewModel()
        viewModel.drawOnOpenFrame()
        repository.packFails = true
        try {
            viewModel.onDuplicateFrame()

            assertEquals((1..3).map(::f), viewModel.ids())
            assertEquals(listOf(EditorEffect.FramesCopyFailed), effects)
        } finally {
            repository.packFails = false
        }
        round()
        assertTrue("the strokes of the open frame are still written", written(f(1)).containsKey(l(1)))
    }

    @Test
    fun duplicateThenBack_savesCopiesBeforeLeave() = runTest {
        useProject(frames = 3)
        repository.holdReadCells()
        val (viewModel, effects) = newViewModel()
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDuplicate()

        viewModel.onBackClick()
        runCurrent()
        assertFalse("Back waits for the duplicate", EditorEffect.Leave in effects)
        repository.releaseReadCells()
        runCurrent()

        assertEquals(EditorEffect.Leave, effects.last())
        val frames = repository.savedFrames.single()
        assertEquals(4, frames.size)
        assertEquals(mapOf(l(1) to disk(2, 1).toList()), written(frames[2].id))
    }

    @Test
    fun openAgain_duringDuplicate_dropsIt() = runTest {
        useProject(frames = 3)
        repository.holdReadCells()
        val (viewModel, _) = newViewModel()
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDuplicate()

        viewModel.open()
        repository.releaseReadCells()
        runCurrent()

        assertEquals((1..3).map(::f), viewModel.ids())
        assertFalse(viewModel.ready().canUndo)
        // Control: the same duplicate, not opened again meanwhile, adds its copy.
        repository.holdReadCells()
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDuplicate()
        repository.releaseReadCells()
        runCurrent()
        assertEquals(4, viewModel.ids().size)
    }

    /**
     * Two duplicates of the open frame tapped while the first still reads its cells (plan T-030, review): the second
     * runs after the first, on the frame open then (the first copy), in two steps.
     */
    @Test
    fun duplicateTwice_whileReading_secondAfterFirst() = runTest {
        useProject(frames = 3)
        repository.holdReadCells()
        val (viewModel, _) = newViewModel()

        viewModel.onDuplicateFrame()
        viewModel.onDuplicateFrame()
        assertEquals("nothing yet", 3, viewModel.ids().size)
        repository.releaseReadCells()
        runCurrent()

        val ids = viewModel.ids()
        assertEquals(5, ids.size)
        val (first, second) = ids[1] to ids[2]
        assertEquals(listOf(f(1), first, second, f(2), f(3)), ids)
        assertEquals("the second copy is open", 2, viewModel.ready().frameIndex)
        round()
        assertEquals(mapOf(l(1) to disk(1, 1).toList()), written(first))
        assertEquals("a copy of the first copy", mapOf(l(1) to disk(1, 1).toList()), written(second))
        viewModel.onUndoClick()
        assertEquals(listOf(f(1), first, f(2), f(3)), viewModel.ids())
        viewModel.onUndoClick()
        assertEquals((1..3).map(::f), viewModel.ids())
        assertFalse(viewModel.ready().canUndo)
    }

    /**
     * "Delete frames" tapped while "Duplicate frames" of the same selection still reads: the delete waits, then takes
     * out the frames selected when it was tapped; the copies stay. Two steps.
     */
    @Test
    fun duplicateThenDelete_queued_deleteAfterCopies() = runTest {
        useProject(frames = 3)
        repository.holdReadCells()
        val (viewModel, _) = newViewModel()
        viewModel.onFrameLongPress(1)

        viewModel.onFramesDuplicate()
        viewModel.onFramesDelete()
        repository.releaseReadCells()
        runCurrent()

        val ids = viewModel.ids()
        assertEquals(3, ids.size)
        assertEquals(f(1), ids[0])
        assertEquals(f(3), ids[2])
        assertFalse("frame 2 is taken out, its copy stays", f(2) in ids)
        viewModel.onUndoClick()
        assertEquals(4, viewModel.ids().size)
        viewModel.onUndoClick()
        assertEquals((1..3).map(::f), viewModel.ids())
    }

    /** Pasted while the cells of the round are being written: `project.json` gets the copy only after its cells. */
    @Test
    fun pasteWhileCellsWrite_framesWaitForCopyCells() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameLongPress(1)
        viewModel.onFramesCopy()
        viewModel.drawOnOpenFrame()
        viewModel.onAddFrame()
        repository.holdSave()

        round()
        assertEquals("the round writes its cells", 1, repository.saves.size)
        viewModel.onFramesPaste()
        val pasted = viewModel.ids()[viewModel.ready().frameIndex]
        repository.releaseSave()
        runCurrent()

        assertFalse("not in project.json before its cells", pasted in repository.savedFrames.last().map { it.id })
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        round()
        assertTrue(written(pasted).isNotEmpty())
        assertTrue(pasted in repository.savedFrames.last().map { it.id })
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun longPressWhileSelecting_addsNewRange() = runTest {
        useProject(frames = 8)
        val (viewModel, _) = newViewModel()
        viewModel.select(0, 1)

        viewModel.onFrameLongPress(4)
        assertEquals("the frames selected stay", setOf(f(1), f(2), f(5)), viewModel.ready().frameSelection?.ids)
        viewModel.onFrameRangeSelect(4, 6)
        assertEquals(setOf(f(1), f(2), f(5), f(6), f(7)), viewModel.ready().frameSelection?.ids)
        viewModel.onFrameRangeSelect(4, 3)
        assertEquals(
            "the new range follows the finger",
            setOf(f(1), f(2), f(4), f(5)),
            viewModel.ready().frameSelection?.ids,
        )
    }

    @Test
    fun copy_outOfMemory_changesNothing_andTellsUser() = runTest {
        useProject(frames = 3)
        repository.readCellsError = OutOfMemoryError("no memory in this test")
        val (viewModel, effects) = newViewModel()
        viewModel.select(0, 2)

        viewModel.onFramesCopy()
        viewModel.onFramesDuplicate()

        assertEquals(0, viewModel.ready().copiedFrames)
        assertEquals((1..3).map(::f), viewModel.ids())
        assertEquals(listOf(EditorEffect.FramesCopyFailed, EditorEffect.FramesCopyFailed), effects)
        assertTrue(logger.entries.any { it.message == "Frames: COPY_FAILED OutOfMemoryError" })
    }

    @Test
    fun deleteNeighbour_reloadsOnion() = runTest {
        useProject(frames = 4, onion = OnionSkinSettings(enabled = true, framesBefore = 1, framesAfter = 1))
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(2)
        assertEquals(listOf(1), repository.onionLoads.last().frames.before)

        viewModel.onFrameLongPress(1)
        viewModel.onFramesDelete()

        assertEquals(f(3), viewModel.ready().frame?.frameId)
        assertEquals(1, viewModel.ready().frameIndex)
        val load = repository.onionLoads.last()
        assertEquals("frame 1 is now the one before", listOf(0), load.frames.before)
        assertEquals(listOf(2), load.frames.after)
        viewModel.onUndoClick()
        assertEquals("undone, frame 2 is the one before again", listOf(1), repository.onionLoads.last().frames.before)
    }

    @Test
    fun addLayerThenAddFrame_undoneInOrder() = runTest {
        repository.project = sampleLayersProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        viewModel.onAddFrame()
        assertEquals(5, viewModel.ready().project.layers.size)
        assertEquals(4, viewModel.ids().size)

        viewModel.onUndoClick()
        assertEquals(3, viewModel.ids().size)
        assertEquals(5, viewModel.ready().project.layers.size)
        viewModel.onUndoClick()
        assertEquals(4, viewModel.ready().project.layers.size)
        assertEquals(3, viewModel.ids().size)
        assertEquals(4, viewModel.ready().frame?.layers?.size)
    }

    @Test
    fun frameChanges_endCanvasSelection() = runTest {
        useProject(frames = 3)
        val (viewModel, _) = newViewModel()
        viewModel.drawOnOpenFrame()
        viewModel.onToolClick(EditorTool.SELECT)
        val lasso = listOf(PointF(50f, 50f), PointF(350f, 50f), PointF(350f, 350f), PointF(50f, 350f))
        viewModel.onLasso(f(1), lasso)
        assertNotNull("lifted", viewModel.ready().selection)

        viewModel.onFrameLongPress(2)

        assertNull("the selection of the canvas ends", viewModel.ready().selection)
        viewModel.onFrameSelectionClose()
        viewModel.onLasso(f(1), lasso)
        assertNotNull(viewModel.ready().selection)
        viewModel.onAddFrame()
        assertNull(viewModel.ready().selection)
    }

    @Test
    fun logs_countsOnly() = runTest {
        useProject(frames = 12)
        val (viewModel, _) = newViewModel()
        viewModel.select(0, 9)
        viewModel.onFramesDuplicate()
        viewModel.onAddFrame()
        viewModel.onFrameLongPress(0)
        viewModel.onFramesCopy()
        viewModel.onFramesPaste()
        viewModel.onFrameLongPress(0)
        viewModel.onFramesDelete()

        val messages = logger.entries.map { it.message }
        assertTrue("Frames: duplicate count=10" in messages)
        assertTrue("Frames: add count=23" in messages)
        assertTrue("Frames: copy count=1" in messages)
        assertTrue("Frames: paste count=1" in messages)
        assertTrue("Frames: delete count=1" in messages)
        val ids = viewModel.ids().map { it.value } + (1..12).map { f(it).value }
        assertTrue(messages.none { message -> ids.any { it in message } || "Bouncing ball" in message })
    }
}
