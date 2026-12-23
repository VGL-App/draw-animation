package com.vgl.draw.animation.feature.editor

import android.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.BrushSpec
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import kotlin.math.abs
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
 * The tools of [EditorViewModel] (plan T-022, section 4; spec editor, KB-2): the "Brush" sheet, the settings of the
 * brush, the pressure switch of each brush, and the eraser. A repository in memory; the canvas is 1080 x 1920 and the
 * project has one layer. NATIVE graphics: strokes are drawn into real bitmaps.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorToolsTest {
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

    private fun pixel(x: Int, y: Int): Int =
        repository.contentOf(0).layers.single().bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    private fun infos(): List<String> = logger.entries.filter { it.level == LogLevel.INFO }.map { it.message }

    @Test
    fun toolAgain_opensBrushSheet_otherToolsComingSoon() = runTest {
        val (viewModel, effects) = newViewModel()
        assertNull(viewModel.ready().sheet)

        viewModel.onToolAgain(EditorTool.BRUSH)
        assertEquals(EditorSheet.BRUSH, viewModel.ready().sheet)
        assertTrue("Sheet: BRUSH" in infos())
        viewModel.onSheetDismiss()
        assertNull(viewModel.ready().sheet)
        assertTrue("Sheet: closed" in infos())

        // Another tool closes the sheet.
        viewModel.onToolAgain(EditorTool.BRUSH)
        viewModel.onToolClick(EditorTool.ERASER)
        assertNull(viewModel.ready().sheet)

        // The eraser opens its own sheet (T-060), the fill tool too (T-024); the camera tool has none yet (T-037).
        viewModel.onToolAgain(EditorTool.ERASER)
        assertEquals(EditorSheet.ERASER, viewModel.ready().sheet)
        assertTrue("Sheet: ERASER" in infos())
        viewModel.onToolClick(EditorTool.CAMERA)
        assertNull(viewModel.ready().sheet)
        viewModel.onToolAgain(EditorTool.CAMERA)
        assertNull(viewModel.ready().sheet)
        assertEquals(listOf(EditorEffect.ComingSoon), effects)
    }

    @Test
    fun brushSettings_changeAndClamp() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: the design's values before any change.
        assertEquals(BrushSettings(BrushKind.PENCIL, 8, 100, 30), viewModel.ready().brush)

        viewModel.onBrushClick(BrushKind.INK)
        assertEquals(BrushKind.INK, viewModel.ready().brush.kind)
        assertTrue("Brush: INK" in infos())
        viewModel.onBrushSizeChange(40)
        assertEquals(40, viewModel.ready().brush.sizePx)
        viewModel.onBrushSizeChange(0)
        assertEquals(1, viewModel.ready().brush.sizePx)
        viewModel.onBrushSizeChange(500)
        assertEquals(100, viewModel.ready().brush.sizePx)
        viewModel.onOpacityChange(0)
        assertEquals(1, viewModel.ready().brush.opacityPercent)
        viewModel.onOpacityChange(55)
        assertEquals(55, viewModel.ready().brush.opacityPercent)
        viewModel.onStabilizerChange(101)
        assertEquals(100, viewModel.ready().brush.stabilizerPercent)
        viewModel.onStabilizerChange(-1)
        assertEquals(0, viewModel.ready().brush.stabilizerPercent)
        // Sliders write no log: a drag is dozens of values.
        assertTrue(logger.entries.none { it.message.contains("Size") || it.message.contains("Opacity") })
    }

    @Test
    fun stroke_usesChosenBrushSizeOpacity() = runTest {
        val (viewModel, _) = newViewModel()
        // Control: before any change, the pencil of T-019 with the design's stabilizer and the settings' pressure.
        assertEquals(pencil.copy(stabilizerPercent = 30, pressure = true), viewModel.ready().strokeSpec())

        viewModel.onBrushSizeChange(20)
        viewModel.onOpacityChange(50)
        val spec = viewModel.ready().strokeSpec()
        assertEquals(BrushSpec(BrushKind.PENCIL, 20f, ink, 50, stabilizerPercent = 30, pressure = true), spec)

        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(spec)))
        val center = pixel(200, 200)
        // Read back through premultiplied alpha: each channel within 2 of the ink.
        val channels = listOf<(Int) -> Int>({ Color.red(it) }, { Color.green(it) }, { Color.blue(it) })
        val close = channels.all { abs(it(ink) - it(center)) <= 2 }
        assertTrue("ink color: #${Integer.toHexString(center)}", close)
        assertTrue("half opaque: alpha ${Color.alpha(center)}", Color.alpha(center) in 126..129)
        // 7.8 px from the middle of the stroke, inside half of its 20 px.
        assertTrue("wide stroke", Color.alpha(pixel(200, 211)) > 0)
    }

    @Test
    fun pressureSwitch_overridesDefaultForThatBrushOnly() = runTest {
        repository.stylusDefault.value = true
        val (viewModel, _) = newViewModel()
        viewModel.onBrushClick(BrushKind.INK)
        viewModel.onPressureChange(false)
        assertFalse(viewModel.ready().pressureOn)
        assertFalse(checkNotNull(viewModel.ready().strokeSpec()).pressure)
        assertEquals(listOf(BrushKind.INK to false), repository.pressureWrites)

        viewModel.onBrushClick(BrushKind.PENCIL)
        assertTrue("pencil follows the settings", viewModel.ready().pressureOn)
        repository.stylusDefault.value = false
        assertFalse("pencil follows the settings again", viewModel.ready().pressureOn)

        viewModel.onBrushClick(BrushKind.INK)
        viewModel.onPressureChange(true)
        assertTrue("ink on, though the settings say off", viewModel.ready().pressureOn)
        assertTrue(checkNotNull(viewModel.ready().strokeSpec()).pressure)
    }

    @Test
    fun pressureSwitch_followsSettingsUntilTuned() = runTest {
        repository.stylusDefault.value = false
        val (viewModel, _) = newViewModel()
        for (kind in BrushKind.entries) {
            viewModel.onBrushClick(kind)
            assertFalse("$kind follows the settings", viewModel.ready().pressureOn)
        }
        // The settings change while the screen is open: observed, not read once.
        repository.stylusDefault.value = true
        assertTrue(viewModel.ready().pressureOn)
        // Control: a brush kept on the device wins over the settings.
        repository.pressureOverrides.value = mapOf(BrushKind.INK to false)
        viewModel.onBrushClick(BrushKind.INK)
        assertFalse(viewModel.ready().pressureOn)
    }

    @Test
    fun pressureWriteFails_keepsValueAndReports() = runTest {
        repository.pressureOverrides.value = mapOf(BrushKind.INK to true)
        repository.pressureWriteFails = true
        val (viewModel, effects) = newViewModel()
        viewModel.onBrushClick(BrushKind.INK)
        viewModel.onPressureChange(false)

        assertFalse("the switch stays as set", viewModel.ready().pressureOn)
        assertFalse(checkNotNull(viewModel.ready().strokeSpec()).pressure)
        assertEquals(listOf(EditorEffect.SettingNotSaved), effects)
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message == "Pressure: not saved" })

        // Control: a write that works reports nothing more.
        repository.pressureWriteFails = false
        viewModel.onPressureChange(true)
        assertEquals(listOf(EditorEffect.SettingNotSaved), effects)
        assertEquals(listOf(BrushKind.INK to true), repository.pressureWrites)
    }

    @Test
    fun pressureToggledTwiceQuickly_writesInOrder() = runTest {
        val (viewModel, _) = newViewModel()
        repository.holdPressureWrite()
        viewModel.onBrushClick(BrushKind.INK)
        viewModel.onPressureChange(false)
        viewModel.onPressureChange(true)
        assertTrue("shown at once", viewModel.ready().pressureOn)
        assertEquals("the second write waits for the first", 1, repository.pressureWritesStarted)

        // The first write lands; the second is still held. The device says off, the switch still says on.
        repository.releasePressureWrite()
        assertEquals(listOf(BrushKind.INK to false), repository.pressureWrites)
        assertEquals(2, repository.pressureWritesStarted)
        assertTrue("the newer switch wins while its write waits", viewModel.ready().pressureOn)

        repository.releasePressureWrite()
        assertEquals(listOf(BrushKind.INK to false, BrushKind.INK to true), repository.pressureWrites)
        assertTrue(viewModel.ready().pressureOn)
    }

    /** The eraser is no first stroke (spec editor, KB-2, criterion 11): only the first stroke of a brush marks it. */
    @Test
    fun eraserFirst_doesNotMarkFirstStroke_brushThenDoes() = runTest {
        // The cell already has ink when the project opens, so there is something to erase.
        val cell = repository.contentOf(0)
        assertTrue(cell.commit(cell.layers.single().layerId, line(pencil)))
        val (viewModel, _) = newViewModel()

        viewModel.onToolClick(EditorTool.ERASER)
        viewModel.onStroke(sampleFrameId(1), line(EditorBrushDefaults.eraser()))
        assertEquals("erased", Color.TRANSPARENT, pixel(200, 200))
        assertEquals("the eraser marks nothing", 0, repository.markCalls)

        viewModel.onToolClick(EditorTool.BRUSH)
        viewModel.onStroke(sampleFrameId(1), line(pencil))
        assertEquals("the first brush stroke marks it", 1, repository.markCalls)
    }

    @Test
    fun eraser_erasesStroke_isOneUndoStep_marksUnsaved() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        advanceTimeBy(25_001)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        assertEquals(ink, pixel(200, 200))

        viewModel.onToolClick(EditorTool.ERASER)
        val eraser = checkNotNull(viewModel.ready().strokeSpec())
        assertEquals(EditorBrushDefaults.eraser(24f), eraser)
        viewModel.onStroke(sampleFrameId(1), line(eraser))
        assertEquals("erased", Color.TRANSPARENT, pixel(200, 200))
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertTrue(viewModel.ready().canUndo)
        assertEquals("the eraser is no first stroke", 1, repository.markCalls)
        assertTrue(logger.entries.any { it.level == LogLevel.DEBUG && it.message == "Erase: points=3" })

        viewModel.onUndoClick()
        assertEquals("undo brings the ink back", ink, pixel(200, 200))
    }

    @Test
    fun strokeOfOtherTool_dropped() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.ERASER)
        viewModel.onStroke(sampleFrameId(1), line(pencil))
        assertEquals("a brush stroke with the eraser chosen", Color.TRANSPARENT, pixel(200, 200))
        assertFalse(viewModel.ready().canUndo)

        viewModel.onToolClick(EditorTool.BRUSH)
        viewModel.onStroke(sampleFrameId(1), line(pencil))
        assertEquals(ink, pixel(200, 200))
        viewModel.onStroke(sampleFrameId(1), line(EditorBrushDefaults.eraser()))
        assertEquals("an eraser stroke with the brush chosen", ink, pixel(200, 200))
    }

    @Test
    fun newViewModel_sameSavedState_keepsToolSettings() = runTest {
        val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val (first, _) = newViewModel(savedState)
        first.onBrushClick(BrushKind.CHALK)
        first.onBrushSizeChange(42)
        first.onOpacityChange(70)
        first.onStabilizerChange(5)
        first.onToolAgain(EditorTool.BRUSH)

        val (second, _) = newViewModel(savedState)
        assertEquals(BrushSettings(BrushKind.CHALK, 42, 70, 5), second.ready().brush)
        assertEquals(EditorSheet.BRUSH, second.ready().sheet)

        // Control: a new saved state gives the defaults; a value out of range is the default too.
        val fresh = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value, "size" to 500))
        val (third, _) = newViewModel(fresh)
        assertEquals(BrushSettings(), third.ready().brush)
        assertNull(third.ready().sheet)
    }
}
