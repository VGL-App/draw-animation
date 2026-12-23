package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.EffectSource
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.feature.editor.data.EffectSetFailure
import com.vgl.draw.animation.feature.editor.data.EffectSetResult
import com.vgl.draw.animation.feature.editor.data.MusicFile
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The basic set of effects in the "Sound" sheet of [EditorViewModel] (plan T-033, section 4; spec editor, KB-13):
 * [sampleProject], 48 frames at 12 fps, opened on frame 12 (index 11). The library of effects is a fake that answers
 * the first three effects of the sample index.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorEffectsTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val logger = RecordingAppLogger()
    private val library = FakeSoundEffectLibrary()
    private val source = FakeSoundSource(effects = library)
    private val recorder = FakeVoiceRecorder()
    private val savedState = SavedStateHandle(
        mapOf("projectId" to SAMPLE_PROJECT_ID.value, "frame" to sampleFrameId(12).value),
    )

    private fun TestScope.openSheet(): Pair<EditorViewModel, List<EditorEffect>> {
        val viewModel = EditorViewModel(
            savedState,
            repository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            logger,
            source,
            recorder,
            FakeSoundPlayer(),
        )
        val effects = mutableListOf<EditorEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        viewModel.onSoundOpen()
        runCurrent()
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    @Test
    fun effectsClick_showsLoading_thenTheSet() = runTest {
        val (viewModel, effects) = openSheet()
        library.hold()

        viewModel.onEffectsClick()
        runCurrent()
        assertEquals(EffectsPanel.Loading, viewModel.ready().effects)

        library.release()
        advanceUntilIdle()
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
        assertEquals(1, library.loads)
        assertTrue(effects.none { it == EditorEffect.ComingSoon })
        assertTrue(repository.addedSounds.isEmpty())
    }

    @Test
    fun effectsUnavailable_showsFailed_musicAndRecordStillWork() = runTest {
        library.answer = EffectSetResult.Unavailable(EffectSetFailure.NETWORK)
        val (viewModel, effects) = openSheet()

        viewModel.onEffectsClick()
        advanceUntilIdle()
        assertEquals(EffectsPanel.Failed, viewModel.ready().effects)
        assertFalse(viewModel.ready().soundBusy)
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message.contains("NETWORK") })

        viewModel.onMusicClick()
        runCurrent()
        assertTrue(EditorEffect.PickMusic in effects)
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        runCurrent()
        assertEquals(1, recorder.starts)
    }

    @Test
    fun retry_afterFailure_loadsAgain_showsTheSet() = runTest {
        library.answers += EffectSetResult.Unavailable(EffectSetFailure.MISSING)
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        assertEquals(EffectsPanel.Failed, viewModel.ready().effects)

        viewModel.onEffectsRetry()
        advanceUntilIdle()

        assertEquals(2, library.loads)
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
    }

    @Test
    fun effectsClick_again_whenFailed_retries_whenReady_doesNothing() = runTest {
        library.answers += EffectSetResult.Unavailable(EffectSetFailure.OTHER)
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()

        viewModel.onEffectsClick()
        advanceUntilIdle()
        assertEquals(2, library.loads)
        assertTrue(viewModel.ready().effects is EffectsPanel.Ready)

        viewModel.onEffectsClick()
        advanceUntilIdle()
        assertEquals(2, library.loads)
    }

    @Test
    fun effectPicked_addsEffectAtOpenFrame_backToSounds() = runTest {
        val (viewModel, effects) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()

        viewModel.onEffectPicked("boing")
        advanceUntilIdle()

        val (clip, bytes) = repository.addedSounds.single()
        assertEquals(SoundType.EFFECT, clip.type)
        assertEquals("Boing", clip.title)
        assertEquals("m4a", clip.fileExtension)
        assertEquals(sampleFrameId(12), clip.startFrameId)
        assertEquals(620L, clip.durationMillis)
        assertEquals(EffectSource(packId = "basic", soundId = "boing"), clip.effectSource)
        assertArrayEquals(byteArrayOf(7, 7), bytes)
        assertEquals(listOf(clip), viewModel.ready().project.sounds)
        assertNull(viewModel.ready().effects)
        assertFalse(viewModel.ready().soundBusy)
        assertTrue(effects.none { it is EditorEffect.SoundFailed })
    }

    @Test
    fun effectPicked_atAnotherFrame_startsThere() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        viewModel.onFrameClick(29)
        advanceUntilIdle()

        viewModel.onEffectPicked("pop")
        advanceUntilIdle()

        assertEquals(sampleFrameId(30), repository.addedSounds.single().first.startFrameId)
    }

    @Test
    fun effectPicked_saveFails_saysSo_projectUnchanged_listStays() = runTest {
        repository.addSoundOutcomes += SaveOutcome.NO_SPACE
        val (viewModel, effects) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()

        viewModel.onEffectPicked("boing")
        advanceUntilIdle()

        assertEquals(listOf<EditorEffect>(EditorEffect.SoundFailed(SoundFailure.NO_SPACE)), effects)
        assertTrue(viewModel.ready().project.sounds.isEmpty())
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
        assertFalse(viewModel.ready().soundBusy)
    }

    @Test
    fun effectPicked_bytesUnreadable_showsFailed_addsNothing() = runTest {
        library.bytes.remove("boing")
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()

        viewModel.onEffectPicked("boing")
        advanceUntilIdle()

        assertTrue(repository.addedSounds.isEmpty())
        assertEquals(EffectsPanel.Failed, viewModel.ready().effects)
        assertFalse(viewModel.ready().soundBusy)
    }

    /** The frame tapped at was deleted while the file was read: the frame before it, as for every sound (T-032). */
    @Test
    fun effectPicked_startFrameDeletedWhileReading_movesToPreviousFrame() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        library.holdBytes()
        viewModel.onEffectPicked("boing")
        runCurrent()

        viewModel.onFrameLongPress(SAMPLE_FRAME_INDEX)
        viewModel.onFramesDelete()
        runCurrent()
        assertEquals(47, viewModel.ready().project.frames.size)
        library.releaseBytes()
        advanceUntilIdle()

        assertEquals(sampleFrameId(11), repository.addedSounds.single().first.startFrameId)
    }

    /** The sheet closed while the file was read: the failure does not bring the panel back (second review). */
    @Test
    fun effectPicked_bytesUnreadable_afterSheetClosed_staysClosed() = runTest {
        library.bytes.remove("boing")
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        library.holdBytes()
        viewModel.onEffectPicked("boing")
        runCurrent()
        // The control: the list was open and the file was being read when the sheet closed.
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
        assertTrue(viewModel.ready().soundBusy)

        viewModel.onSheetDismiss()
        library.releaseBytes()
        advanceUntilIdle()

        assertNull(viewModel.ready().sheet)
        assertNull(viewModel.ready().effects)
        assertFalse(viewModel.ready().soundBusy)
        viewModel.onSoundOpen()
        runCurrent()
        assertNull("the sheet opens on the sounds", viewModel.ready().effects)
    }

    @Test
    fun effectPicked_unknownOrBeforeTheSet_doesNothing() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectPicked("boing")
        advanceUntilIdle()
        library.hold()
        viewModel.onEffectsClick()
        runCurrent()
        viewModel.onEffectPicked("boing")
        library.release()
        advanceUntilIdle()

        viewModel.onEffectPicked("not-in-the-set")
        advanceUntilIdle()

        assertTrue(repository.addedSounds.isEmpty())
    }

    @Test
    fun effectPicked_twiceAtOnce_addsOnce() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()

        viewModel.onEffectPicked("boing")
        viewModel.onEffectPicked("pop")
        advanceUntilIdle()

        assertEquals(listOf("Boing"), repository.addedSounds.map { it.first.title })
    }

    /**
     * The first file is still being read, as on a device: the second tap is dropped by `soundBusy`, not by a list
     * already closed (review of RUN-20261221-01, point 1).
     */
    @Test
    fun effectPicked_secondTapWhileReading_addsOnce() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        library.holdBytes()

        viewModel.onEffectPicked("boing")
        runCurrent()
        assertTrue(viewModel.ready().soundBusy)
        assertTrue("the list is still open", viewModel.ready().effects is EffectsPanel.Ready)
        viewModel.onEffectPicked("pop")
        runCurrent()
        library.releaseBytes()
        advanceUntilIdle()

        assertEquals(listOf("Boing"), repository.addedSounds.map { it.first.title })
    }

    /** Music added over the error or the list of effects shows at once (review of RUN-20261221-01, point 2). */
    @Test
    fun musicAdded_whileEffectsShow_backToSounds() = runTest {
        source.answer = MusicFile.Ok("Lofi beat.mp3", "mp3", 4_000L, byteArrayOf(1))
        library.answers += EffectSetResult.Unavailable(EffectSetFailure.MISSING)
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        assertEquals(EffectsPanel.Failed, viewModel.ready().effects)

        viewModel.onMusicPicked("content://media/1")
        advanceUntilIdle()
        assertEquals(listOf("Lofi beat.mp3"), viewModel.ready().project.sounds.map { it.title })
        assertNull("the sounds show, the music among them", viewModel.ready().effects)
        assertEquals(EditorSheet.SOUND, viewModel.ready().sheet)

        // Music that could not be added leaves the list as it is.
        viewModel.onEffectsClick()
        advanceUntilIdle()
        source.answer = MusicFile.NotAudio
        viewModel.onMusicPicked("content://media/2")
        advanceUntilIdle()
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
    }

    @Test
    fun voiceAdded_whileEffectsShow_backToSounds() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        runCurrent()
        assertEquals(1, recorder.starts)
        assertTrue("the list stays while recording", viewModel.ready().effects is EffectsPanel.Ready)

        viewModel.onStopRecording()
        advanceUntilIdle()
        assertEquals(listOf("Voice 1"), viewModel.ready().project.sounds.map { it.title })
        assertNull(viewModel.ready().effects)
        assertEquals(EditorSheet.SOUND, viewModel.ready().sheet)
    }

    @Test
    fun effectPicked_whileRecording_doesNothing() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        runCurrent()
        assertTrue(viewModel.ready().recording != null)

        viewModel.onEffectPicked("boing")
        runCurrent()

        assertTrue(repository.addedSounds.isEmpty())
        assertFalse(viewModel.ready().soundBusy)
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
    }

    @Test
    fun effectPicked_newFrameNotSavedYet_savesFramesFirst() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        viewModel.onFrameClick(47)
        runCurrent()
        viewModel.onAddFrame()
        // Not idle: the timer of the autosave would write the frames before the effect.
        runCurrent()
        val added = viewModel.ready().project.frames[viewModel.ready().frameIndex].id
        repository.calls.clear()

        viewModel.onEffectPicked("boing")
        advanceUntilIdle()

        assertEquals(listOf("frames", "sound"), repository.calls.filter { it == "frames" || it == "sound" })
        assertEquals(added, repository.addedSounds.single().first.startFrameId)
    }

    @Test
    fun back_returnsToSounds_sheetStaysOpen() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()

        viewModel.onEffectsBack()

        assertNull(viewModel.ready().effects)
        assertEquals(EditorSheet.SOUND, viewModel.ready().sheet)
    }

    @Test
    fun sheetClosedWhileLoading_resultDropped_reopensOnSounds() = runTest {
        val (viewModel, _) = openSheet()
        library.hold()
        viewModel.onEffectsClick()
        runCurrent()

        viewModel.onSheetDismiss()
        library.release()
        advanceUntilIdle()
        assertNull(viewModel.ready().effects)
        assertNull(viewModel.ready().sheet)

        viewModel.onSoundOpen()
        runCurrent()
        assertNull(viewModel.ready().effects)
    }

    @Test
    fun backWhileLoading_resultDropped() = runTest {
        val (viewModel, _) = openSheet()
        library.hold()
        viewModel.onEffectsClick()
        runCurrent()

        viewModel.onEffectsBack()
        library.release()
        advanceUntilIdle()

        assertNull(viewModel.ready().effects)
    }

    /**
     * Leaving the screen while the effect is read and copied does not cut the copy half way: no file is left without
     * its line in project.json (as screenLeftWhileCopyingMusic_stillAddsIt of T-032).
     */
    @Test
    fun screenLeftWhileAddingEffect_stillAddsIt() = runTest {
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer {
                EditorViewModel(
                    savedState,
                    repository,
                    FakeFeatureFlags(),
                    RecordingAnalytics(),
                    logger,
                    FakeSoundSource(effects = library),
                    recorder,
                    FakeSoundPlayer(),
                )
            }
        }
        val viewModel = ViewModelProvider.create(store, factory)[EditorViewModel::class]
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.onSoundOpen()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        library.holdBytes()
        viewModel.onEffectPicked("boing")
        runCurrent()

        store.clear()
        library.releaseBytes()
        advanceUntilIdle()

        assertEquals(listOf("Boing"), repository.addedSounds.map { it.first.title })
    }

    @Test
    fun effectAdded_logsWithoutTitle() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        viewModel.onEffectPicked("boing")
        advanceUntilIdle()

        assertTrue(logger.entries.any { it.level == LogLevel.INFO && it.message.startsWith("Sound: effect added") })
        assertTrue(logger.entries.none { it.message.contains("Boing") })
    }
}
