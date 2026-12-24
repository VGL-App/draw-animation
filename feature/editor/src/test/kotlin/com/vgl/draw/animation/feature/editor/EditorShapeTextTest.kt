package com.vgl.draw.animation.feature.editor

import android.graphics.Color
import android.graphics.PointF
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.ShapeKind
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.TextFont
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The shape and text tools in [EditorViewModel] (plan T-025, section 4; spec editor, KB-5). A repository in memory;
 * the canvas is 1080 x 1920, so 1 pt is 1080 / 288 = 3.75 px. NATIVE graphics: shapes and texts are drawn into real
 * bitmaps; texts with [FakeTextRasterizer], a solid block.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorShapeTextTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val rasterizer = FakeTextRasterizer()

    private fun TestScope.newViewModel(
        savedState: SavedStateHandle = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value)),
    ): Pair<EditorViewModel, List<EditorEffect>> {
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

    private fun drag(ax: Float, ay: Float, bx: Float, by: Float) = ShapeDrag(PointF(ax, ay), PointF(bx, by))

    /** Pixel ([x], [y]) of the top layer of frame 1. */
    private fun pixel(x: Int, y: Int): Int =
        repository.contentOf(0).layers.last().bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    private fun infos(): List<String> = logger.entries.filter { it.level == LogLevel.INFO }.map { it.message }

    private fun hex(color: Int) = Integer.toHexString(color)

    @Test
    fun toolAgain_shape_opensShapeSheet_cameraOpensItsOwn() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onToolClick(EditorTool.SHAPE)
        assertNull("control: choosing the shape tool opens nothing", viewModel.ready().sheet)
        viewModel.onToolAgain(EditorTool.SHAPE)
        assertEquals(EditorSheet.SHAPE, viewModel.ready().sheet)
        assertTrue(effects.isEmpty())
        // The selection tool has its own answer since T-062 (EditorSelectionTest), the camera its sheet since T-037.
        viewModel.onToolClick(EditorTool.CAMERA)
        assertNull("control: choosing the camera opens nothing", viewModel.ready().sheet)
        viewModel.onToolAgain(EditorTool.CAMERA)
        assertEquals(EditorSheet.CAMERA, viewModel.ready().sheet)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun toolClick_text_opensTextSheetWithEmptyDraft_againKeepsIt() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        assertEquals(EditorSheet.TEXT, viewModel.ready().sheet)
        assertEquals(TextDraft("", 540f, 384f), viewModel.ready().draft)
        viewModel.onTextChange("Hi")
        viewModel.onToolAgain(EditorTool.TEXT)
        assertEquals("tapped again: the same text", "Hi", viewModel.ready().draft?.text)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun shapeSettings_defaultsChangeClampAndLog() = runTest {
        val (viewModel, _) = newViewModel()
        assertEquals(ShapeSettings(ShapeKind.RECTANGLE, 6, filled = false), viewModel.ready().shape)
        viewModel.onShapeKindChange(ShapeKind.ELLIPSE)
        viewModel.onShapeFilledChange(true)
        viewModel.onShapeStrokeChange(0)
        assertEquals(1, viewModel.ready().shape.strokePx)
        viewModel.onShapeStrokeChange(99)
        assertEquals(48, viewModel.ready().shape.strokePx)
        assertEquals(ShapeSettings(ShapeKind.ELLIPSE, 48, filled = true), viewModel.ready().shape)
        assertTrue("Shape kind: ELLIPSE" in infos())
        assertTrue("Fill shape: on" in infos())
        assertTrue("the slider is not logged", logger.entries.none { it.message.contains("Stroke") })
    }

    @Test
    fun textSettings_defaultsChangeClampAndLog() = runTest {
        val (viewModel, _) = newViewModel()
        assertEquals(TextSettings(TextFont.SPACE_GROTESK, 44, colorIndex = 0), viewModel.ready().text)
        viewModel.onTextFontChange(TextFont.MARKER)
        viewModel.onTextSizeChange(5)
        assertEquals(12, viewModel.ready().text.sizePt)
        viewModel.onTextSizeChange(500)
        assertEquals(120, viewModel.ready().text.sizePt)
        viewModel.onTextColorChange(4)
        viewModel.onTextColorChange(9)
        assertEquals(TextSettings(TextFont.MARKER, 120, colorIndex = 4), viewModel.ready().text)
        assertTrue("Text font: MARKER" in infos())
    }

    @Test
    fun shape_dragDrawsOneStep_undoRedo_firstStroke_saved() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.SHAPE)
        viewModel.onShapeFilledChange(true)
        assertEquals("control: nothing yet", Color.TRANSPARENT, pixel(300, 300))
        viewModel.onShape(sampleFrameId(1), drag(200f, 200f, 400f, 400f))
        val ink = viewModel.ready().fillColor()
        assertEquals("inside, in the color chosen", hex(ink), hex(pixel(300, 300)))
        assertEquals("outside", Color.TRANSPARENT, pixel(500, 500))
        assertTrue(viewModel.ready().canUndo)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertTrue(logger.entries.any { it.level == LogLevel.DEBUG && it.message == "Shape: RECTANGLE" })
        runCurrent()
        assertTrue("a shape counts as the first stroke", repository.firstStrokeDrawn)

        viewModel.onUndoClick()
        runCurrent()
        assertEquals("one undo takes it back", Color.TRANSPARENT, pixel(300, 300))
        viewModel.onRedoClick()
        runCurrent()
        assertEquals(hex(ink), hex(pixel(300, 300)))
        advanceTimeBy(25_001)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun shape_dropped_otherToolFramePickingOrTooShort() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onShape(sampleFrameId(1), drag(200f, 200f, 400f, 400f))
        viewModel.onToolClick(EditorTool.SHAPE)
        viewModel.onShape(sampleFrameId(2), drag(200f, 200f, 400f, 400f))
        viewModel.onShape(sampleFrameId(1), drag(200f, 200f, 201f, 201f))
        viewModel.onEyedropperClick()
        viewModel.onShape(sampleFrameId(1), drag(200f, 200f, 400f, 400f))
        assertFalse(viewModel.ready().canUndo)
        assertEquals(Color.TRANSPARENT, pixel(200, 300))
        viewModel.onEyedropperCancel()
        viewModel.onShape(sampleFrameId(1), drag(200f, 200f, 400f, 400f))
        assertTrue("control: the same drag with the shape tool draws", viewModel.ready().canUndo)
    }

    @Test
    fun shape_whileUndoRuns_waitsForIt() = runTest {
        val (viewModel, _) = newViewModel()
        val pencil = checkNotNull(viewModel.ready().strokeSpec())
        viewModel.onStroke(
            sampleFrameId(1),
            Stroke(pencil, listOf(StrokePoint(200f, 300f, 1f), StrokePoint(400f, 300f, 1f))),
        )
        viewModel.onStroke(
            sampleFrameId(1),
            Stroke(pencil, listOf(StrokePoint(200f, 700f, 1f), StrokePoint(400f, 700f, 1f))),
        )
        runCurrent()
        viewModel.onToolClick(EditorTool.SHAPE)
        repository.holdPatch()
        // The second stroke is packed: undoing it unpacks, and waits.
        viewModel.onUndoClick()
        viewModel.onShape(sampleFrameId(1), drag(150f, 650f, 450f, 750f))
        assertEquals("the shape waits for the undo", Color.TRANSPARENT, pixel(150, 700))
        repository.releasePatch()
        runCurrent()
        assertTrue("then it is drawn", Color.alpha(pixel(150, 700)) > 0)
        assertEquals("inside, the stroke already undone", Color.TRANSPARENT, pixel(300, 700))
        assertTrue("the first stroke stays", Color.alpha(pixel(300, 300)) > 0)
    }

    @Test
    fun shape_noMemoryForUndo_drawsAndClearsHistory() = runTest {
        val (viewModel, _) = newViewModel()
        val pencil = checkNotNull(viewModel.ready().strokeSpec())
        viewModel.onStroke(sampleFrameId(1), Stroke(pencil, listOf(StrokePoint(50f, 50f, 1f))))
        viewModel.onToolClick(EditorTool.SHAPE)
        repository.areaCopyFails = true
        try {
            viewModel.onShape(sampleFrameId(1), drag(200f, 200f, 400f, 400f))
        } finally {
            repository.areaCopyFails = false
        }
        assertTrue("drawn", Color.alpha(pixel(200, 300)) > 0)
        assertFalse("no step before it can be undone", viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.message == "Undo: history cleared (no memory)" })
    }

    @Test
    fun text_typeMoveDone_drawsAtNewPlace_oneStep_closesSheet() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("BOING!")
        viewModel.onTextMove(100f, 200f)
        assertEquals(TextDraft("BOING!", 640f, 584f), viewModel.ready().draft)
        // 44 pt = 165 px high; 6 characters x 0.5 x 165 = 495 px wide, around (640, 584).
        assertEquals("control: nothing drawn before Done", Color.TRANSPARENT, pixel(640, 584))
        viewModel.onTextDone(rasterizer)
        assertEquals(hex(TextPalette.colors[0]), hex(pixel(640, 584)))
        assertEquals("the old place stays empty", Color.TRANSPARENT, pixel(540, 384))
        assertEquals(1, rasterizer.draws)
        assertNull(viewModel.ready().sheet)
        assertNull(viewModel.ready().draft)
        assertTrue(viewModel.ready().canUndo)
        runCurrent()
        assertTrue(repository.firstStrokeDrawn)
        viewModel.onUndoClick()
        runCurrent()
        assertEquals("one undo takes the text back", Color.TRANSPARENT, pixel(640, 584))
    }

    @Test
    fun text_sizeInPt_followsShortSide() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("A")
        assertEquals(165f, checkNotNull(viewModel.ready().textSpec()).sizePx, 0.01f)
        viewModel.onTextSizeChange(88)
        assertEquals(330f, checkNotNull(viewModel.ready().textSpec()).sizePx, 0.01f)
    }

    @Test
    fun text_moveKeptOnCanvas() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextMove(-5_000f, 9_000f)
        assertEquals(TextDraft("", 0f, 1920f), viewModel.ready().draft)
    }

    @Test
    fun text_blankDone_onlyClosesSheet() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("   ")
        assertEquals("control: the sheet is open", "   ", viewModel.ready().draft?.text)
        viewModel.onTextDone(rasterizer)
        assertNull(viewModel.ready().sheet)
        assertFalse("no step", viewModel.ready().canUndo)
        assertEquals(0, rasterizer.draws)
    }

    /** "Done" before the frame is read: nothing can be drawn yet, so the sheet and the text stay, nothing is lost. */
    @Test
    fun text_doneBeforeFrameRead_keepsSheetAndText() = runTest {
        repository.hold(0)
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("Hi")
        assertNull("control: the frame is still being read", viewModel.ready().frame)
        viewModel.onTextDone(rasterizer)
        assertEquals(EditorSheet.TEXT, viewModel.ready().sheet)
        assertEquals("Hi", viewModel.ready().draft?.text)
        repository.release(0)
        runCurrent()
        viewModel.onTextDone(rasterizer)
        assertEquals("drawn once the frame is there", 1, rasterizer.draws)
        assertNull(viewModel.ready().sheet)
    }

    /** A pasted text is cut to 200 characters: the saved state never holds more (plan T-025, question 5). */
    @Test
    fun text_longPaste_cutTo200() = runTest {
        val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val (viewModel, _) = newViewModel(savedState)
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("a".repeat(10_000))
        assertEquals(200, viewModel.ready().draft?.text?.length)
        assertEquals(200, savedState.get<String>("draftText")?.length)
        viewModel.onTextChange("Hi")
        assertEquals("control: a short text stays whole", "Hi", viewModel.ready().draft?.text)
    }

    /**
     * The pixels a shape put back on redo cannot be read any more: the step leaves the redo side, nothing is drawn,
     * and the log says so; the same redo with readable pixels draws it again (plan T-025).
     */
    @Test
    fun redo_patchUnreadable_dropsStep() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.SHAPE)
        viewModel.onShapeFilledChange(true)
        viewModel.onShape(sampleFrameId(1), drag(200f, 200f, 400f, 400f))
        runCurrent()
        viewModel.onUndoClick()
        runCurrent()
        viewModel.onRedoClick()
        runCurrent()
        assertTrue("control: readable, redone", Color.alpha(pixel(300, 300)) > 0)
        viewModel.onUndoClick()
        runCurrent()
        assertTrue(viewModel.ready().canRedo)
        repository.patchesUnreadable = true
        viewModel.onRedoClick()
        runCurrent()
        assertEquals("not drawn again", Color.TRANSPARENT, pixel(300, 300))
        assertFalse("the step left the redo side", viewModel.ready().canRedo)
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message == "Redo: shape dropped" })
    }

    @Test
    fun text_sheetClosedOtherwise_dropsDraft_newOneEmpty() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("Hi")
        viewModel.onSheetDismiss()
        assertNull(viewModel.ready().draft)
        viewModel.onToolAgain(EditorTool.TEXT)
        assertEquals("a new text, empty", "", viewModel.ready().draft?.text)
        viewModel.onTextChange("Hi")
        viewModel.onToolClick(EditorTool.BRUSH)
        assertNull(viewModel.ready().draft)
        assertFalse("nothing drawn", viewModel.ready().canUndo)
        assertEquals(0, rasterizer.draws)
    }

    @Test
    fun log_neverContainsTypedText() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.TEXT)
        viewModel.onTextChange("BOING secret")
        viewModel.onTextMove(10f, 10f)
        viewModel.onTextDone(rasterizer)
        assertTrue(logger.entries.any { it.message == "Text: placed, font=SPACE_GROTESK" })
        assertTrue(logger.entries.none { it.message.contains("BOING") || it.message.contains("secret") })
    }

    @Test
    fun newViewModel_sameSavedState_keepsSettingsAndDraft() = runTest {
        val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val (first, _) = newViewModel(savedState)
        first.onShapeKindChange(ShapeKind.ARROW)
        first.onShapeStrokeChange(12)
        first.onTextFontChange(TextFont.INTER)
        first.onTextSizeChange(60)
        first.onTextColorChange(2)
        first.onToolClick(EditorTool.TEXT)
        first.onTextChange("Hi")
        first.onTextMove(10f, 20f)
        val (second, _) = newViewModel(savedState)
        assertEquals(ShapeSettings(ShapeKind.ARROW, 12, filled = false), second.ready().shape)
        assertEquals(TextSettings(TextFont.INTER, 60, colorIndex = 2), second.ready().text)
        assertEquals(EditorSheet.TEXT, second.ready().sheet)
        assertEquals(TextDraft("Hi", 550f, 404f), second.ready().draft)
        // Control: values out of range come back as the defaults.
        savedState["shapeStroke"] = 500
        savedState["textSize"] = 1
        savedState["textColor"] = 7
        val (third, _) = newViewModel(savedState)
        assertEquals(6, third.ready().shape.strokePx)
        assertEquals(TextSettings(TextFont.INTER, 44, colorIndex = 0), third.ready().text)
        assertNotNull(third.ready().draft)
    }
}
