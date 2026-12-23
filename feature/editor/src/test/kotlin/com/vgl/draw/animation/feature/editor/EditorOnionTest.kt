package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.OnionFrames
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import java.io.IOException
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
 * The onion skin of [EditorViewModel] (plan T-029, section 4; spec editor, KB-8): [sampleProject], 48 frames, onion
 * skin on with 2 before and 1 after unless told otherwise; the project opens on frame 1 (index 0). The repository
 * answers an [OnionImages] with a 1 x 1 image on each side, so the view model has something to show.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorOnionTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository().apply {
        onionImages = { OnionImages(before = pixel(), after = pixel()) }
    }
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))

    private fun pixel(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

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

    private fun EditorViewModel.onion(): OnionSkinSettings = ready().project.onionSkin

    private fun EditorViewModel.change(change: (OnionSkinSettings) -> OnionSkinSettings) {
        onOnionChange(change(onion()))
    }

    private fun line() = Stroke(
        brush,
        listOf(StrokePoint(100f, 100f, 1f), StrokePoint(200f, 200f, 1f), StrokePoint(300f, 300f, 1f)),
    )

    @Test
    fun newProject_defaults() = runTest {
        repository.project = sampleProject(onionEnabled = false)
        val (viewModel, _) = newViewModel()

        assertEquals(OnionSkinSettings(), viewModel.onion())
        assertFalse(viewModel.onion().enabled)
        assertEquals(2, viewModel.onion().framesBefore)
        assertEquals(1, viewModel.onion().framesAfter)
        assertEquals(45, viewModel.onion().opacityPercent)
        assertFalse(viewModel.onion().loop)
        assertNull(viewModel.ready().onion)
        assertTrue(repository.onionLoads.isEmpty())

        // Control: turned on, it is read back on, and drawn once.
        viewModel.change { it.copy(enabled = true) }
        assertTrue(viewModel.onion().enabled)
        assertEquals(1, repository.onionLoads.size)
    }

    @Test
    fun open_drawsOnionOfOpenFrame() = runTest {
        val (viewModel, _) = newViewModel()

        assertEquals(OnionFrames(before = emptyList(), after = listOf(1)), repository.onionLoads.single().frames)
        assertSame(repository.onionAnswers.single(), viewModel.ready().onion)
        assertTrue(viewModel.ready().onionShown)
    }

    @Test
    fun change_updatesProjectAndChip() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(5)

        viewModel.change { it.copy(framesBefore = 3, framesAfter = 2) }

        assertEquals(3, viewModel.onion().framesBefore)
        assertEquals(2, viewModel.onion().framesAfter)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        assertEquals(OnionFrames(listOf(4, 3, 2), listOf(6, 7)), repository.onionLoads.last().frames)
        assertTrue(logger.entries.any { it.message == "Onion: enabled=true before=3 after=2 opacity=45 loop=false" })
    }

    @Test
    fun change_clampsValues() = runTest {
        val (viewModel, _) = newViewModel()

        viewModel.change { it.copy(framesBefore = 9, framesAfter = -1, opacityPercent = 0) }
        assertEquals(5, viewModel.onion().framesBefore)
        assertEquals(0, viewModel.onion().framesAfter)
        assertEquals(10, viewModel.onion().opacityPercent)

        viewModel.change { it.copy(framesBefore = -1, framesAfter = 9, opacityPercent = 120) }
        assertEquals(0, viewModel.onion().framesBefore)
        assertEquals(5, viewModel.onion().framesAfter)
        assertEquals(100, viewModel.onion().opacityPercent)
    }

    @Test
    fun sameSettings_nothingChanges() = runTest {
        val (viewModel, _) = newViewModel()
        val loads = repository.onionLoads.size

        viewModel.change { it }

        assertEquals(loads, repository.onionLoads.size)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        // Control: a setting that changes is not saved yet.
        viewModel.change { it.copy(loop = true) }
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun opacityChange_noReload() = runTest {
        val (viewModel, _) = newViewModel()
        val loads = repository.onionLoads.size
        val shown = viewModel.ready().onion

        viewModel.change { it.copy(opacityPercent = 60) }

        assertEquals(60, viewModel.onion().opacityPercent)
        assertEquals(loads, repository.onionLoads.size)
        assertSame(shown, viewModel.ready().onion)
    }

    @Test
    fun loopChange_reloads() = runTest {
        val (viewModel, _) = newViewModel()
        val loads = repository.onionLoads.size

        viewModel.change { it.copy(loop = true) }

        assertEquals(loads + 1, repository.onionLoads.size)
        assertEquals(OnionFrames(listOf(47, 46), listOf(1)), repository.onionLoads.last().frames)
    }

    @Test
    fun frameChange_reloadsForNewFrame() = runTest {
        val (viewModel, _) = newViewModel()
        repository.holdOnion()
        val first = repository.onionLoads.size

        viewModel.onFrameClick(3)
        // The onion skin of frame 1 does not show under frame 4 while frame 4's is drawn.
        assertNull(viewModel.ready().onion)
        assertFalse(viewModel.ready().onionShown)
        viewModel.onFrameClick(5)
        assertEquals(OnionFrames(listOf(2, 1), listOf(4)), repository.onionLoads[first].frames)
        // One drawing at a time (review of plan T-029, "nên sửa" 2): frame 6's waits for frame 4's, cancelled, to end.
        assertEquals(first + 1, repository.onionLoads.size)

        // The onion skin of frame 4 comes back late: it does not go under frame 6.
        repository.releaseOnion(first)
        assertNull(viewModel.ready().onion)
        assertEquals(first + 2, repository.onionLoads.size)
        assertEquals(OnionFrames(listOf(4, 3), listOf(6)), repository.onionLoads[first + 1].frames)

        repository.releaseOnion(first + 1)
        assertSame(repository.onionAnswers.last(), viewModel.ready().onion)
        assertEquals(5, viewModel.ready().frameIndex)
    }

    @Test
    fun settingsChange_lateResultIgnored() = runTest {
        val (viewModel, _) = newViewModel()
        val shown = viewModel.ready().onion
        repository.holdOnion()
        val first = repository.onionLoads.size

        viewModel.change { it.copy(framesAfter = 2) }
        viewModel.change { it.copy(framesAfter = 3) }
        assertEquals(first + 1, repository.onionLoads.size)
        // The drawing for 2 after comes back once 3 after was asked for: it is not shown, the one before stays.
        repository.releaseOnion(first)
        assertSame(shown, viewModel.ready().onion)
        assertEquals(OnionFrames(emptyList(), listOf(1, 2, 3)), repository.onionLoads[first + 1].frames)
        repository.releaseOnion(first + 1)
        assertSame(repository.onionAnswers.last(), viewModel.ready().onion)

        // Control: turned off while a drawing is held, the onion skin stays off when it comes back.
        viewModel.change { it.copy(framesBefore = 1) }
        viewModel.change { it.copy(enabled = false) }
        assertNull(viewModel.ready().onion)
        repository.releaseOnion(first + 2)
        assertNull(viewModel.ready().onion)
        assertFalse(viewModel.ready().onionShown)
    }

    @Test
    fun frameChange_includesStrokesOfFrameLeft() = runTest {
        val (viewModel, _) = newViewModel()
        repository.holdPack()
        viewModel.onStroke(sampleFrameId(1), line())
        val loads = repository.onionLoads.size

        viewModel.onFrameClick(1)
        // Frame 1 is still being packed: its strokes would be missing.
        assertEquals(loads, repository.onionLoads.size)

        repository.releasePack()
        assertEquals(loads + 1, repository.onionLoads.size)
        val load = repository.onionLoads.last()
        assertEquals(OnionFrames(listOf(0), listOf(2)), load.frames)
        assertEquals(setOf(repository.project!!.layers.single().id), load.edited[sampleFrameId(1)])
    }

    @Test
    fun frameChange_nothingDrawn_noEditedCells() = runTest {
        val (viewModel, _) = newViewModel()

        viewModel.onFrameClick(1)

        assertTrue(repository.onionLoads.last().edited.isEmpty())
    }

    @Test
    fun frameChange_unpackedFrameGivenInMemory() = runTest {
        val (viewModel, _) = newViewModel()
        repository.packFails = true
        try {
            viewModel.onStroke(sampleFrameId(1), line())

            viewModel.onFrameClick(1)

            // The strokes of frame 1 could not be packed (plan T-061): the frame kept in memory gives them.
            assertEquals(setOf(sampleFrameId(1)), repository.onionLoads.last().inMemory)
            assertTrue(repository.onionLoads.last().edited.isEmpty())
        } finally {
            // Left failing, the timer would try again for ever.
            repository.packFails = false
        }
    }

    @Test
    fun layerVisibility_reloads() = runTest {
        repository.project = sampleLayersProject()
        val (viewModel, _) = newViewModel()
        val loads = repository.onionLoads.size

        viewModel.onLayerVisibilityToggle(sampleLayerId(2))
        assertEquals(loads + 1, repository.onionLoads.size)

        // The layer chosen, and the order of the layers, change nothing of the onion skin.
        viewModel.onLayerSelect(sampleLayerId(3))
        viewModel.onLayerMove(sampleLayerId(4), 0)
        assertEquals(loads + 1, repository.onionLoads.size)

        // A layer added, and its add undone, change the layers shown.
        viewModel.onLayerAdd("Layer 5")
        assertEquals(loads + 2, repository.onionLoads.size)
        viewModel.onUndoClick()
        assertEquals(loads + 3, repository.onionLoads.size)
    }

    @Test
    fun extraLayersGranted_reloads() = runTest {
        // The five free layers (plan T-028): the sixth comes with the rewarded ad, through the add of a layer.
        repository.project = sampleLayersProject(extraLayers = 1)
        val (viewModel, _) = newViewModel()
        val loads = repository.onionLoads.size

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)

        assertEquals(6, viewModel.ready().project.layers.size)
        assertEquals(loads + 1, repository.onionLoads.size)
        // Control: a second grant adds no layer, so the onion skin is not drawn again.
        viewModel.onExtraLayersGranted("Layer 7", adWatched = true)
        assertEquals(loads + 1, repository.onionLoads.size)
    }

    @Test
    fun off_clearsImages() = runTest {
        val (viewModel, _) = newViewModel()
        assertNotNull(viewModel.ready().onion)
        assertTrue(viewModel.ready().onionShown)
        val loads = repository.onionLoads.size

        viewModel.change { it.copy(enabled = false) }

        assertNull(viewModel.ready().onion)
        assertFalse(viewModel.ready().onionShown)
        assertEquals(loads, repository.onionLoads.size)
        // Off, another frame draws no onion skin either.
        viewModel.onFrameClick(4)
        assertEquals(loads, repository.onionLoads.size)
    }

    @Test
    fun loadFails_noOnion_canStillDraw() = runTest {
        repository.onionFails = IOException("unreadable cell")
        val (viewModel, effects) = newViewModel()

        assertNull(viewModel.ready().onion)
        assertNotNull(viewModel.ready().frame)
        assertTrue(effects.isEmpty())
        viewModel.onStroke(sampleFrameId(1), line())
        assertTrue(viewModel.ready().canUndo)
        assertTrue(logger.entries.any { it.message == "Onion: not drawn IOException" })
    }

    @Test
    fun loadOutOfMemory_noOnion_noCrash() = runTest {
        repository.onionFails = OutOfMemoryError("no memory in this test")
        val (viewModel, effects) = newViewModel()

        assertNull(viewModel.ready().onion)
        assertNotNull(viewModel.ready().frame)
        assertTrue(effects.isEmpty())
        assertTrue(logger.entries.any { it.message == "Onion: not drawn OutOfMemoryError" })
        // Control: memory again, the next frame has its onion skin.
        repository.onionFails = null
        viewModel.onFrameClick(2)
        assertNotNull(viewModel.ready().onion)
    }

    @Test
    fun change_savedByRound() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.change { it.copy(framesBefore = 4, loop = true) }

        advanceTimeBy(25_001)
        assertEquals(listOf(viewModel.onion()), repository.onionSaves)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        // The cells and the layers are not written for it.
        assertTrue(repository.saves.isEmpty())
        assertTrue(repository.savedLayers.isEmpty())

        // Nothing changed since: the next round writes nothing again.
        viewModel.onStroke(sampleFrameId(1), line())
        advanceTimeBy(25_001)
        assertEquals(1, repository.onionSaves.size)
    }

    @Test
    fun change_saveFails_retriedAndReported() = runTest {
        repository.saveOnionOutcome = SaveOutcome.FAILED
        try {
            val (viewModel, effects) = newViewModel()
            viewModel.change { it.copy(framesAfter = 3) }
            advanceTimeBy(25_001)

            assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
            assertEquals(listOf(EditorEffect.SaveFailed(SaveOutcome.FAILED, leaving = false)), effects)

            repository.saveOnionOutcome = SaveOutcome.SAVED
            advanceTimeBy(25_001)
            assertEquals(2, repository.onionSaves.size)
            assertEquals(repository.onionSaves[0], repository.onionSaves[1])
            assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        } finally {
            // Left FAILED, the timer would try again for ever.
            repository.saveOnionOutcome = SaveOutcome.SAVED
        }
    }

    @Test
    fun recreatedViewModel_keepsSaved() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.change { it.copy(framesBefore = 1, framesAfter = 4, opacityPercent = 70) }
        advanceTimeBy(25_001)
        val saved = viewModel.onion()

        val (again, _) = newViewModel()
        assertEquals(saved, again.onion())
        assertEquals(1, again.onion().framesBefore)
        assertEquals(4, again.onion().framesAfter)
        assertEquals(70, again.onion().opacityPercent)
    }
}
