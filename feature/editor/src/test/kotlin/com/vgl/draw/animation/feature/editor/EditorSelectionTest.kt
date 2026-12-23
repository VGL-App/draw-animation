package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.drawing.LayerCell
import com.vgl.draw.animation.feature.editor.drawing.SelectionGrip
import com.vgl.draw.animation.feature.editor.drawing.SelectionMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The selection tool in [EditorViewModel] (plan T-062, section 4; spec editor, KB-5 and KB-11). A repository in
 * memory; frame 1 is 1080 x 1920 with square A (red, 100..200) and square B (blue, 600..700) on its top layer. NATIVE
 * graphics: the pixels are real.
 *
 * The selection is never in the history: lifting and ending it change no pixel and push no step; every change of it
 * is one step that puts back the pixels before it. Undo and redo end the selection first.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorSelectionTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val frameId = sampleFrameId(1)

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
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private val top: LayerCell get() = repository.contentOf(0).layers.last()

    private fun paint(rect: Rect, color: Int) {
        val frame = repository.contentOf(0)
        val image = top.bitmap
            ?: Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888).also { top.bitmap = it }
        Canvas(image).drawRect(rect, Paint().apply { this.color = color })
    }

    private fun pixels(): IntArray {
        val image = checkNotNull(top.bitmap)
        return IntArray(image.width * image.height).also {
            image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
        }
    }

    private fun pixel(x: Int, y: Int): Int = checkNotNull(top.bitmap).getPixel(x, y)

    private fun square(left: Float, top: Float, right: Float, bottom: Float) =
        listOf(PointF(left, top), PointF(right, top), PointF(right, bottom), PointF(left, bottom))

    /** Frame 1 with A and B, the selection tool chosen. */
    private fun TestScope.selecting(): Pair<EditorViewModel, List<EditorEffect>> {
        // Two halves, so a flip changes pixels.
        paint(Rect(100, 100, 150, 200), Color.RED)
        paint(Rect(150, 100, 200, 200), Color.GREEN)
        paint(Rect(600, 600, 700, 700), Color.BLUE)
        val made = newViewModel()
        runCurrent()
        made.first.onToolClick(EditorTool.SELECT)
        return made
    }

    private fun EditorViewModel.liftA() = onLasso(frameId, square(80f, 80f, 220f, 220f))

    private fun EditorViewModel.drag(from: PointF, to: PointF, grip: SelectionGrip = SelectionGrip.INSIDE) =
        onSelectionDrag(frameId, grip, from, to)

    private fun messages(level: LogLevel) = logger.entries.filter { it.level == level }.map { it.message }

    @Test
    fun lasso_liftsA_cellUnchanged_noStep() = runTest {
        val (viewModel, _) = selecting()
        val before = pixels()
        viewModel.liftA()
        val selection = viewModel.ready().selection
        assertNotNull("lifted", selection)
        assertEquals(SelectionMode.MOVE, selection!!.mode)
        assertArrayEquals("the cell shows the same, with no hole", before, pixels())
        assertFalse("lifting is not a step", viewModel.ready().canUndo)
        assertFalse("nothing to save", top.edited)
        assertTrue("Select: lifted" in messages(LogLevel.INFO))
    }

    @Test
    fun lasso_emptyArea_orOtherTool_noSelection() = runTest {
        val (viewModel, _) = selecting()
        viewModel.onLasso(frameId, square(300f, 300f, 500f, 500f))
        assertNull("nothing inside", viewModel.ready().selection)
        viewModel.onToolClick(EditorTool.BRUSH)
        viewModel.liftA()
        assertNull("another tool lifts nothing", viewModel.ready().selection)
        viewModel.onToolClick(EditorTool.SELECT)
        viewModel.liftA()
        assertNotNull("control: the selection tool around A", viewModel.ready().selection)
    }

    /** KB-11, tiêu chí 1 và 2: each change of the selection is one step; undo and redo give back every pixel. */
    @Test
    fun eachOperation_isOneUndoStep_undoRedoExact() = runTest {
        val (viewModel, _) = selecting()
        val snapshots = mutableListOf(pixels())
        viewModel.liftA()
        viewModel.drag(PointF(150f, 150f), PointF(450f, 150f))
        snapshots += pixels()
        viewModel.onSelectionFlip()
        snapshots += pixels()
        viewModel.onSelectionModeChange(SelectionMode.RESIZE)
        assertEquals(SelectionMode.RESIZE, viewModel.ready().selection?.mode)
        viewModel.drag(PointF(500f, 150f), PointF(550f, 150f))
        snapshots += pixels()
        viewModel.onSelectionModeChange(SelectionMode.ROTATE)
        viewModel.drag(PointF(550f, 150f), PointF(450f, 250f))
        snapshots += pixels()
        viewModel.onSelectionCopy()
        snapshots += pixels()
        viewModel.onSelectionDelete()
        snapshots += pixels()
        assertNull("delete ends the selection", viewModel.ready().selection)
        assertEquals("six pictures differ", 6, snapshots.take(6).map { it.toList() }.toSet().size)
        assertArrayEquals("deleting the copy leaves the picture before it", snapshots[4], snapshots[6])

        for (i in 5 downTo 0) {
            viewModel.onUndoClick()
            runCurrent()
            assertArrayEquals("after undo back to $i", snapshots[i], pixels())
        }
        assertFalse("no step for the lifting", viewModel.ready().canUndo)
        for (i in 1..6) {
            viewModel.onRedoClick()
            runCurrent()
            assertArrayEquals("after redo to $i", snapshots[i], pixels())
        }
        assertFalse(viewModel.ready().canRedo)
        // Never where, never how much (ADR-0019).
        assertTrue(messages(LogLevel.DEBUG).filter { it.startsWith("Select") }.none { it.any(Char::isDigit) })
    }

    @Test
    fun undoWhileLifted_endsSelection_thenUndoesLastChange() = runTest {
        val (viewModel, _) = selecting()
        val original = pixels()
        viewModel.liftA()
        viewModel.drag(PointF(150f, 150f), PointF(450f, 150f))
        val moved = pixels()
        assertFalse("the drag moved A", original.contentEquals(moved))
        viewModel.onUndoClick()
        assertNull("undo ends the selection at once", viewModel.ready().selection)
        runCurrent()
        assertArrayEquals(original, pixels())
        viewModel.onRedoClick()
        runCurrent()
        assertArrayEquals(moved, pixels())
        assertNull("redo does not lift again", viewModel.ready().selection)
        // A drag of the selection that ended does nothing.
        viewModel.drag(PointF(450f, 150f), PointF(450f, 450f))
        assertArrayEquals(moved, pixels())
    }

    @Test
    fun selectionEnds_withoutChangingPixels() = runTest {
        val (viewModel, effects) = selecting()
        val ends = listOf<Pair<String, EditorViewModel.() -> Unit>>(
            "tap outside" to { onSelectionEnd() },
            "select tool again" to { onToolAgain(EditorTool.SELECT) },
            "another tool" to {
                onToolClick(EditorTool.BRUSH)
                onToolClick(EditorTool.SELECT)
            },
            "another frame" to { onFrameClick(1) },
        )
        for ((name, end) in ends) {
            viewModel.onFrameClick(0)
            runCurrent()
            viewModel.liftA()
            viewModel.drag(PointF(150f, 150f), PointF(150f, 450f))
            viewModel.drag(PointF(150f, 450f), PointF(150f, 150f))
            assertNotNull(name, viewModel.ready().selection)
            val before = pixels()
            val canUndo = viewModel.ready().canUndo
            viewModel.end()
            runCurrent()
            assertNull(name, viewModel.ready().selection)
            assertArrayEquals(name, before, pixels())
            assertEquals(name, canUndo, viewModel.ready().canUndo)
        }
        assertTrue("the select tool says no Coming soon", EditorEffect.ComingSoon !in effects)
    }

    /** Saving while a selection is lifted writes what the user sees: the cell never has a hole (plan T-062, 3.1). */
    @Test
    fun timerSave_whileLifted_writesWhatIsSeen_selectionStays() = runTest {
        val (viewModel, _) = selecting()
        viewModel.liftA()
        viewModel.drag(PointF(150f, 150f), PointF(450f, 150f))
        advanceTimeBy(EditorViewModel.AUTOSAVE_DELAY_MILLIS + 1)
        runCurrent()
        assertEquals(1, repository.saves.size)
        val saved = checkNotNull(repository.packedImages.single()[top.layerId])
        assertEquals("A where it was dropped", Color.RED, saved.getPixel(420, 150))
        assertEquals("no A left behind", 0, Color.alpha(saved.getPixel(150, 150)))
        assertEquals("B", Color.BLUE, saved.getPixel(650, 650))
        assertNotNull("saving does not end the selection", viewModel.ready().selection)
        viewModel.drag(PointF(450f, 150f), PointF(750f, 150f))
        assertEquals(Color.RED, pixel(720, 150))
        assertEquals("nothing left where it was saved", 0, Color.alpha(pixel(420, 150)))
    }

    @Test
    fun noMemory_changeDoesNothing_selectionStays() = runTest {
        val (viewModel, _) = selecting()
        viewModel.liftA()
        val before = pixels()
        repository.areaCopyFails = true
        viewModel.drag(PointF(150f, 150f), PointF(450f, 150f))
        assertArrayEquals(before, pixels())
        assertNotNull(viewModel.ready().selection)
        assertFalse(viewModel.ready().canUndo)
        assertTrue("Select: no memory" in messages(LogLevel.WARN))
        viewModel.onSelectionEnd()
        viewModel.liftA()
        assertNull("no memory to lift", viewModel.ready().selection)
        assertEquals("lifting without memory says so too", 2, messages(LogLevel.WARN).count { it == NO_MEMORY })
        assertTrue("not as if nothing was there", "Select: nothing lifted" !in messages(LogLevel.INFO))
    }

    /** Wholly beside the canvas a change has nothing to change: no step, no false "no memory"; Delete still ends it. */
    @Test
    fun besideCanvas_noStep_noWarning_deleteEnds() = runTest {
        val (viewModel, _) = selecting()
        viewModel.liftA()
        viewModel.drag(PointF(150f, 150f), PointF(3150f, 150f))
        assertTrue("the first drag took A off the canvas", viewModel.ready().canUndo)
        assertEquals(0, Color.alpha(pixel(120, 150)))
        val before = pixels()
        viewModel.drag(PointF(3150f, 150f), PointF(3450f, 150f))
        assertArrayEquals(before, pixels())
        assertTrue("no false warning", NO_MEMORY !in messages(LogLevel.WARN))
        assertNotNull(viewModel.ready().selection)
        viewModel.onSelectionDelete()
        assertNull("Delete ends the selection even beside the canvas", viewModel.ready().selection)
        assertTrue(NO_MEMORY !in messages(LogLevel.WARN))
    }

    /**
     * Another layer chosen, the layer hidden, a layer added, the layer moved (plan T-062, 3.1 b, with T-027): the
     * selection ends where it is drawn, no pixel of its cell changes, and only adding a layer pushes a step.
     */
    @Test
    fun layerChange_endsSelection_cellUnchanged() = runTest {
        repository.project = sampleLayersProject()
        val shadow = sampleLayerId(3)
        val ballId = sampleLayerId(4)
        val (viewModel, _) = selecting()
        // The cell of "Ball", the layer chosen; the same object whatever the order of the layers.
        val ball = top
        assertEquals(ballId, ball.layerId)
        val changes: List<Pair<String, () -> Unit>> = listOf(
            "another layer chosen" to { viewModel.onLayerSelect(shadow) },
            "the layer hidden" to { viewModel.onLayerVisibilityToggle(ballId) },
            "a layer added" to { viewModel.onLayerAdd("Layer 5") },
            "the layer moved" to { viewModel.onLayerMove(ballId, 0) },
        )
        var left = 100f
        for ((name, change) in changes) {
            viewModel.onLasso(frameId, square(left - 20f, 80f, left + 120f, 220f))
            viewModel.drag(PointF(left + 50f, 150f), PointF(left + 100f, 150f))
            left += 50f
            assertNotNull("$name: lifted", viewModel.ready().selection)
            val image = checkNotNull(ball.bitmap)
            val before = IntArray(image.width * image.height).also {
                image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
            }
            val undoSteps = viewModel.ready().canUndo
            change()
            runCurrent()
            assertNull("$name: the selection ended", viewModel.ready().selection)
            val after = IntArray(image.width * image.height).also {
                image.getPixels(it, 0, image.width, 0, 0, image.width, image.height)
            }
            assertArrayEquals("$name: the cell as before", before, after)
            assertEquals("$name: history", undoSteps, viewModel.ready().canUndo)
            // Back to "Ball", shown and chosen, for the next change.
            if (!viewModel.ready().project.layers.first { it.id == ballId }.visible) {
                viewModel.onLayerVisibilityToggle(ballId)
            }
            viewModel.onLayerSelect(ballId)
            assertEquals(ballId, viewModel.ready().activeLayerId)
        }
    }

    /** Nothing is lifted from a hidden layer, as nothing is drawn into it (plan T-027, question 5). */
    @Test
    fun hiddenLayer_lassoLiftsNothing() = runTest {
        val (viewModel, _) = selecting()
        val active = viewModel.ready().activeLayerId
        viewModel.onLayerVisibilityToggle(active)
        viewModel.liftA()
        assertNull("hidden: nothing lifted", viewModel.ready().selection)
        assertTrue("Select: layer hidden" in messages(LogLevel.DEBUG))
        assertFalse(viewModel.ready().canUndo)

        // Control: shown again, A is lifted.
        viewModel.onLayerVisibilityToggle(active)
        viewModel.liftA()
        assertNotNull(viewModel.ready().selection)
    }

    private companion object {
        const val NO_MEMORY = "Select: no memory"
    }
}
