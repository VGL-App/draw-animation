package com.vgl.draw.animation.feature.editor

import android.graphics.Color
import android.graphics.PointF
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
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
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Layers 1 to 5 of [EditorViewModel] (plan T-027, section 4; spec editor, KB-6, KB-11): [sampleLayersProject], bottom
 * to top Background, Sketch (hidden), Shadow, Ball; canvas 1080 x 1920; "frame 1" is index 0. NATIVE graphics: strokes
 * go into real bitmaps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorLayersTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository(sampleLayersProject())
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private var savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))

    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))

    private val background = sampleLayerId(1)
    private val sketch = sampleLayerId(2)
    private val shadow = sampleLayerId(3)
    private val ball = sampleLayerId(4)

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

    private fun EditorViewModel.layerIds(): List<LayerId> = ready().project.layers.map { it.id }

    private fun EditorViewModel.frame(): FrameContent = checkNotNull(ready().frame)

    /** The layer just added to the four of [sampleLayersProject], chosen; fails when none was added. */
    private fun EditorViewModel.addedLayer(): LayerId {
        assertEquals("a layer was added", 5, layerIds().size)
        return ready().activeLayerId
    }

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** From (100, 100) to (300, 300) through (200, 200). */
    private fun line(spec: com.vgl.draw.animation.feature.editor.drawing.BrushSpec = brush) =
        Stroke(spec, listOf(point(100f, 100f), point(200f, 200f), point(300f, 300f)))

    /** The pixel of layer [id] of the open frame; transparent while its cell has no image. */
    private fun EditorViewModel.pixel(id: LayerId, x: Int = 200, y: Int = 200): Int =
        frame().layers.first { it.layerId == id }.bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    private fun EditorViewModel.hasInk(id: LayerId): Boolean = Color.alpha(pixel(id)) > 0

    @Test
    fun add_belowLimit_addsAboveActiveAndSelects() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onLayerSelect(shadow)
        val revision = viewModel.ready().revision

        viewModel.onLayerAdd("Layer 5")

        val ids = viewModel.layerIds()
        assertEquals(5, ids.size)
        val added = ids[3]
        assertEquals(listOf(background, sketch, shadow, added, ball), ids)
        val layer = viewModel.ready().project.layers[3]
        assertEquals("Layer 5", layer.name)
        assertTrue(layer.visible)
        assertEquals(added, viewModel.ready().activeLayerId)
        assertEquals(ids, viewModel.frame().layers.map { it.layerId })
        assertNull(viewModel.frame().layers[3].bitmap)
        assertTrue(viewModel.ready().revision > revision)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertTrue(viewModel.ready().canUndo)
        assertTrue(effects.isEmpty())
        assertTrue(logger.entries.any { it.message == "Layer add: count=5" })
    }

    @Test
    fun add_atFive_comingSoonNothingAdded() = runTest {
        repository.project = sampleLayersProject(extraLayers = 1)
        val (viewModel, effects) = newViewModel()

        viewModel.onLayerAdd("Layer 6")

        assertEquals(listOf(EditorEffect.ComingSoon), effects)
        assertEquals(5, viewModel.layerIds().size)
        assertFalse(viewModel.ready().canUndo)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        assertTrue(logger.entries.any { it.message == "Layer add: limit" })
    }

    @Test
    fun add_unlocked_upToTen() = runTest {
        repository.project = sampleLayersProject(extraLayers = 1, extraLayersUnlocked = true)
        val (viewModel, effects) = newViewModel()

        viewModel.onLayerAdd("Layer 6")
        assertEquals(6, viewModel.layerIds().size)
        assertTrue(effects.isEmpty())
        repeat(4) { viewModel.onLayerAdd("Layer ${7 + it}") }
        assertEquals(10, viewModel.layerIds().size)
        assertTrue(effects.isEmpty())

        viewModel.onLayerAdd("Layer 11")
        assertEquals(10, viewModel.layerIds().size)
        assertEquals(listOf(EditorEffect.ComingSoon), effects)
    }

    @Test
    fun strokeAfterAdd_drawsIntoNewLayer() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: before the add, the stroke goes into Ball, the layer chosen.
        viewModel.onStroke(sampleFrameId(1), line())
        assertTrue(viewModel.hasInk(ball))
        viewModel.onUndoClick()
        assertFalse(viewModel.hasInk(ball))

        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        viewModel.onStroke(sampleFrameId(1), line())

        assertTrue(viewModel.hasInk(added))
        assertFalse(viewModel.hasInk(ball))
    }

    @Test
    fun undoAdd_removesLayerRestoresActive_redoAddsBack() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerSelect(shadow)
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()

        viewModel.onUndoClick()
        assertEquals(listOf(background, sketch, shadow, ball), viewModel.layerIds())
        assertEquals(shadow, viewModel.ready().activeLayerId)
        assertEquals(4, viewModel.frame().layers.size)
        assertTrue(viewModel.ready().canRedo)
        assertFalse(viewModel.ready().canUndo)

        viewModel.onRedoClick()
        assertEquals(listOf(background, sketch, shadow, added, ball), viewModel.layerIds())
        assertEquals(added, viewModel.ready().activeLayerId)
        assertEquals(viewModel.layerIds(), viewModel.frame().layers.map { it.layerId })
        assertTrue(viewModel.ready().canUndo)
        assertFalse(viewModel.ready().canRedo)
    }

    @Test
    fun undoAdd_afterStroke_strokeUndoneFirst() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        viewModel.onStroke(sampleFrameId(1), line())
        assertTrue(viewModel.hasInk(added))

        viewModel.onUndoClick()
        assertTrue(added in viewModel.layerIds())
        assertFalse(viewModel.hasInk(added))

        viewModel.onUndoClick()
        assertFalse(added in viewModel.layerIds())
        // Redo both: the layer and its stroke come back.
        viewModel.onRedoClick()
        viewModel.onRedoClick()
        assertTrue(viewModel.hasInk(added))
    }

    @Test
    fun undoAdd_afterSavedStroke_redo_noStaleCell() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        // The cell of the new layer was written, with the stroke.
        assertTrue(repository.stored[sampleFrameId(1)].orEmpty().containsKey(added))
        val writes = repository.saves.size

        viewModel.onUndoClick()
        viewModel.onUndoClick()
        assertFalse(added in viewModel.layerIds())
        advanceTimeBy(25_001)
        // The cell undone back to transparent is written even though its layer is gone: nothing on the disk keeps
        // the stroke undone.
        assertTrue(repository.saves.size > writes)
        assertTrue(repository.saves.last()[sampleFrameId(1)].orEmpty().containsKey(added))

        viewModel.onRedoClick()
        viewModel.onFrameClick(1)
        viewModel.onFrameClick(0)
        assertEquals(added, viewModel.ready().activeLayerId)
        assertFalse(viewModel.hasInk(added))
    }

    @Test
    fun undoAdd_frameFailed_stillUndoes() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        repository.failFrames = setOf(1)
        viewModel.onFrameClick(1)
        assertNull(viewModel.ready().frame)

        viewModel.onUndoClick()
        assertEquals(4, viewModel.layerIds().size)
        assertTrue(viewModel.ready().canRedo)

        viewModel.onRedoClick()
        assertEquals(5, viewModel.layerIds().size)
    }

    @Test
    fun addWhileFrameLoads_frameGetsNewCell() = runTest {
        val (viewModel, _) = newViewModel()
        repository.hold(1)
        viewModel.onFrameClick(1)
        assertNull(viewModel.ready().frame)

        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        repository.release(1)

        assertEquals(viewModel.layerIds(), viewModel.frame().layers.map { it.layerId })
        viewModel.onStroke(sampleFrameId(2), line())
        assertTrue(viewModel.hasInk(added))
    }

    @Test
    fun select_strokeGoesToSelected() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerSelect(background)
        viewModel.onStroke(sampleFrameId(1), line())

        assertTrue(viewModel.hasInk(background))
        assertFalse(viewModel.hasInk(ball))
        assertTrue(logger.entries.any { it.message == "Layer: select index=0" })
    }

    @Test
    fun move_reordersProjectAndFrame() = runTest {
        val (viewModel, _) = newViewModel()
        val cells = viewModel.frame().layers.associateBy { it.layerId }
        val revision = viewModel.ready().revision

        viewModel.onLayerMove(ball, 0)

        assertEquals(listOf(ball, background, sketch, shadow), viewModel.layerIds())
        assertEquals(viewModel.layerIds(), viewModel.frame().layers.map { it.layerId })
        viewModel.frame().layers.forEach { assertSame(cells[it.layerId], it) }
        assertTrue(viewModel.ready().revision > revision)
        assertFalse(viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.message == "Layer move: from=3 to=0" })
    }

    @Test
    fun move_sameIndex_nothing() = runTest {
        val (viewModel, _) = newViewModel()
        val revision = viewModel.ready().revision

        viewModel.onLayerMove(ball, 3)

        assertEquals(revision, viewModel.ready().revision)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        // Control: a move to another place does change the layers.
        viewModel.onLayerMove(ball, 0)
        assertTrue("a move to another place", viewModel.ready().revision > revision)
    }

    @Test
    fun toggleVisibility_hidesOnCanvas() = runTest {
        val (viewModel, _) = newViewModel()
        val revision = viewModel.ready().revision

        viewModel.onLayerVisibilityToggle(ball)

        assertFalse(viewModel.ready().project.layers.last().visible)
        assertFalse(viewModel.frame().layers.last().visible)
        assertTrue(viewModel.ready().revision > revision)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertFalse(viewModel.ready().canUndo)

        viewModel.onLayerVisibilityToggle(ball)
        assertTrue(viewModel.ready().project.layers.last().visible)
        assertTrue(viewModel.frame().layers.last().visible)
    }

    @Test
    fun layerChanges_savedWithAutosave() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: nothing changed, nothing written.
        advanceTimeBy(25_001)
        assertTrue(repository.savedLayers.isEmpty())

        viewModel.onLayerMove(ball, 0)
        viewModel.onLayerVisibilityToggle(ball)
        advanceTimeBy(25_001)

        assertEquals(1, repository.savedLayers.size)
        val written = repository.savedLayers.single()
        assertEquals(listOf(ball, background, sketch, shadow), written.map { it.id })
        assertFalse(written.first().visible)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun saveLayersFails_retriedNextRound() = runTest {
        repository.saveLayersOutcome = SaveOutcome.FAILED
        val (viewModel, effects) = newViewModel()
        viewModel.onLayerMove(ball, 0)
        advanceTimeBy(25_001)

        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
        assertEquals(listOf(EditorEffect.SaveFailed(SaveOutcome.FAILED, leaving = false)), effects)

        repository.saveLayersOutcome = SaveOutcome.SAVED
        advanceTimeBy(25_001)
        assertEquals(2, repository.savedLayers.size)
        assertEquals(repository.savedLayers[0], repository.savedLayers[1])
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun strokeAndLayerChange_cellsThenLayersInOneRound() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)

        assertEquals(listOf("save", "layers"), repository.calls)
        assertTrue(repository.saves.single()[sampleFrameId(1)].orEmpty().containsKey(added))
        assertTrue(repository.savedLayers.single().any { it.id == added })
    }

    @Test
    fun layerChangeDuringRound_savedInNextRound() = runTest {
        val (viewModel, _) = newViewModel()
        repository.holdPack()
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        viewModel.onLayerMove(ball, 0)
        repository.releasePack()
        advanceTimeBy(25_001)

        assertTrue(repository.savedLayers.isNotEmpty())
        assertEquals(listOf(ball, background, sketch, shadow), repository.savedLayers.last().map { it.id })
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun hiddenActive_strokeFillShapeTextDropped() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerVisibilityToggle(ball)
        advanceTimeBy(25_001)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)

        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onToolClick(EditorTool.FILL)
        viewModel.onFill(sampleFrameId(1), 10f, 10f)
        viewModel.onToolClick(EditorTool.SHAPE)
        viewModel.onShape(sampleFrameId(1), ShapeDrag(PointF(100f, 100f), PointF(400f, 400f)))
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("Hi")
        viewModel.onTextDone(FakeTextRasterizer())
        // With symmetry on, neither the stroke nor its mirror goes in (plan T-027, section 6).
        viewModel.onToolClick(EditorTool.BRUSH)
        viewModel.onSymmetryToggle(true)
        viewModel.onStroke(sampleFrameId(1), line())

        assertTrue(viewModel.frame().layers.all { it.bitmap == null })
        assertFalse(viewModel.ready().canUndo)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)

        // Control 1: shown again, a stroke goes in.
        viewModel.onLayerVisibilityToggle(ball)
        viewModel.onToolClick(EditorTool.BRUSH)
        viewModel.onStroke(sampleFrameId(1), line())
        assertTrue(viewModel.hasInk(ball))
    }

    @Test
    fun hiddenActive_eraseAllLayers_erasesVisibleOnly() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerSelect(shadow)
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onLayerSelect(ball)
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onLayerVisibilityToggle(ball)
        viewModel.onToolClick(EditorTool.ERASER)
        viewModel.onEraseAllChange(true)

        viewModel.onStroke(sampleFrameId(1), line(EditorBrushDefaults.eraser(40f, 0)))

        assertFalse(viewModel.hasInk(shadow))
        assertTrue(viewModel.hasInk(ball))
        assertTrue(viewModel.ready().canUndo)
    }

    @Test
    fun cellsSaved_layersFail_roundFails_backStays() = runTest {
        repository.saveLayersOutcome = SaveOutcome.FAILED
        val (viewModel, effects) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onLayerMove(ball, 0)
        advanceTimeBy(25_001)

        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.savedLayers.size)
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
        assertEquals(1, effects.count { it is EditorEffect.SaveFailed })

        viewModel.onBackClick()
        assertFalse(effects.contains(EditorEffect.Leave))
        // Back wrote again, failed again, and said so, as for a cell.
        assertEquals(EditorEffect.SaveFailed(SaveOutcome.FAILED, leaving = true), effects.last())
        // Writes work again: the timer stops trying, so the end of the test does not retry for ever.
        repository.saveLayersOutcome = SaveOutcome.SAVED
    }

    @Test
    fun cellsGone_noSaveLayers() = runTest {
        repository.outcomes += SaveOutcome.GONE
        val (viewModel, _) = newViewModel()
        // Control: with no cell to write, a layer change alone is written.
        viewModel.onLayerMove(ball, 0)
        advanceTimeBy(25_001)
        assertEquals("a layer change alone", 1, repository.savedLayers.size)

        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onLayerMove(ball, 3)
        advanceTimeBy(25_001)

        assertEquals(1, repository.savedLayers.size)
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
    }

    @Test
    fun twoHundredFrames_fifthLayerNoInvite() = runTest {
        repository.project = sampleLayersProject(frames = 200)
        val (viewModel, effects) = newViewModel()

        viewModel.onLayerAdd("Layer 5")

        assertEquals(5, viewModel.layerIds().size)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun activeLayer_keptInSavedState() = runTest {
        val (first, _) = newViewModel()
        first.onLayerSelect(shadow)

        val (second, _) = newViewModel()
        assertEquals(shadow, second.ready().activeLayerId)
    }

    @Test
    fun activeLayer_missing_fallsBackToTop() = runTest {
        // Control: a key the project has is read back.
        savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value, "layer" to shadow.value))
        val (kept, _) = newViewModel()
        assertEquals("a key the project has", shadow, kept.ready().activeLayerId)

        savedState = SavedStateHandle(
            mapOf("projectId" to SAMPLE_PROJECT_ID.value, "layer" to "00000000-0000-0000-0002-000000000099"),
        )
        val (viewModel, _) = newViewModel()
        assertEquals(ball, viewModel.ready().activeLayerId)
    }

    @Test
    fun keptFrame_reshown_followsNewOrder() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        repository.packFails = true
        viewModel.onFrameClick(1)
        viewModel.onLayerMove(ball, 0)
        repository.packFails = false

        viewModel.onFrameClick(0)
        assertEquals(listOf(ball, background, sketch, shadow), viewModel.frame().layers.map { it.layerId })
        assertTrue(viewModel.hasInk(ball))
    }

    @Test
    fun undoAdd_packFails_cellKeptUntilWritten() = runTest {
        // Low memory (plan T-061): the cell of a layer undone away, still to write, is not lost when its PNG fails.
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        viewModel.onUndoClick()
        viewModel.onUndoClick()
        repository.packFails = true
        val before = repository.saves.size
        advanceTimeBy(25_001)
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)

        repository.packFails = false
        advanceTimeBy(25_001)
        assertTrue(repository.saves.size > before)
        assertTrue(repository.saves.last()[sampleFrameId(1)].orEmpty().containsKey(added))
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun addThenProjectReadAgain_activeIsKeptLayer() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        assertNotEquals(ball, added)
        assertNotNull(savedState.get<String>("layer"))
        assertEquals(added.value, savedState.get<String>("layer"))
    }

    @Test
    fun undoAdd_layerChangeWhilePackingFails_cellStillWritten() = runTest {
        // The cell of L, undone away, is taken for saving; while its PNG is made another layer is hidden; the PNG
        // fails. The cell must be marked again and written by a later round (plan T-027, T-061).
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        viewModel.onUndoClick()
        viewModel.onUndoClick()
        val writes = repository.saves.size
        repository.holdPack()
        repository.packFails = true
        advanceTimeBy(25_001)
        viewModel.onLayerVisibilityToggle(shadow)
        repository.releasePack()
        repository.packFails = false
        advanceTimeBy(25_001)
        advanceTimeBy(25_001)

        val later = repository.saves.drop(writes)
        assertTrue(
            "a later write holds the cell of the layer undone away",
            later.any { it[sampleFrameId(1)].orEmpty().containsKey(added) },
        )
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun undoAdd_afterUndoDropped_redo_keepsSavedInk() = runTest {
        // A stroke on L whose undo cannot be read leaves ink on L; that ink is saved. Undoing the add and redoing it
        // with the frame still open shows the ink again, as the disk has it.
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        viewModel.onStroke(sampleFrameId(1), line())
        // Saved: undoing the first stroke then clears its own pixels only, not the whole image (plan T-061).
        advanceTimeBy(25_001)
        viewModel.onStroke(
            sampleFrameId(1),
            Stroke(brush, listOf(point(100f, 600f), point(900f, 600f))),
        )
        repository.patchesUnreadable = true
        viewModel.onUndoClick()
        viewModel.onUndoClick()
        repository.patchesUnreadable = false
        advanceTimeBy(25_001)
        assertTrue(Color.alpha(viewModel.pixel(added, 500, 600)) > 0)

        viewModel.onUndoClick()
        assertFalse(added in viewModel.layerIds())
        advanceTimeBy(25_001)
        viewModel.onRedoClick()

        assertTrue("the ink the disk keeps", Color.alpha(viewModel.pixel(added, 500, 600)) > 0)
    }

    @Test
    fun undoAdd_whileFrameLoads_frameWithoutLayer() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLayerAdd("Layer 5")
        val added = viewModel.addedLayer()
        repository.hold(1)
        viewModel.onFrameClick(1)
        viewModel.onUndoClick()
        repository.release(1)

        assertEquals(viewModel.layerIds(), viewModel.frame().layers.map { it.layerId })
        assertFalse(viewModel.frame().layers.any { it.layerId == added })
    }

    @Test
    fun hiddenActive_eraseOneLayer_dropped() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onLayerVisibilityToggle(ball)
        viewModel.onToolClick(EditorTool.ERASER)

        viewModel.onStroke(sampleFrameId(1), line(EditorBrushDefaults.eraser(40f, 0)))

        assertTrue(viewModel.hasInk(ball))
        assertTrue(logger.entries.any { it.message == "Erase: layer hidden" })
    }

    private fun Project.ids() = layers.map { it.id }
}
