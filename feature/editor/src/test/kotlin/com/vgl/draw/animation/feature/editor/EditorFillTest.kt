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
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The fill tool and the "Fill" sheet in [EditorViewModel] (plan T-024, section 4; spec editor, KB-4). A repository in
 * memory; the canvas is 1080 x 1920. NATIVE graphics: fills are drawn into real bitmaps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorFillTest {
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

    /** A closed square ring of the brush [brush], from (100, 100) to (500, 500). */
    private fun ring(brush: BrushSpec): List<Stroke> = listOf(
        Stroke(brush, listOf(point(100f, 100f), point(500f, 100f))),
        Stroke(brush, listOf(point(500f, 100f), point(500f, 500f))),
        Stroke(brush, listOf(point(500f, 500f), point(100f, 500f))),
        Stroke(brush, listOf(point(100f, 500f), point(100f, 100f))),
    )

    /** Pixel ([x], [y]) of the top layer of frame 1. */
    private fun pixel(x: Int, y: Int): Int =
        repository.contentOf(0).layers.last().bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    private fun infos(): List<String> = logger.entries.filter { it.level == LogLevel.INFO }.map { it.message }

    private fun hex(color: Int) = Integer.toHexString(color)

    @Test
    fun toolAgain_fill_opensFillSheet() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onToolClick(EditorTool.FILL)
        assertEquals("control: no sheet yet", null, viewModel.ready().sheet)
        viewModel.onToolAgain(EditorTool.FILL)
        assertEquals(EditorSheet.FILL, viewModel.ready().sheet)
        assertTrue("Sheet: FILL" in infos())
        assertTrue("no Coming soon", effects.isEmpty())
        viewModel.onToolClick(EditorTool.BRUSH)
        assertEquals("another tool closes it", null, viewModel.ready().sheet)
    }

    @Test
    fun fillSettings_defaultsChangeAndClamp() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: the design's values before any change.
        assertEquals(FillSettings(GapLevel.MEDIUM, 20, underLines = true), viewModel.ready().fill)

        viewModel.onGapsChange(GapLevel.LARGE)
        assertEquals(GapLevel.LARGE, viewModel.ready().fill.gaps)
        assertTrue("Fill gaps: LARGE" in infos())
        viewModel.onToleranceChange(150)
        assertEquals(100, viewModel.ready().fill.tolerancePercent)
        viewModel.onToleranceChange(-5)
        assertEquals(0, viewModel.ready().fill.tolerancePercent)
        viewModel.onToleranceChange(35)
        viewModel.onUnderLinesChange(false)
        assertFalse(viewModel.ready().fill.underLines)
        assertTrue("Fill under lines: off" in infos())
        assertTrue("the slider is not logged", logger.entries.none { it.message.contains("Tolerance") })
        // The brush is untouched by the fill's settings.
        assertEquals(BrushSettings(), viewModel.ready().brush)
    }

    @Test
    fun newViewModel_sameSavedState_keepsFillSettings() = runTest {
        val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val (first, _) = newViewModel(savedState)
        first.onToolClick(EditorTool.FILL)
        first.onToolAgain(EditorTool.FILL)
        first.onGapsChange(GapLevel.SMALL)
        first.onToleranceChange(35)
        first.onUnderLinesChange(false)

        val (second, _) = newViewModel(savedState)
        assertEquals(FillSettings(GapLevel.SMALL, 35, underLines = false), second.ready().fill)
        assertEquals(EditorSheet.FILL, second.ready().sheet)
        assertEquals(EditorTool.FILL, second.ready().tool)

        // Control: values out of range are the defaults.
        val odd = SavedStateHandle(
            mapOf("projectId" to SAMPLE_PROJECT_ID.value, "fillGaps" to "HUGE", "tolerance" to 101),
        )
        val (third, _) = newViewModel(odd)
        assertEquals(FillSettings(), third.ready().fill)
    }

    @Test
    fun fill_closedRing_chosenColor_oneUndoOneRedo() = runTest {
        val (viewModel, _) = newViewModel()
        ring(checkNotNull(viewModel.ready().strokeSpec())).forEach { viewModel.onStroke(sampleFrameId(1), it) }
        viewModel.onToolClick(EditorTool.FILL)
        viewModel.onColorClick(GREEN)
        assertEquals("control: nothing inside yet", Color.TRANSPARENT, pixel(300, 300))

        viewModel.onFill(sampleFrameId(1), 300.4f, 300.6f)
        assertEquals("inside filled", hex(GREEN), hex(pixel(300, 300)))
        assertEquals("outside untouched", Color.TRANSPARENT, pixel(700, 700))
        assertEquals("the line stays", hex(ink), hex(pixel(100, 300)))
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertTrue(viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.level == LogLevel.DEBUG && it.message == "Fill: gaps=4" })
        assertTrue("no color in the log", logger.entries.none { it.message.contains("30a46c", ignoreCase = true) })

        viewModel.onUndoClick()
        assertEquals("one undo takes the fill back", Color.TRANSPARENT, pixel(300, 300))
        assertEquals("the ring stays", hex(ink), hex(pixel(100, 300)))
        viewModel.onRedoClick()
        assertEquals("redo", hex(GREEN), hex(pixel(300, 300)))

        // Saved as a stroke is.
        advanceTimeBy(25_001)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        assertEquals(setOf(sampleLayerId(1)), repository.saves.last()[sampleFrameId(1)].orEmpty().keys)
    }

    @Test
    fun fill_noColorChosen_inkOfT019() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.FILL)
        viewModel.onFill(sampleFrameId(1), 10f, 10f)
        assertEquals("the whole empty layer", hex(ink), hex(pixel(1000, 1900)))
        // KB-2, criterion 11: a fill is not the first stroke of the device.
        runCurrent()
        assertFalse(repository.firstStrokeDrawn)
        assertEquals(0, repository.markCalls)
    }

    @Test
    fun fill_dropped_otherToolFrameOrOutside_orPicking() = runTest {
        val (viewModel, _) = newViewModel()
        // Another tool: nothing.
        viewModel.onFill(sampleFrameId(1), 10f, 10f)
        assertEquals(Color.TRANSPARENT, pixel(10, 10))
        viewModel.onToolClick(EditorTool.FILL)
        // Another frame than the open one, outside the canvas: nothing.
        viewModel.onFill(sampleFrameId(2), 10f, 10f)
        viewModel.onFill(sampleFrameId(1), -0.5f, 10f)
        viewModel.onFill(sampleFrameId(1), 10f, 1920f)
        assertEquals(Color.TRANSPARENT, pixel(10, 10))
        assertFalse(viewModel.ready().canUndo)
        // While the eyedropper is on: nothing.
        viewModel.onEyedropperClick()
        viewModel.onFill(sampleFrameId(1), 10f, 10f)
        assertEquals(Color.TRANSPARENT, pixel(10, 10))
        // Control: the same tap fills once the eyedropper is off.
        viewModel.onEyedropperCancel()
        viewModel.onFill(sampleFrameId(1), 10f, 10f)
        assertEquals(hex(ink), hex(pixel(10, 10)))
    }

    @Test
    fun fill_whileUndoRuns_waitsForIt() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), Stroke(pencil, listOf(point(300f, 300f), point(700f, 300f))))
        viewModel.onStroke(sampleFrameId(1), Stroke(pencil, listOf(point(300f, 700f), point(700f, 700f))))
        runCurrent()
        viewModel.onToolClick(EditorTool.FILL)
        viewModel.onColorClick(GREEN)
        repository.holdPatch()
        // The second stroke is packed: undoing it unpacks, and waits.
        viewModel.onUndoClick()
        viewModel.onFill(sampleFrameId(1), 10f, 10f)
        assertEquals("the fill waits for the undo", Color.TRANSPARENT, pixel(10, 10))
        repository.releasePatch()
        runCurrent()
        assertEquals("the undo, then the fill over the place of the stroke", hex(GREEN), hex(pixel(500, 700)))
        assertEquals("the first stroke is a line inside the fill", hex(ink), hex(pixel(500, 300)))
        viewModel.onUndoClick()
        runCurrent()
        assertEquals("undo takes the fill back", Color.TRANSPARENT, pixel(10, 10))
        assertEquals(hex(ink), hex(pixel(500, 300)))
    }

    @Test
    fun fill_noMemoryFindingTheArea_nothingFilled() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), Stroke(pencil, listOf(point(300f, 300f), point(700f, 300f))))
        viewModel.onToolClick(EditorTool.FILL)
        val revision = viewModel.ready().revision
        repository.fillAreaFails = true
        try {
            viewModel.onFill(sampleFrameId(1), 10f, 10f)
        } finally {
            repository.fillAreaFails = false
        }
        assertEquals("nothing filled", Color.TRANSPARENT, pixel(10, 10))
        assertTrue("the stroke can still be undone", viewModel.ready().canUndo)
        assertEquals(revision, viewModel.ready().revision)
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message == "Fill: no memory" })
        // Control: with memory the same tap fills.
        viewModel.onFill(sampleFrameId(1), 10f, 10f)
        assertEquals(hex(ink), hex(pixel(10, 10)))
    }

    @Test
    fun fill_noMemoryForUndo_fillsAndClearsHistory() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), Stroke(pencil, listOf(point(300f, 300f), point(700f, 300f))))
        viewModel.onToolClick(EditorTool.FILL)
        repository.areaCopyFails = true
        try {
            viewModel.onFill(sampleFrameId(1), 10f, 10f)
        } finally {
            repository.areaCopyFails = false
        }
        assertEquals("filled", hex(ink), hex(pixel(10, 10)))
        assertFalse("no step before it can be undone", viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.message == "Undo: history cleared (no memory)" })
    }

    private companion object {
        const val GREEN = 0xFF30A46C.toInt()
    }
}
