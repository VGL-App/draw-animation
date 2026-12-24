package com.vgl.draw.animation.feature.editor

import android.graphics.Color
import android.graphics.PointF
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.BrushSpec
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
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
 * The ruler, symmetry and "Replay tour" of the menu of "more" in [EditorViewModel] (plan T-026, section 4;
 * spec editor, KB-5, criteria 5 and 6). A repository in memory; the canvas is 1080 x 1920. NATIVE graphics: strokes
 * are drawn into real bitmaps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorGuidesTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val ink = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE)).argb

    /** A flat ruler in the middle of the canvas: its edges at y = 900 and y = 1020. */
    private val flat = Ruler(540f, 960f, 0f)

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

    private fun EditorViewModel.spec(): BrushSpec = checkNotNull(ready().strokeSpec())

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** Three points above the flat ruler, from x = 100 to 900. */
    private fun above(brush: BrushSpec) = Stroke(brush, listOf(point(100f, 800f), point(500f, 830f), point(900f, 790f)))

    /** Down x = 200, from y = 300 to 700. */
    private fun down200(brush: BrushSpec) = Stroke(brush, listOf(point(200f, 300f), point(200f, 700f)))

    /** Pixel ([x], [y]) of layer [layer] (from 0, bottom) of frame 1. */
    private fun pixel(x: Int, y: Int, layer: Int = 0): Int =
        repository.contentOf(0).layers[layer].bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    private fun infos(): List<String> = logger.entries.filter { it.level == LogLevel.INFO }.map { it.message }

    private fun hex(color: Int) = Integer.toHexString(color)

    @Test
    fun rulerToggle_on_setsDefault_closesMenu_logs() = runTest {
        val (viewModel, _) = newViewModel()
        assertNull("off at first", viewModel.ready().ruler)
        viewModel.onSheetOpen(EditorSheet.MORE)
        viewModel.onRulerToggle(true)
        assertEquals(Ruler.default(1080, 1920), viewModel.ready().ruler)
        assertNull("the menu closes", viewModel.ready().sheet)
        assertTrue("Ruler: on" in infos())
        viewModel.onRulerToggle(false)
        assertNull(viewModel.ready().ruler)
        assertTrue("Ruler: off" in infos())
        viewModel.onSymmetryToggle(true)
        assertTrue(viewModel.ready().symmetry)
        assertTrue("Symmetry: on" in infos())
        viewModel.onSymmetryToggle(false)
        assertFalse(viewModel.ready().symmetry)
        assertTrue("Symmetry: off" in infos())
    }

    @Test
    fun rulerOn_strokeCommittedOnEdge() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: with the ruler off, the stroke lands where the finger went.
        viewModel.onStroke(sampleFrameId(1), above(viewModel.spec()))
        // The first point: the curve between the points does not go through the middle one exactly.
        assertEquals(hex(ink), hex(pixel(100, 800)))
        viewModel.onUndoClick()
        assertEquals(Color.TRANSPARENT, pixel(100, 800))

        viewModel.onRulerToggle(true)
        viewModel.onRulerChange(flat)
        viewModel.onStroke(sampleFrameId(1), above(viewModel.spec()))
        for (x in listOf(120, 500, 880)) assertEquals("on the edge at x = $x", hex(ink), hex(pixel(x, 900)))
        assertEquals("not where the finger was", Color.TRANSPARENT, pixel(100, 800))
        assertEquals("the ruler is not in the layer", Color.TRANSPARENT, pixel(540, 960))
        assertTrue(viewModel.ready().canUndo)
    }

    @Test
    fun rulerOn_shapeNotSnapped() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onRulerToggle(true)
        viewModel.onRulerChange(flat)
        viewModel.onToolClick(EditorTool.SHAPE)
        viewModel.onShapeFilledChange(true)
        viewModel.onShape(sampleFrameId(1), ShapeDrag(PointF(200f, 200f), PointF(400f, 400f)))
        assertEquals("the shape where it was dragged", hex(viewModel.ready().fillColor()), hex(pixel(300, 300)))
        assertEquals("nothing on the ruler", Color.TRANSPARENT, pixel(300, 900))
    }

    @Test
    fun symmetryOn_strokeAndMirror_oneUndoStep() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onSymmetryToggle(true)
        viewModel.onStroke(sampleFrameId(1), down200(viewModel.spec()))
        assertEquals(hex(ink), hex(pixel(200, 500)))
        assertEquals("the mirror", hex(ink), hex(pixel(880, 500)))
        assertTrue(
            "the axis is not in the layer",
            (0 until 1920).all { pixel(540, it) == Color.TRANSPARENT },
        )
        assertTrue(logger.entries.any { it.level == LogLevel.DEBUG && it.message == "Stroke: points=2 mirrored" })

        viewModel.onUndoClick()
        assertEquals(Color.TRANSPARENT, pixel(200, 500))
        assertEquals(Color.TRANSPARENT, pixel(880, 500))
        assertFalse("one step for both", viewModel.ready().canUndo)
        viewModel.onRedoClick()
        assertEquals(hex(ink), hex(pixel(200, 500)))
        assertEquals(hex(ink), hex(pixel(880, 500)))
    }

    @Test
    fun symmetryOn_eraseAllLayers_mirrored() = runTest {
        repository.project = sampleProject(layerCount = 2)
        val frame = repository.contentOf(0)
        val wide = Stroke(
            BrushSpec(BrushKind.PENCIL, 40f, ink, opacityPercent = 100),
            listOf(point(100f, 500f), point(980f, 500f)),
        )
        frame.layers.forEach {
            assertTrue(frame.commit(it.layerId, wide))
            it.edited = false
        }
        val (viewModel, _) = newViewModel()
        viewModel.onSymmetryToggle(true)
        viewModel.onToolClick(EditorTool.ERASER)
        viewModel.onEraseAllChange(true)
        viewModel.onStroke(sampleFrameId(1), down200(viewModel.spec()))
        for (layer in 0..1) {
            assertEquals("erased at x = 200, layer $layer", Color.TRANSPARENT, pixel(200, 500, layer))
            assertEquals("erased at x = 880, layer $layer", Color.TRANSPARENT, pixel(880, 500, layer))
            assertEquals("kept between, layer $layer", hex(ink), hex(pixel(540, 500, layer)))
        }
        viewModel.onUndoClick()
        for (layer in 0..1) {
            assertEquals(hex(ink), hex(pixel(200, 500, layer)))
            assertEquals(hex(ink), hex(pixel(880, 500, layer)))
        }
        assertFalse("one step for both strokes on both layers", viewModel.ready().canUndo)
    }

    @Test
    fun rulerAndSymmetry_mirrorOfSnapped() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onRulerToggle(true)
        viewModel.onRulerChange(flat)
        viewModel.onSymmetryToggle(true)
        val left = Stroke(viewModel.spec(), listOf(point(100f, 800f), point(300f, 830f), point(400f, 790f)))
        viewModel.onStroke(sampleFrameId(1), left)
        assertEquals("on the edge", hex(ink), hex(pixel(180, 900)))
        assertEquals("its mirror on the edge", hex(ink), hex(pixel(900, 900)))
        assertEquals("not where the finger was", Color.TRANSPARENT, pixel(100, 800))
        assertEquals("nor its mirror", Color.TRANSPARENT, pixel(980, 800))
        assertEquals("nothing between", Color.TRANSPARENT, pixel(540, 900))
    }

    @Test
    fun symmetry_noMemoryForPatch_clearsHistory() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), above(viewModel.spec()))
        assertTrue("control: a step to undo", viewModel.ready().canUndo)
        viewModel.onSymmetryToggle(true)
        repository.areaCopyFails = true
        try {
            viewModel.onStroke(sampleFrameId(1), down200(viewModel.spec()))
        } finally {
            repository.areaCopyFails = false
        }
        assertEquals("the stroke is drawn", hex(ink), hex(pixel(200, 500)))
        assertEquals("and its mirror", hex(ink), hex(pixel(880, 500)))
        assertFalse("no step before it can be undone", viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.message == "Undo: history cleared (no memory)" })
    }

    /** Memory runs out for the mirror only: the stroke's own copy was made, the group still clears the history. */
    @Test
    fun symmetry_noMemoryForMirrorOnly_clearsHistory() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), above(viewModel.spec()))
        assertTrue("control: a step to undo", viewModel.ready().canUndo)
        viewModel.onSymmetryToggle(true)
        // The next copy is the stroke's; the one after it, the mirror's, fails.
        repository.areaCopyFailsFrom = repository.areaCopies + 2
        try {
            viewModel.onStroke(sampleFrameId(1), down200(viewModel.spec()))
        } finally {
            repository.areaCopyFailsFrom = null
        }
        assertEquals("the stroke is drawn", hex(ink), hex(pixel(200, 500)))
        assertEquals("and its mirror", hex(ink), hex(pixel(880, 500)))
        assertFalse("no step before it can be undone", viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.message == "Undo: history cleared (no memory)" })
    }

    @Test
    fun rulerChange_kept_ignoredWhenOff() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onRulerChange(Ruler(100f, 200f, 45f))
        assertNull("off: nothing kept", viewModel.ready().ruler)
        viewModel.onRulerToggle(true)
        viewModel.onRulerChange(Ruler(100f, 200f, 45f))
        assertEquals(Ruler(100f, 200f, 45f), viewModel.ready().ruler)
    }

    @Test
    fun replayTour_closesMenu_showsFirstStep() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onSheetOpen(EditorSheet.MORE)
        assertNull("control", viewModel.ready().tour)
        viewModel.onReplayTour()
        assertNull(viewModel.ready().sheet)
        assertEquals(TourStep.DRAW, viewModel.ready().tour)
        assertTrue("no Coming soon", effects.isEmpty())
    }

    @Test
    fun savedState_keepsRulerAndSymmetry() = runTest {
        val saved = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val (first, _) = newViewModel(saved)
        first.onRulerToggle(true)
        first.onRulerChange(Ruler(100f, 200f, 45f))
        first.onSymmetryToggle(true)
        val (second, _) = newViewModel(saved)
        assertEquals(Ruler(100f, 200f, 45f), second.ready().ruler)
        assertTrue(second.ready().symmetry)

        saved["rulerX"] = Float.NaN
        val (third, _) = newViewModel(saved)
        assertEquals("a value that is not a number: the default", Ruler.default(1080, 1920), third.ready().ruler)
        // Control: a new opening of the project has both off.
        val (fresh, _) = newViewModel()
        assertNull(fresh.ready().ruler)
        assertFalse(fresh.ready().symmetry)
    }
}
