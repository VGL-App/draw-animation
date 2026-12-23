package com.vgl.draw.animation.feature.editor

import android.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.feature.editor.drawing.BrushSpec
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The "Eraser" and "Color" sheets, the menu of "more" and the eyedropper in [EditorViewModel] (plan T-060, section 4;
 * spec editor, KB-2, criteria 8 to 10). A repository in memory; the canvas is 1080 x 1920. NATIVE graphics: strokes
 * are drawn into real bitmaps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorEraserColorTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val pencil = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))
    private val ink = pencil.argb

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

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** From (100, 100) to (300, 300) through (200, 200), with [brush]. */
    private fun line(brush: BrushSpec) = Stroke(brush, listOf(point(100f, 100f), point(200f, 200f), point(300f, 300f)))

    /** Pixel ([x], [y]) of layer [layer] (from 0, bottom) of frame 1. */
    private fun pixel(x: Int, y: Int, layer: Int = 0): Int =
        repository.contentOf(0).layers[layer].bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    private fun infos(): List<String> = logger.entries.filter { it.level == LogLevel.INFO }.map { it.message }

    private fun hex(color: Int) = Integer.toHexString(color)

    @Test
    fun sheetOpen_fromOptionsAndMore_eyedropperOff() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onSheetOpen(EditorSheet.COLOR)
        assertEquals(EditorSheet.COLOR, viewModel.ready().sheet)
        assertTrue("Sheet: COLOR" in infos())
        viewModel.onSheetOpen(EditorSheet.MORE)
        assertEquals(EditorSheet.MORE, viewModel.ready().sheet)

        viewModel.onEyedropperClick()
        assertNull("the menu closes", viewModel.ready().sheet)
        assertTrue(viewModel.ready().eyedropper)
        assertNull("no stroke while picking", viewModel.ready().strokeSpec())
        assertTrue("Eyedropper: on" in infos())
        viewModel.onSheetOpen(EditorSheet.COLOR)
        assertFalse("another sheet turns the eyedropper off", viewModel.ready().eyedropper)
        assertTrue("Eyedropper: off" in infos())
        assertTrue(effects.isEmpty())
    }

    @Test
    fun eraserSettings_changeAndClamp() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: the design's values before any change.
        assertEquals(EraserSettings(24, 0, false), viewModel.ready().eraser)

        viewModel.onEraserSizeChange(40)
        assertEquals(40, viewModel.ready().eraser.sizePx)
        viewModel.onEraserSizeChange(0)
        assertEquals(1, viewModel.ready().eraser.sizePx)
        viewModel.onEraserSizeChange(500)
        assertEquals(100, viewModel.ready().eraser.sizePx)
        viewModel.onSoftnessChange(101)
        assertEquals(100, viewModel.ready().eraser.softnessPercent)
        viewModel.onSoftnessChange(-1)
        assertEquals(0, viewModel.ready().eraser.softnessPercent)
        viewModel.onSoftnessChange(30)
        viewModel.onEraseAllChange(true)
        assertTrue(viewModel.ready().eraser.allLayers)
        assertTrue("Erase all layers: on" in infos())

        viewModel.onToolClick(EditorTool.ERASER)
        assertEquals(EditorBrushDefaults.eraser(100f, softnessPercent = 30), viewModel.ready().strokeSpec())
        // The brush is untouched by the eraser's sliders.
        assertEquals(BrushSettings(), viewModel.ready().brush)
        assertTrue(logger.entries.none { it.message.contains("Softness") || it.message.contains("Size") })
    }

    @Test
    fun colorClick_setsColor_opacityShared() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: no color chosen, the ink of T-019.
        assertNull(viewModel.ready().brush.argb)
        assertEquals(ink, checkNotNull(viewModel.ready().strokeSpec()).argb)

        viewModel.onSheetOpen(EditorSheet.COLOR)
        viewModel.onColorClick(GREEN)
        assertEquals(GREEN, viewModel.ready().brush.argb)
        assertEquals("the sheet stays open", EditorSheet.COLOR, viewModel.ready().sheet)
        assertTrue("Color: chosen" in infos())
        assertTrue("no color in the log", logger.entries.none { it.message.contains("30a46c", ignoreCase = true) })
        viewModel.onOpacityChange(40)
        assertEquals("one opacity for the brush and the color", 40, viewModel.ready().brush.opacityPercent)
        viewModel.onOpacityChange(100)

        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        assertEquals("drawn in green", hex(GREEN), hex(pixel(200, 200)))
    }

    @Test
    fun eraseAll_noMemoryForPatch_clearsHistory() = runTest {
        repository.project = sampleProject(layerCount = 2)
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        viewModel.onToolClick(EditorTool.ERASER)
        viewModel.onEraseAllChange(true)

        // Control: with memory, erasing all layers is one step that can be undone.
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        assertTrue(
            "control: the eraser went over all layers",
            logger.entries.any { it.message == "Erase all: points=3 layers=1" },
        )
        assertTrue("control: undo after erasing all", viewModel.ready().canUndo)
        viewModel.onUndoClick()
        assertEquals("control: the brush stroke is back", ink, pixel(200, 200, layer = 1))

        repository.areaCopyFails = true
        try {
            viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        } finally {
            repository.areaCopyFails = false
        }
        assertEquals("the stroke is still erased", Color.TRANSPARENT, pixel(200, 200, layer = 1))
        assertFalse("no step before it can be undone", viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.message == "Undo: history cleared (no memory)" })
    }

    @Test
    fun eraseAllLayers_oneStepOverBothLayers_savesBoth() = runTest {
        repository.project = sampleProject(layerCount = 2)
        // Ink on the bottom layer, as read from the project.
        val bottom = repository.contentOf(0).layers[0]
        repository.contentOf(0).commit(bottom.layerId, line(pencil))
        bottom.edited = false
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        advanceTimeBy(25_001)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        assertEquals(ink, pixel(200, 200, layer = 0))
        assertEquals(ink, pixel(200, 200, layer = 1))

        // Control: off, the eraser clears the selected (top) layer only.
        viewModel.onToolClick(EditorTool.ERASER)
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        assertEquals(ink, pixel(200, 200, layer = 0))
        assertEquals(Color.TRANSPARENT, pixel(200, 200, layer = 1))
        viewModel.onUndoClick()
        assertEquals(ink, pixel(200, 200, layer = 1))

        viewModel.onEraseAllChange(true)
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        assertEquals("bottom erased", Color.TRANSPARENT, pixel(200, 200, layer = 0))
        assertEquals("top erased", Color.TRANSPARENT, pixel(200, 200, layer = 1))
        assertTrue(logger.entries.any { it.level == LogLevel.DEBUG && it.message == "Erase all: points=3 layers=2" })

        // The next write takes both cells, the bottom one only changed by the eraser.
        advanceTimeBy(25_001)
        assertEquals(
            setOf(sampleLayerId(1), sampleLayerId(2)),
            repository.saves.last()[sampleFrameId(1)].orEmpty().keys,
        )
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)

        viewModel.onUndoClick()
        assertEquals("one undo: bottom back", ink, pixel(200, 200, layer = 0))
        assertEquals("one undo: top back", ink, pixel(200, 200, layer = 1))
        // The erasing was one step: the next undo takes back the brush stroke before it, the bottom ink stays.
        viewModel.onUndoClick()
        assertEquals("second undo: the brush stroke", Color.TRANSPARENT, pixel(200, 200, layer = 1))
        assertEquals("second undo: the bottom ink was never a step", ink, pixel(200, 200, layer = 0))
        assertFalse(viewModel.ready().canUndo)
    }

    @Test
    fun eyedropper_picksColorThenLeavesMode() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onColorClick(RED)
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        viewModel.onColorClick(GREEN)

        viewModel.onSheetOpen(EditorSheet.MORE)
        viewModel.onEyedropperClick()
        val undoBefore = viewModel.ready().canUndo
        // A stroke while picking is dropped.
        viewModel.onStroke(sampleFrameId(1), line(pencil.copy(argb = GREEN)))
        assertEquals(hex(RED), hex(pixel(200, 200)))
        assertEquals(undoBefore, viewModel.ready().canUndo)
        // Outside the canvas: still picking, the color does not change.
        viewModel.onColorPick(sampleFrameId(1), 1500f, 5000f)
        assertTrue(viewModel.ready().eyedropper)
        assertEquals(GREEN, viewModel.ready().brush.argb)
        // Another frame than the open one: nothing.
        viewModel.onColorPick(sampleFrameId(2), 200f, 200f)
        assertTrue(viewModel.ready().eyedropper)
        assertEquals(GREEN, viewModel.ready().brush.argb)

        viewModel.onColorPick(sampleFrameId(1), 200f, 200f)
        assertEquals("picked the red stroke", hex(RED), hex(checkNotNull(viewModel.ready().brush.argb)))
        assertFalse("picking ends", viewModel.ready().eyedropper)
        assertTrue("Color: picked" in infos())
        assertTrue("no color in the log", logger.entries.none { it.message.contains("e5484d", ignoreCase = true) })

        // The background where nothing is drawn.
        viewModel.onEyedropperClick()
        viewModel.onColorPick(sampleFrameId(1), 900f, 1800f)
        assertEquals(hex(Color.WHITE), hex(checkNotNull(viewModel.ready().brush.argb)))

        // Another tool, and the cancel ("more" again, Back), turn it off without picking.
        viewModel.onEyedropperClick()
        viewModel.onToolClick(EditorTool.ERASER)
        assertFalse(viewModel.ready().eyedropper)
        viewModel.onEyedropperClick()
        viewModel.onEyedropperCancel()
        assertFalse(viewModel.ready().eyedropper)
        viewModel.onColorPick(sampleFrameId(1), 200f, 200f)
        assertEquals("not picking: nothing", hex(Color.WHITE), hex(checkNotNull(viewModel.ready().brush.argb)))
    }

    @Test
    fun newViewModel_sameSavedState_keepsEraserAndColor() = runTest {
        val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val (first, _) = newViewModel(savedState)
        first.onColorClick(RED)
        first.onToolClick(EditorTool.ERASER)
        first.onEraserSizeChange(42)
        first.onSoftnessChange(30)
        first.onEraseAllChange(true)
        first.onToolAgain(EditorTool.ERASER)
        assertEquals(EditorSheet.ERASER, first.ready().sheet)

        val (second, _) = newViewModel(savedState)
        assertEquals(RED, second.ready().brush.argb)
        assertEquals(EraserSettings(42, 30, true), second.ready().eraser)
        assertEquals(EditorSheet.ERASER, second.ready().sheet)

        // The eyedropper is not kept: a new view model does not pick.
        second.onEyedropperClick()
        val (third, _) = newViewModel(savedState)
        assertFalse(third.ready().eyedropper)

        // Control: a color not opaque and a size out of range are the defaults.
        val odd = SavedStateHandle(
            mapOf(
                "projectId" to SAMPLE_PROJECT_ID.value,
                "color" to 0x00E5484D,
                "eraserSize" to 500,
                "softness" to 101,
            ),
        )
        val (fourth, _) = newViewModel(odd)
        assertNull(fourth.ready().brush.argb)
        assertEquals(EraserSettings(), fourth.ready().eraser)
    }

    private companion object {
        const val RED = 0xFFE5484D.toInt()
        const val GREEN = 0xFF30A46C.toInt()
    }
}
