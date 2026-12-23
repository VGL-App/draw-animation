package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.AUTOSAVE_DELAY_MILLIS
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.EVENT_LAYER_UNLOCK_REWARDED
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.STOP_TIMEOUT_MILLIS
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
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
 * Layers 6 to 10 opened by a rewarded ad, in [EditorViewModel] (plan T-028, section 4; spec editor, KB-7). The project
 * is [sampleLayersProject] with a fifth layer, "Layer 5", chosen and on top, not opened yet.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorLayerUnlockTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository(sampleLayersProject(extraLayers = 1))
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private fun handle() = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))

    private fun TestScope.newViewModel(
        repo: FakeEditorRepository = repository,
    ): Pair<EditorViewModel, List<EditorEffect>> {
        val viewModel =
            EditorViewModel(
                handle(),
                repo,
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

    /** The events of this ticket: `project_open`, written when the project opens, is left out. */
    private fun unlockEvents(): List<AnalyticsEvent> = analytics.events.filter { it.name != "project_open" }

    private fun logged(message: String): Boolean = logger.entries.any { it.message == message }

    @Test
    fun granted_adWatched_unlocksAddsSixthAndLogs() = runTest {
        val (viewModel, effects) = newViewModel()
        assertFalse(viewModel.ready().project.extraLayersUnlocked)

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)

        val state = viewModel.ready()
        assertTrue(state.project.extraLayersUnlocked)
        assertEquals(10, state.layerLimit)
        assertEquals(6, state.project.layers.size)
        val top = state.project.layers.last()
        assertEquals("Layer 6", top.name)
        assertEquals(top.id, state.activeLayerId)
        assertTrue(state.canUndo)
        assertEquals(listOf(AnalyticsEvent(EVENT_LAYER_UNLOCK_REWARDED)), unlockEvents())
        assertEquals("layer_unlock_rewarded", EVENT_LAYER_UNLOCK_REWARDED)
        assertTrue(unlockEvents().single().params.isEmpty())
        assertTrue(logged("Layers unlocked, ad watched: true"))
        assertTrue(logged("Layer add: count=6"))
        assertTrue(effects.isEmpty())
    }

    @Test
    fun granted_noAd_unlocksWithoutEvent() = runTest {
        val (viewModel, _) = newViewModel()

        viewModel.onExtraLayersGranted("Layer 6", adWatched = false)

        assertTrue(viewModel.ready().project.extraLayersUnlocked)
        assertEquals(6, viewModel.ready().project.layers.size)
        assertTrue(unlockEvents().isEmpty())
        assertTrue(logged("Layers unlocked, ad watched: false"))
    }

    @Test
    fun granted_savesFlagAtOnce() = runTest {
        val (viewModel, _) = newViewModel()

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)
        runCurrent()

        assertEquals(listOf(true), repository.savedExtraUnlocked)
        assertEquals(6, repository.savedLayers.last().size)

        // Control: a plain add waits for the timer of the autosave.
        viewModel.onLayerAdd("Layer 7")
        runCurrent()
        assertEquals(1, repository.savedExtraUnlocked.size)
        advanceTimeBy(AUTOSAVE_DELAY_MILLIS + 1)
        assertEquals(listOf(true, true), repository.savedExtraUnlocked)
        assertEquals(7, repository.savedLayers.last().size)
    }

    @Test
    fun granted_saveFails_flagWrittenNextRound() = runTest {
        repository.saveLayersOutcome = SaveOutcome.FAILED
        val (viewModel, _) = newViewModel()

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)
        runCurrent()
        assertEquals(listOf(true), repository.savedExtraUnlocked)
        assertTrue(viewModel.ready().project.extraLayersUnlocked)

        repository.saveLayersOutcome = SaveOutcome.SAVED
        advanceTimeBy(AUTOSAVE_DELAY_MILLIS + 1)
        assertEquals(listOf(true, true), repository.savedExtraUnlocked)
        assertEquals(6, repository.savedLayers.last().size)
    }

    @Test
    fun granted_thenUndo_keepsUnlock() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)

        viewModel.onUndoClick()

        val state = viewModel.ready()
        assertEquals(5, state.project.layers.size)
        assertTrue(state.project.extraLayersUnlocked)
        assertEquals(10, state.layerLimit)
        assertFalse(state.layerUnlockNeeded)
        viewModel.onLayerAdd("Layer 6")
        assertEquals(6, viewModel.ready().project.layers.size)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun granted_thenAddToTen_noMoreAsk() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)

        for (n in 7..10) {
            assertFalse("no ask at ${n - 1}", viewModel.ready().layerUnlockNeeded)
            viewModel.onLayerAdd("Layer $n")
        }
        assertEquals(10, viewModel.ready().project.layers.size)
        assertFalse(viewModel.ready().layerUnlockNeeded)
        assertTrue(effects.isEmpty())

        viewModel.onLayerAdd("Layer 11")
        assertEquals(listOf(EditorEffect.ComingSoon), effects)
        assertEquals(10, viewModel.ready().project.layers.size)
    }

    @Test
    fun granted_whenAlreadyUnlocked_noSecondEvent() = runTest {
        repository.project = sampleLayersProject(extraLayers = 1, extraLayersUnlocked = true)
        val (viewModel, _) = newViewModel()
        val revision = viewModel.ready().revision

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)

        assertTrue(unlockEvents().isEmpty())
        assertTrue(logged("Layers already unlocked"))
        assertEquals(5, viewModel.ready().project.layers.size)
        assertEquals(revision, viewModel.ready().revision)
    }

    @Test
    fun granted_twice_oneEventOneLayer() = runTest {
        val (viewModel, _) = newViewModel()

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)
        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)

        assertEquals(6, viewModel.ready().project.layers.size)
        assertEquals(1, unlockEvents().size)
    }

    @Test
    fun otherProject_stillLocked() = runTest {
        val (first, _) = newViewModel()
        first.onExtraLayersGranted("Layer 6", adWatched = true)
        assertTrue(first.ready().project.extraLayersUnlocked)

        val other = FakeEditorRepository(sampleLayersProject(extraLayers = 1))
        val (second, _) = newViewModel(other)

        assertEquals(5, second.ready().layerLimit)
        assertTrue(second.ready().layerUnlockNeeded)
    }

    @Test
    fun layerUnlockNeeded_onlyAtFiveLocked() = runTest {
        repository.project = sampleLayersProject()
        assertFalse("4 layers", newViewModel().first.ready().layerUnlockNeeded)
        repository.project = sampleLayersProject(extraLayers = 1)
        assertTrue("5 layers, locked", newViewModel().first.ready().layerUnlockNeeded)
        repository.project = sampleLayersProject(extraLayers = 1, extraLayersUnlocked = true)
        assertFalse("5 layers, open", newViewModel().first.ready().layerUnlockNeeded)
    }

    @Test
    fun granted_notReady_ignored() = runTest {
        val repo = FakeEditorRepository(project = null)
        val (viewModel, _) = newViewModel(repo)
        val before = viewModel.uiState.value

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)

        assertEquals(before, viewModel.uiState.value)
        assertTrue(unlockEvents().isEmpty())
        assertTrue(logged("Layers unlock: not ready"))
        assertTrue(repo.savedExtraUnlocked.isEmpty())
    }

    /** The reward comes while the ad covers the screen and nothing collects the state (as T-023). */
    @Test
    fun grantWhileNotCollected_unlocksOnReturn() = runTest {
        val viewModel =
            EditorViewModel(
                handle(),
                repository,
                flags,
                analytics,
                logger,
                FakeSoundSource(),
                FakeVoiceRecorder(),
                FakeSoundPlayer(),
            )
        val first = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(viewModel.ready().layerUnlockNeeded)
        first.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)

        viewModel.onExtraLayersGranted("Layer 6", adWatched = true)
        runCurrent()
        assertEquals(listOf(true), repository.savedExtraUnlocked)

        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(viewModel.ready().project.extraLayersUnlocked)
        assertEquals(6, viewModel.ready().project.layers.size)
        assertEquals(1, unlockEvents().size)
    }
}
