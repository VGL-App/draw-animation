package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.feature.editor.drawing.SelectionGrip
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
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
 * The images of the thumbnails on the timeline (plan T-059, section 4; spec editor, KB-1, KB-9): [EditorViewModel] over
 * a repository in memory, which lists every drawing; the strip is the test's, through `onFramesShown`. The project
 * opens on frame 1 of 48. Two tests call [EditorThumbnails] itself.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorThumbnailsTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var repository = FakeEditorRepository()
    private val logger = RecordingAppLogger()

    private fun TestScope.newViewModel(): EditorViewModel {
        val viewModel = EditorViewModel(
            SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value)),
            repository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            logger,
            FakeSoundSource(),
            FakeVoiceRecorder(),
            FakeSoundPlayer { testScheduler.currentTime },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun EditorViewModel.ids(): List<FrameId> = ready().project.frames.map { it.id }

    private fun EditorViewModel.show(frames: IntRange) = onFramesShown(frames.map { f(it) })

    private fun EditorViewModel.image(frame: FrameId): Bitmap? = thumbnails.value[frame]

    /** A stroke of the tool chosen, through (200, 200), on the open frame. */
    private fun EditorViewModel.stroke() {
        val brush = checkNotNull(ready().strokeSpec())
        onStroke(
            checkNotNull(ready().frame).frameId,
            Stroke(
                brush,
                listOf(StrokePoint(100f, 100f, 1f), StrokePoint(200f, 200f, 1f), StrokePoint(300f, 340f, 1f)),
            ),
        )
    }

    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    private val draws get() = repository.thumbnailDraws
    private val drawn: List<FrameId> get() = draws.map { it.frameId }

    /** The color of the image the latest drawing answered: what a test expects to see shown. */
    private fun EditorViewModel.assertShowsDrawing(frame: FrameId, call: Int) {
        val image = image(frame)
        assertNotNull("an image", image)
        assertEquals(FakeEditorRepository.thumbnailColor(call), image!!.getPixel(0, 0))
    }

    private fun warnings() = logger.entries.filter { it.level == LogLevel.WARN }.map { it.message }

    @Test
    fun nothingShown_drawsNothing() = runTest {
        val viewModel = newViewModel()
        viewModel.stroke()
        advance(1_000)
        assertTrue(draws.isEmpty())
        assertEquals(0, repository.thumbnailOpens)
        // Control: a frame shown is drawn.
        viewModel.show(1..1)
        assertEquals(listOf(f(1)), drawn)
    }

    @Test
    fun shown_drawsThoseFramesOnly_inOrder() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..8)

        assertEquals((1..8).map { f(it) }, drawn)
        assertEquals(1, repository.thumbnailOpens)
        assertEquals("only the open frame is in memory", listOf(f(1)), draws.filter { it.inMemory }.map { it.frameId })
        assertEquals((1..8).map { f(it) }.toSet(), viewModel.thumbnails.value.keys)
        (1..8).forEach { viewModel.assertShowsDrawing(f(it), it - 1) }
        // Nothing changed: shown again, nothing is drawn.
        viewModel.show(1..8)
        advance(2_000)
        assertEquals(8, draws.size)
    }

    @Test
    fun oneAtATime() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..8)
        assertEquals(listOf(f(1)), drawn)
        repository.releaseThumbnail(0)
        assertEquals(listOf(f(1), f(2)), drawn)
        repository.releaseThumbnails()
        assertEquals(8, draws.size)
        assertEquals(1, repository.maxActiveThumbnails)
    }

    @Test
    fun cancelled_nextWaitsForItToEnd() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..8)
        viewModel.show(21..28)
        advance(1_000)
        assertEquals("the one cancelled still runs", listOf(f(1)), drawn)
        repository.releaseThumbnail(0)
        assertEquals(listOf(f(1), f(21)), drawn)
        repository.releaseThumbnails()
        assertEquals(1, repository.maxActiveThumbnails)
    }

    @Test
    fun scrolledTwice_stillOneAtATime() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..8)
        viewModel.show(21..28)
        viewModel.show(31..38)
        assertEquals(listOf(f(1)), drawn)
        repository.releaseThumbnail(0)
        assertEquals("only what shows now", listOf(f(1), f(31)), drawn)
        repository.releaseThumbnails()
        assertEquals((31..38).map { f(it) }, drawn.drop(1))
        assertEquals(1, repository.maxActiveThumbnails)
    }

    /** The project opened again while a drawing cannot be stopped: the one of the new opening waits for it too. */
    @Test
    fun openedAgainWhileDrawing_stillOneAtATime() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..8)
        // The drawing of this strip waits for the one cancelled; the opening cancels that wait as well.
        viewModel.show(21..28)
        viewModel.open()
        viewModel.show(1..8)
        assertEquals(listOf(f(1)), drawn)
        assertTrue(viewModel.thumbnails.value.isEmpty())
        repository.releaseThumbnail(0)
        assertTrue("the drawing of the opening before is dropped", viewModel.thumbnails.value.isEmpty())
        repository.releaseThumbnails()
        assertEquals((1..8).map { f(it) }, drawn.drop(1))
        assertEquals(1, repository.maxActiveThumbnails)
        viewModel.assertShowsDrawing(f(1), 1)
    }

    @Test
    fun scrolledAway_drawingCancelled() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(11..18)
        assertEquals(listOf(f(11)), drawn)
        viewModel.show(21..28)
        repository.releaseThumbnails()
        assertNull("frame 11 left the strip", viewModel.image(f(11)))
        assertEquals((21..28).map { f(it) }.toSet(), viewModel.thumbnails.value.keys)
    }

    @Test
    fun keepsAtMost40() = runTest {
        val viewModel = newViewModel()
        for (first in 1..41 step 8) viewModel.show(first..first + 7)
        assertEquals(48, draws.size)
        assertEquals(40, viewModel.thumbnails.value.size)
        assertNull(viewModel.image(f(1)))
        assertNotNull(viewModel.image(f(9)))
        assertNotNull(viewModel.image(f(48)))
        // Frame 9 is seen again, so frame 10 is now the one not seen for longest.
        viewModel.show(9..9)
        assertEquals("still kept, not drawn again", 48, draws.size)
        viewModel.show(1..1)
        assertEquals(f(1), drawn.last())
        assertEquals(49, draws.size)
        assertEquals(40, viewModel.thumbnails.value.size)
        assertNotNull(viewModel.image(f(9)))
        assertNull(viewModel.image(f(10)))
    }

    @Test
    fun shownNeverDropped() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..45)
        advance(2_000)
        assertEquals(45, draws.size)
        assertEquals((1..45).map { f(it) }.toSet(), viewModel.thumbnails.value.keys)
        // Fewer shown again: the images over the limit go.
        viewModel.show(1..8)
        assertEquals(45, draws.size)
        assertEquals(40, viewModel.thumbnails.value.size)
        assertTrue(viewModel.thumbnails.value.keys.containsAll((1..8).map { f(it) }))
    }

    @Test
    fun stroke_redrawsAfterSettle() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..8)
        viewModel.stroke()
        advance(200)
        viewModel.stroke()
        advance(299)
        assertEquals("still drawing", 8, draws.size)
        viewModel.assertShowsDrawing(f(1), 0)
        // The strip reports again while the frame settles: still not drawn.
        viewModel.show(1..8)
        assertEquals(8, draws.size)
        advance(2)
        assertEquals(9, draws.size)
        assertEquals(f(1), draws.last().frameId)
        assertTrue(draws.last().inMemory)
        viewModel.assertShowsDrawing(f(1), 8)
        advance(2_000)
        assertEquals("once for both strokes", 9, draws.size)
        assertTrue("nothing was written", repository.saves.isEmpty())
    }

    /** Ways to change the pixels of the open frame: [prepare] draws what [edit] needs and chooses the tool. */
    private class Edit(
        val name: String,
        val prepare: EditorViewModel.() -> Unit = {},
        val edit: EditorViewModel.() -> Unit,
    )

    private fun square(from: Float, to: Float) =
        listOf(PointF(from, from), PointF(to, from), PointF(to, to), PointF(from, to))

    private val select: EditorViewModel.() -> Unit = {
        stroke()
        onToolClick(EditorTool.SELECT)
        onLasso(f(1), square(50f, 400f))
        assertNotNull("lifted", ready().selection)
    }

    private val edits = listOf(
        Edit("stroke") { stroke() },
        Edit("eraser", {
            stroke()
            onToolClick(EditorTool.ERASER)
        }) { stroke() },
        Edit("eraser on all layers", {
            stroke()
            onLayerSelect(l(1))
            stroke()
            onToolClick(EditorTool.ERASER)
            onEraseAllChange(true)
        }) { stroke() },
        Edit("stroke with its mirror", { onSymmetryToggle(true) }) { stroke() },
        Edit("fill", { onToolClick(EditorTool.FILL) }) { onFill(f(1), 500f, 500f) },
        Edit("shape", { onToolClick(EditorTool.SHAPE) }) {
            onShape(f(1), ShapeDrag(PointF(200f, 200f), PointF(400f, 400f)))
        },
        Edit("text", {
            onToolClick(EditorTool.TEXT)
            onTextChange("Hi")
        }) { onTextDone(FakeTextRasterizer()) },
        Edit("selection dragged", select) {
            onSelectionDrag(f(1), SelectionGrip.INSIDE, PointF(200f, 200f), PointF(600f, 200f))
        },
        Edit("selection flipped", select) { onSelectionFlip() },
        Edit("selection copied", select) { onSelectionCopy() },
        Edit("selection deleted", select) { onSelectionDelete() },
    )

    @Test
    fun everyEdit_redrawsTheOpenFrame() = runTest {
        for (case in edits) {
            repository = FakeEditorRepository(sampleProject(layerCount = 2))
            val viewModel = newViewModel()
            viewModel.show(1..3)
            case.prepare(viewModel)
            advance(SETTLED)
            var before = draws.size
            val revision = viewModel.ready().revision

            case.edit(viewModel)
            runCurrent()
            assertTrue("${case.name}: control, it changed the frame", viewModel.ready().revision > revision)
            advance(299)
            assertEquals("${case.name}: not yet", before, draws.size)

            // The edit itself, then its undo, then its redo.
            val changes = listOf<Pair<String, () -> Unit>>(
                "done" to {},
                "undone" to { viewModel.onUndoClick() },
                "redone" to { viewModel.onRedoClick() },
            )
            for ((what, change) in changes) {
                change()
                advance(SETTLED)
                assertEquals("${case.name} $what: drawn once", before + 1, draws.size)
                assertEquals("${case.name} $what", f(1), draws.last().frameId)
                assertTrue("${case.name} $what: from memory", draws.last().inMemory)
                before = draws.size
            }
        }
    }

    @Test
    fun leftWithStrokes_waitsForPacking() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..8)
        repository.holdPack()
        viewModel.stroke()
        viewModel.onFrameClick(3)
        advance(SETTLED)
        assertEquals("frame 1 is still being packed", 8, draws.size)
        repository.releasePack()
        assertEquals(9, draws.size)
        assertEquals(
            FakeEditorRepository.ThumbnailDraw(f(1), listOf(l(1)), edited = setOf(l(1)), inMemory = false),
            draws.last(),
        )
    }

    /** Left failing, the timer would try again for ever. */
    private inline fun whilePackFails(block: () -> Unit) {
        repository.packFails = true
        try {
            block()
        } finally {
            repository.packFails = false
        }
    }

    @Test
    fun unpackedFrame_drawnFromMemory() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..8)
        whilePackFails {
            viewModel.stroke()
            viewModel.onFrameClick(3)
            advance(SETTLED)
            assertEquals(9, draws.size)
            assertEquals(f(1), draws.last().frameId)
            assertTrue(draws.last().inMemory)
            assertTrue(draws.last().edited.isEmpty())
        }
    }

    /**
     * Frame 1 is packed again by a round of the autosave, and opened again meanwhile. Where its strokes are is only
     * known once that packing ended: looked up before, they would be nowhere.
     */
    @Test
    fun reopenedWhilePacking_drawnFromMemory() = runTest {
        val viewModel = newViewModel()
        whilePackFails {
            viewModel.stroke()
            viewModel.onFrameClick(3)
            repository.holdPack()
            advance(EditorViewModel.AUTOSAVE_DELAY_MILLIS)
            viewModel.show(1..1)
            assertTrue("waits for the packing", draws.isEmpty())
            viewModel.onFrameClick(0)
            assertNull("opening frame 1 waits too", viewModel.ready().frame)
            repository.releasePack()
            assertEquals(f(1), viewModel.ready().frame?.frameId)
            assertEquals(listOf(f(1)), drawn)
            assertTrue("with its strokes", draws.single().inMemory)
        }
    }

    @Test
    fun undoRedo_redraw() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..8)
        viewModel.stroke()
        advance(SETTLED)
        assertEquals(9, draws.size)
        viewModel.onUndoClick()
        advance(SETTLED)
        assertEquals(10, draws.size)
        viewModel.onRedoClick()
        advance(SETTLED)
        assertEquals(11, draws.size)
        assertEquals(listOf(f(1), f(1), f(1)), drawn.takeLast(3))

        // The step of frame 1 undone from frame 4: frame 1 opens, and is the one drawn.
        viewModel.onFrameClick(3)
        advance(SETTLED)
        assertEquals("choosing a frame draws nothing", 11, draws.size)
        viewModel.onUndoClick()
        advance(SETTLED)
        assertEquals(0, viewModel.ready().frameIndex)
        assertEquals(12, draws.size)
        assertEquals(f(1), draws.last().frameId)
    }

    @Test
    fun layerHidden_redrawsShown_withoutIt() = runTest {
        repository.project = sampleProject(layerCount = 3)
        val viewModel = newViewModel()
        viewModel.show(1..8)
        viewModel.show(9..16)
        viewModel.onLayerVisibilityToggle(l(2))
        assertEquals("at once, only the ones shown", (9..16).map { f(it) }, drawn.drop(16))
        draws.drop(16).forEach { assertEquals(listOf(l(1), l(3)), it.visible) }
        // The others when they show again.
        viewModel.show(1..8)
        assertEquals((1..8).map { f(it) }, drawn.drop(24))
        draws.drop(24).forEach { assertEquals(listOf(l(1), l(3)), it.visible) }
    }

    @Test
    fun layerOrder_redraws() = runTest {
        repository.project = sampleProject(layerCount = 2)
        val viewModel = newViewModel()
        viewModel.show(1..4)
        viewModel.onLayerMove(l(2), 0)
        assertEquals(8, draws.size)
        draws.take(4).forEach { assertEquals(listOf(l(1), l(2)), it.visible) }
        draws.drop(4).forEach { assertEquals(listOf(l(2), l(1)), it.visible) }
    }

    @Test
    fun hiddenLayerMoved_drawsNothing() = runTest {
        // "Sketch", the second of four, is hidden.
        repository.project = sampleLayersProject()
        val viewModel = newViewModel()
        viewModel.show(1..4)
        viewModel.onLayerMove(l(2), 3)
        advance(SETTLED)
        assertEquals("control: it moved", l(2), viewModel.ready().project.layers.last().id)
        assertEquals(4, draws.size)
        // Control: the same layer shown changes the drawings.
        viewModel.onLayerVisibilityToggle(l(2))
        assertEquals(8, draws.size)
    }

    @Test
    fun layerAdded_undone_redone_redrawsShown() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..3)
        viewModel.onLayerAdd("Layer 2")
        val added = viewModel.ready().project.layers.last().id
        val one = listOf(l(1))
        val two = listOf(l(1), added)
        assertEquals(List(3) { two }, draws.drop(3).map { it.visible })

        viewModel.stroke()
        advance(SETTLED)
        assertEquals(7, draws.size)
        viewModel.onUndoClick()
        advance(SETTLED)
        assertEquals("the stroke undone", 8, draws.size)
        viewModel.onUndoClick()
        assertEquals("the layer undone: every frame shown", 11, draws.size)
        assertEquals(List(3) { one }, draws.takeLast(3).map { it.visible })
        viewModel.onRedoClick()
        assertEquals(14, draws.size)
        assertEquals(List(3) { two }, draws.takeLast(3).map { it.visible })
        viewModel.onRedoClick()
        advance(SETTLED)
        assertEquals("the stroke redone", 15, draws.size)
        assertEquals(f(1), draws.last().frameId)
        assertEquals(two, draws.last().visible)
    }

    @Test
    fun frameAdded_drawsOnlyTheNew() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..4)
        viewModel.onAddFrame()
        val ids = viewModel.ids().take(5)
        assertFalse("a new one", ids[1] in (1..48).map { f(it) })
        viewModel.onFramesShown(ids)
        advance(SETTLED)
        assertEquals(listOf(ids[1]), drawn.drop(4))
    }

    /** Frames 1 and 2 with strokes not saved on both layers, frame 2 open. */
    private fun TestScope.twoDrawnFrames(): EditorViewModel {
        repository.project = sampleProject(layerCount = 2)
        val viewModel = newViewModel()
        listOf(0, 1).forEach { frame ->
            viewModel.onFrameClick(frame)
            listOf(1, 2).forEach {
                viewModel.onLayerSelect(l(it))
                viewModel.stroke()
            }
        }
        viewModel.show(1..4)
        advance(SETTLED)
        assertEquals(4, draws.size)
        viewModel.onFrameLongPress(0)
        viewModel.onFrameRangeSelect(0, 1)
        return viewModel
    }

    /** [copies], the first of them open, were drawn, and nothing else. */
    private fun TestScope.assertCopiesDrawn(viewModel: EditorViewModel, copies: List<FrameId>) {
        assertEquals("control: the first copy is open", copies[0], viewModel.ready().frame?.frameId)
        viewModel.onFramesShown(viewModel.ids().take(6))
        advance(SETTLED)
        assertEquals("only the copies", copies, drawn.drop(4))
        val second = draws.last()
        assertEquals(setOf(l(1), l(2)), second.edited)
        assertFalse(second.inMemory)
    }

    @Test
    fun framesPasted_drawnFromEdited() = runTest {
        val viewModel = twoDrawnFrames()
        viewModel.onFramesCopy()
        viewModel.onFramesPaste()
        assertCopiesDrawn(viewModel, viewModel.ids().subList(2, 4))
    }

    @Test
    fun framesDuplicated_unsavedStrokes_drawnFromEdited() = runTest {
        val viewModel = twoDrawnFrames()
        viewModel.onFramesDuplicate()
        assertCopiesDrawn(viewModel, viewModel.ids().subList(2, 4))
    }

    @Test
    fun deletedThenUndone_keepsItsImage() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..4)
        val image = viewModel.image(f(2))
        viewModel.onFrameLongPress(1)
        viewModel.onFramesDelete()
        assertFalse("control: deleted", f(2) in viewModel.ids())
        viewModel.onFramesShown(viewModel.ids().take(4))
        assertEquals(listOf(f(5)), drawn.drop(4))
        viewModel.onUndoClick()
        runCurrent()
        assertTrue("control: back", f(2) in viewModel.ids())
        viewModel.onFramesShown(viewModel.ids().take(4))
        advance(SETTLED)
        assertEquals(5, draws.size)
        assertSame(image, viewModel.image(f(2)))
    }

    @Test
    fun changedWhileDrawing_drawnAgain() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..1)
        viewModel.stroke()
        repository.releaseThumbnails()
        viewModel.assertShowsDrawing(f(1), 0)
        advance(299)
        assertEquals(1, draws.size)
        advance(2)
        assertEquals(2, draws.size)
        viewModel.assertShowsDrawing(f(1), 1)
    }

    @Test
    fun changedWhileDrawing_heldPastSettle_drawnAgain() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..1)
        viewModel.stroke()
        advance(1_000)
        assertEquals(1, draws.size)
        repository.releaseThumbnails()
        assertEquals("the hand rested long ago", 2, draws.size)
        viewModel.assertShowsDrawing(f(1), 1)
        advance(2_000)
        assertEquals(2, draws.size)
    }

    @Test
    fun allChangedWhileDrawing_drawnAgain() = runTest {
        repository.project = sampleProject(layerCount = 2)
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..1)
        viewModel.onLayerVisibilityToggle(l(2))
        repository.releaseThumbnails()
        assertEquals(listOf(listOf(l(1), l(2)), listOf(l(1))), draws.map { it.visible })
        viewModel.assertShowsDrawing(f(1), 1)
    }

    @Test
    fun redrawCancelled_shownAgain_isNew() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..1)
        repository.holdThumbnails()
        viewModel.stroke()
        advance(SETTLED)
        assertEquals("being drawn again", 2, draws.size)
        viewModel.show(21..21)
        repository.releaseThumbnails()
        viewModel.assertShowsDrawing(f(1), 0)
        viewModel.show(1..1)
        assertEquals(listOf(f(1), f(1), f(21), f(1)), drawn)
        viewModel.assertShowsDrawing(f(1), 3)
    }

    @Test
    fun redrawFailed_shownAgain_isNew() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..1)
        repository.thumbnailFails = IOException("unreadable cell")
        viewModel.stroke()
        advance(SETTLED)
        assertEquals(2, draws.size)
        viewModel.assertShowsDrawing(f(1), 0)
        repository.thumbnailFails = null
        advance(2_000)
        assertEquals("not tried again by itself", 2, draws.size)
        viewModel.show(21..21)
        viewModel.show(1..1)
        assertEquals(4, draws.size)
        viewModel.assertShowsDrawing(f(1), 3)
    }

    private fun TestScope.failsThenDrawnWhenShownAgain(error: Throwable) {
        repository.thumbnailFails = error
        val viewModel = newViewModel()
        viewModel.show(1..3)
        viewModel.show(1..3)
        advance(2_000)
        assertEquals("each frame once", listOf(f(1), f(2), f(3)), drawn)
        assertTrue(viewModel.thumbnails.value.isEmpty())
        assertEquals(List(3) { "Thumbnails: not drawn ${error.javaClass.simpleName}" }, warnings())
        assertNotNull("the drawing goes on", viewModel.ready().frame)

        repository.thumbnailFails = null
        viewModel.show(4..4)
        viewModel.show(1..3)
        assertEquals((1..4).map { f(it) }.toSet(), viewModel.thumbnails.value.keys)
    }

    @Test
    fun ioError_logged_othersGoOn() = runTest { failsThenDrawnWhenShownAgain(IOException("/secret/path")) }

    @Test
    fun outOfMemory_logged_othersGoOn() = runTest {
        failsThenDrawnWhenShownAgain(OutOfMemoryError("no memory in this test"))
    }

    @Test
    fun drawReturnsNull_notTriedAgain() = runTest {
        val asked = mutableListOf<FrameId>()
        var answer: Bitmap? = null
        val thumbnails = EditorThumbnails(backgroundScope, logger) {
            asked += it
            answer
        }
        thumbnails.show(listOf(f(1), f(2)))
        runCurrent()
        thumbnails.show(listOf(f(1), f(2)))
        advance(2_000)
        assertEquals(listOf(f(1), f(2)), asked)
        assertTrue(logger.entries.isEmpty())
        // Control: with an image to give, a change draws it.
        answer = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        thumbnails.changed(f(1))
        advance(SETTLED)
        assertEquals(setOf(f(1)), thumbnails.images.value.keys)
    }

    private fun TestScope.openFailsThenOpens(error: Throwable) {
        repository.thumbnailOpenFails = error
        val viewModel = newViewModel()
        viewModel.show(1..1)
        advance(2_000)
        assertEquals(1, repository.thumbnailOpens)
        assertTrue(viewModel.thumbnails.value.isEmpty())
        assertEquals(listOf("Thumbnails: not drawn ${error.javaClass.simpleName}"), warnings())
        assertNotNull(viewModel.ready().frame)

        repository.thumbnailOpenFails = null
        viewModel.show(2..2)
        viewModel.show(1..1)
        assertEquals("opened once more, then kept", 2, repository.thumbnailOpens)
        assertEquals(setOf(f(1), f(2)), viewModel.thumbnails.value.keys)
    }

    @Test
    fun openFails_logged_openedAgainWhenShownAgain() = runTest { openFailsThenOpens(IOException("/secret/path")) }

    @Test
    fun openOutOfMemory_logged_openedAgainWhenShownAgain() = runTest {
        openFailsThenOpens(OutOfMemoryError("no memory in this test"))
    }

    @Test
    fun playing_startsNoDrawing_thenGoesOn() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..4)
        viewModel.onPlayClick()
        try {
            assertNotNull("control: it plays", viewModel.ready().playback)
            viewModel.show(5..8)
            advance(500)
            assertEquals(4, draws.size)
        } finally {
            viewModel.onPlayStop()
        }
        assertEquals((5..8).map { f(it) }, drawn.drop(4))
    }

    @Test
    fun playingEndsByItself_goesOn() = runTest {
        repository.project = sampleProject(frameCount = 8)
        val viewModel = newViewModel()
        viewModel.onLoopToggle()
        viewModel.onPlayClick()
        viewModel.show(1..4)
        advance(300)
        assertNotNull("control: still playing", viewModel.ready().playback)
        assertTrue(draws.isEmpty())
        advance(2_000)
        assertNull("control: ended", viewModel.ready().playback)
        assertEquals((1..4).map { f(it) }, drawn)
    }

    @Test
    fun playingFails_goesOn() = runTest {
        repository.holdPlaybackOpen()
        repository.playbackFails = IOException("unreadable")
        val viewModel = newViewModel()
        viewModel.onPlayClick()
        viewModel.show(1..4)
        assertNotNull("control: it is about to play", viewModel.ready().playback)
        assertTrue(draws.isEmpty())
        repository.releasePlaybackOpen(0)
        assertNull("control: it failed", viewModel.ready().playback)
        assertEquals((1..4).map { f(it) }, drawn)
    }

    @Test
    fun playStarted_whileDrawing_finishesThatOne() = runTest {
        repository.holdThumbnails()
        val viewModel = newViewModel()
        viewModel.show(1..4)
        viewModel.onPlayClick()
        try {
            repository.releaseThumbnails()
            advance(200)
            assertEquals(listOf(f(1)), drawn)
            viewModel.assertShowsDrawing(f(1), 0)
        } finally {
            viewModel.onPlayStop()
        }
        assertEquals((1..4).map { f(it) }, drawn)
    }

    @Test
    fun openAgain_dropsImages() = runTest {
        val viewModel = newViewModel()
        viewModel.show(1..4)
        assertEquals(4, viewModel.thumbnails.value.size)
        viewModel.open()
        assertTrue(viewModel.thumbnails.value.isEmpty())
        viewModel.show(1..4)
        assertEquals(2, repository.thumbnailOpens)
        assertEquals(8, draws.size)
        assertEquals(4, viewModel.thumbnails.value.size)
    }

    @Test
    fun clear_dropsPauseAndSettle() = runTest {
        val asked = mutableListOf<FrameId>()
        val thumbnails = EditorThumbnails(backgroundScope, logger) {
            asked += it
            Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        }
        thumbnails.show(listOf(f(1)))
        runCurrent()
        thumbnails.changed(f(1))
        advance(100)
        thumbnails.pause(true)
        thumbnails.clear()
        assertTrue(thumbnails.images.value.isEmpty())
        thumbnails.show(listOf(f(1)))
        runCurrent()
        assertEquals("at once: neither paused nor settling", listOf(f(1), f(1)), asked)
        advance(2_000)
        assertEquals("the delay before draws nothing more", 2, asked.size)
    }

    private companion object {
        /** A little more than the time a frame has to rest. */
        const val SETTLED = EditorThumbnails.SETTLE_MILLIS + 1

        fun f(n: Int): FrameId = sampleFrameId(n)

        fun l(n: Int): LayerId = sampleLayerId(n)
    }
}
