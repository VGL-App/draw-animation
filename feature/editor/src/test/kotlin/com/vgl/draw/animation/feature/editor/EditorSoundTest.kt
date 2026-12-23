package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.data.MusicFile
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
 * The "Sound" sheet of [EditorViewModel] (plan T-032, section 4; spec editor, KB-13): [sampleProject], 48 frames at
 * 12 fps, opened on frame 12 (index 11) as the design. The recorder, the music source and the repository are fakes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorSoundTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val logger = RecordingAppLogger()
    private val source = FakeSoundSource()
    private val recorder = FakeVoiceRecorder()
    private val savedState = SavedStateHandle(
        mapOf("projectId" to SAMPLE_PROJECT_ID.value, "frame" to sampleFrameId(12).value),
    )

    private fun TestScope.newViewModel(
        editorRepository: EditorRepository = repository,
    ): Pair<EditorViewModel, List<EditorEffect>> {
        val viewModel = EditorViewModel(
            savedState,
            editorRepository,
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
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun TestScope.openSheet(): Pair<EditorViewModel, List<EditorEffect>> {
        val (viewModel, effects) = newViewModel()
        viewModel.onSoundOpen()
        runCurrent()
        return viewModel to effects
    }

    private val lofi = MusicFile.Ok("Lofi beat.mp3", "mp3", 4_000L, byteArrayOf(1, 2, 3))

    @Test
    fun soundRow_opensSoundSheet_closesMenu() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onSheetOpen(EditorSheet.MORE)
        viewModel.onSoundOpen()
        assertEquals(EditorSheet.SOUND, viewModel.ready().sheet)
        assertFalse(EditorEffect.ComingSoon in effects)
    }

    @Test
    fun music_click_sendsPickMusic() = runTest {
        val (viewModel, effects) = openSheet()
        viewModel.onMusicClick()
        assertEquals(listOf<EditorEffect>(EditorEffect.PickMusic), effects)
    }

    @Test
    fun musicPicked_copiesAndAddsClip() = runTest {
        source.answer = lofi
        val (viewModel, _) = openSheet()
        viewModel.onMusicPicked("content://media/1")
        advanceUntilIdle()

        assertEquals(listOf("content://media/1"), source.reads)
        val (clip, bytes) = repository.addedSounds.single()
        assertEquals(SoundType.MUSIC, clip.type)
        assertEquals("Lofi beat.mp3", clip.title)
        assertEquals("mp3", clip.fileExtension)
        assertNull(clip.startFrameId)
        assertEquals(4_000L, clip.durationMillis)
        assertNull(clip.effectSource)
        assertArrayEquals(byteArrayOf(1, 2, 3), bytes)
        assertEquals(listOf(clip), viewModel.ready().project.sounds)
        assertFalse(viewModel.ready().soundBusy)
    }

    /**
     * The system may stop the app while the picker is open: the answer then comes to a new view model whose project is
     * still opening. The music waits for the project and is added once (review of RUN-20261221-01, point 2).
     */
    @Test
    fun musicPicked_whileProjectOpens_isAddedOnceReady() = runTest {
        source.answer = lofi
        val gate = CompletableDeferred<Unit>()
        val slow = object : EditorRepository by repository {
            override suspend fun open(id: ProjectId): Project? {
                gate.await()
                return repository.open(id)
            }
        }
        val (viewModel, _) = newViewModel(slow)
        assertEquals(EditorUiState.Loading, viewModel.uiState.value)
        viewModel.onMusicPicked("content://media/1")
        advanceUntilIdle()
        assertTrue("nothing is added before the project is open", repository.addedSounds.isEmpty())

        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(listOf("content://media/1"), source.reads)
        val (clip, _) = repository.addedSounds.single()
        assertEquals("Lofi beat.mp3", clip.title)
        assertEquals(listOf(clip), viewModel.ready().project.sounds)
        assertFalse(viewModel.ready().soundBusy)

        // Used up: opening again adds nothing more.
        viewModel.open()
        advanceUntilIdle()
        assertEquals(1, repository.addedSounds.size)
    }

    @Test
    fun musicPicked_null_changesNothing() = runTest {
        source.answer = lofi
        val (viewModel, effects) = openSheet()
        viewModel.onMusicPicked(null)
        advanceUntilIdle()
        assertTrue(source.reads.isEmpty())
        assertTrue(repository.addedSounds.isEmpty())
        assertTrue(effects.isEmpty())
        assertTrue(viewModel.ready().project.sounds.isEmpty())
    }

    @Test
    fun musicPicked_busyWhileCopying() = runTest {
        source.answer = lofi
        source.hold()
        val (viewModel, effects) = openSheet()
        viewModel.onMusicPicked("content://media/1")
        runCurrent()
        assertTrue(viewModel.ready().soundBusy)
        // While busy, "Music" and "Record" do nothing.
        viewModel.onMusicClick()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        assertTrue(effects.isEmpty())
        assertEquals(0, recorder.starts)
        source.release()
        advanceUntilIdle()
        assertFalse(viewModel.ready().soundBusy)
    }

    @Test
    fun musicPicked_tooLarge_showsError() = runTest {
        source.answer = MusicFile.TooLarge
        val (viewModel, effects) = openSheet()
        viewModel.onMusicPicked("content://media/1")
        advanceUntilIdle()
        assertEquals(listOf<EditorEffect>(EditorEffect.SoundFailed(SoundFailure.TOO_LARGE)), effects)
        assertTrue(repository.addedSounds.isEmpty())
        assertFalse(viewModel.ready().soundBusy)
    }

    @Test
    fun musicPicked_notAudio_showsError() = runTest {
        source.answer = MusicFile.NotAudio
        val (viewModel, effects) = openSheet()
        viewModel.onMusicPicked("content://media/1")
        advanceUntilIdle()
        assertEquals(listOf<EditorEffect>(EditorEffect.SoundFailed(SoundFailure.NOT_AUDIO)), effects)
        source.answer = MusicFile.Unreadable
        viewModel.onMusicPicked("content://media/2")
        advanceUntilIdle()
        assertEquals(EditorEffect.SoundFailed(SoundFailure.UNREADABLE), effects.last())
        assertTrue(repository.addedSounds.isEmpty())
    }

    @Test
    fun musicPicked_saveFailed_showsError_projectUnchanged() = runTest {
        source.answer = lofi
        repository.addSoundOutcomes += SaveOutcome.NO_SPACE
        repository.addSoundOutcomes += SaveOutcome.FAILED
        val (viewModel, effects) = openSheet()
        viewModel.onMusicPicked("content://media/1")
        advanceUntilIdle()
        viewModel.onMusicPicked("content://media/1")
        advanceUntilIdle()
        assertEquals(
            listOf<EditorEffect>(
                EditorEffect.SoundFailed(SoundFailure.NO_SPACE),
                EditorEffect.SoundFailed(SoundFailure.SAVE_FAILED),
            ),
            effects,
        )
        assertTrue(viewModel.ready().project.sounds.isEmpty())
        assertFalse(viewModel.ready().soundBusy)
    }

    @Test
    fun musicPicked_logsNoTitle() = runTest {
        source.answer = lofi
        val (viewModel, _) = openSheet()
        viewModel.onMusicPicked("content://media/secret-42")
        advanceUntilIdle()
        assertTrue("a line about the sound", logger.entries.any { it.message.startsWith("Sound:") })
        assertFalse(logger.entries.any { "Lofi" in it.message || "secret-42" in it.message })
    }

    @Test
    fun record_noPermission_requestsPermission() = runTest {
        val (viewModel, effects) = openSheet()
        viewModel.onRecordClick(hasPermission = false, name = "Voice 1")
        assertEquals(listOf<EditorEffect>(EditorEffect.RequestMicPermission), effects)
        assertEquals(0, recorder.starts)
        assertNull(viewModel.ready().recording)
    }

    @Test
    fun record_withPermission_startsAtOnce() = runTest {
        val (viewModel, effects) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        assertEquals(1, recorder.starts)
        assertTrue(effects.isEmpty())
        assertEquals(VoiceRecording(sampleFrameId(12), "Voice 1"), viewModel.ready().recording)
    }

    @Test
    fun permissionGranted_startsRecording_atCurrentFrame() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = false, name = "Voice 1")
        viewModel.onMicPermissionResult(granted = true, canAskAgain = true)
        assertEquals(1, recorder.starts)
        assertEquals(sampleFrameId(12), viewModel.ready().recording?.startFrameId)
        assertEquals("Voice 1", viewModel.ready().recording?.name)
    }

    @Test
    fun permissionGranted_afterSheetClosed_doesNotRecord() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = false, name = "Voice 1")
        viewModel.onSheetDismiss()
        viewModel.onMicPermissionResult(granted = true, canAskAgain = true)
        assertEquals(0, recorder.starts)
        assertNull(viewModel.ready().recording)
    }

    @Test
    fun stop_savesVoice_fromStartFrame() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onFrameClick(19)
        runCurrent()
        viewModel.onStopRecording()
        advanceUntilIdle()

        assertEquals(1, recorder.stops)
        val (clip, bytes) = repository.addedSounds.single()
        assertEquals(SoundType.VOICE, clip.type)
        assertEquals("Voice 1", clip.title)
        assertEquals("m4a", clip.fileExtension)
        assertEquals(sampleFrameId(12), clip.startFrameId)
        assertEquals(1_500L, clip.durationMillis)
        assertArrayEquals(byteArrayOf(4, 2), bytes)
        assertEquals(listOf(clip), viewModel.ready().project.sounds)
        assertNull(viewModel.ready().recording)
        assertFalse(viewModel.ready().soundBusy)
        assertTrue(logger.entries.any { it.message == "Sound: voice added ms=1500" })
    }

    @Test
    fun stopReturnsNull_savesNothing() = runTest {
        recorder.voice = null
        val (viewModel, effects) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onStopRecording()
        advanceUntilIdle()
        assertEquals(1, recorder.stops)
        assertTrue(repository.addedSounds.isEmpty())
        assertEquals(listOf<EditorEffect>(EditorEffect.SoundFailed(SoundFailure.RECORD_FAILED)), effects)
        assertNull(viewModel.ready().recording)
    }

    @Test
    fun stop_newFrameNotSavedYet_savesFramesFirst() = runTest {
        val (viewModel, _) = openSheet()
        // Frame 49, added after the last saving: `project.json` does not have it yet.
        viewModel.onFrameClick(47)
        runCurrent()
        viewModel.onAddFrame()
        // Not idle: the timer of the autosave would write the frames before the recording.
        runCurrent()
        assertEquals(49, viewModel.ready().project.frames.size)
        val added = viewModel.ready().project.frames[viewModel.ready().frameIndex].id
        repository.calls.clear()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onStopRecording()
        advanceUntilIdle()
        assertEquals(listOf("frames", "sound"), repository.calls.filter { it == "frames" || it == "sound" })
        assertEquals(added, repository.addedSounds.single().first.startFrameId)
    }

    @Test
    fun recording_clockAdvances() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        advanceTimeBy(2_001L)
        val elapsed = checkNotNull(viewModel.ready().recording).elapsedMillis
        assertTrue("elapsed $elapsed", elapsed in 1_750L..2_000L)
        viewModel.onStopRecording()
        // Nothing keeps running once stopped: advanceUntilIdle ends.
        advanceUntilIdle()
        assertNull(viewModel.ready().recording)
    }

    @Test
    fun recording_maxDuration_savesVoice() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        recorder.reachLimit()
        advanceUntilIdle()
        assertEquals(1, recorder.stops)
        assertEquals(1, repository.addedSounds.size)
        assertNull(viewModel.ready().recording)
    }

    @Test
    fun recorderStartFails_showsRecordFailed() = runTest {
        recorder.startWorks = false
        val (viewModel, effects) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        assertEquals(listOf<EditorEffect>(EditorEffect.SoundFailed(SoundFailure.RECORD_FAILED)), effects)
        assertNull(viewModel.ready().recording)
    }

    @Test
    fun permissionDenied_showsMicNeeded_musicStillEnabled() = runTest {
        val (viewModel, effects) = openSheet()
        viewModel.onRecordClick(hasPermission = false, name = "Voice 1")
        viewModel.onMicPermissionResult(granted = false, canAskAgain = true)
        assertEquals(listOf(EditorEffect.RequestMicPermission, EditorEffect.MicNeeded), effects)
        assertEquals(MicAccess.DENIED, viewModel.ready().micAccess)
        assertFalse(viewModel.ready().soundBusy)
        assertFalse(viewModel.ready().showMicSettings)
        // Refused once: "Record" asks again; "Music" still opens the picker.
        viewModel.onRecordClick(hasPermission = false, name = "Voice 1")
        assertEquals(EditorEffect.RequestMicPermission, effects.last())
        viewModel.onMusicClick()
        assertEquals(EditorEffect.PickMusic, effects.last())
    }

    @Test
    fun permissionBlocked_recordShowsSettingsCard() = runTest {
        val (viewModel, effects) = openSheet()
        viewModel.onRecordClick(hasPermission = false, name = "Voice 1")
        viewModel.onMicPermissionResult(granted = false, canAskAgain = false)
        assertEquals(MicAccess.BLOCKED, viewModel.ready().micAccess)
        assertFalse(viewModel.ready().showMicSettings)
        val before = effects.size

        viewModel.onRecordClick(hasPermission = false, name = "Voice 1")
        assertTrue(viewModel.ready().showMicSettings)
        assertEquals("no new question", before, effects.size)

        viewModel.onOpenMicSettings()
        assertEquals(EditorEffect.OpenAppSettings, effects.last())
        viewModel.onMicSettingsReturn(hasPermission = false)
        assertTrue(viewModel.ready().showMicSettings)
        viewModel.onMicSettingsReturn(hasPermission = true)
        assertFalse(viewModel.ready().showMicSettings)
        assertEquals(MicAccess.UNKNOWN, viewModel.ready().micAccess)
        // Back from the settings with the permission: "Record" records.
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        assertEquals(1, recorder.starts)
    }

    @Test
    fun permissionRevokedAfterGrant_asksAgain() = runTest {
        val (viewModel, effects) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onStopRecording()
        advanceUntilIdle()
        viewModel.onRecordClick(hasPermission = false, name = "Voice 2")
        assertEquals(EditorEffect.RequestMicPermission, effects.last())
        assertEquals(1, recorder.starts)
    }

    @Test
    fun secondVoice_isNamedByTheScreen() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onStopRecording()
        advanceUntilIdle()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 2")
        viewModel.onStopRecording()
        advanceUntilIdle()
        assertEquals(listOf("Voice 1", "Voice 2"), repository.addedSounds.map { it.first.title })
    }

    @Test
    fun closeSheetWhileRecording_savesVoice() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onSheetDismiss()
        advanceUntilIdle()
        assertEquals(1, recorder.stops)
        assertEquals(1, repository.addedSounds.size)
        assertNull(viewModel.ready().sheet)
        assertNull(viewModel.ready().recording)
    }

    @Test
    fun deleteStartFrameWhileRecording_movesToPreviousFrame() = runTest {
        // The same rule as for a sound already saved (SoundPlacement.reattach): the frame before, not the open one.
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onFrameLongPress(SAMPLE_FRAME_INDEX)
        viewModel.onFramesDelete()
        runCurrent()
        assertEquals(47, viewModel.ready().project.frames.size)
        assertEquals(sampleFrameId(11), viewModel.ready().recording?.startFrameId)
        viewModel.onStopRecording()
        advanceUntilIdle()
        assertEquals(sampleFrameId(11), repository.addedSounds.single().first.startFrameId)
    }

    @Test
    fun deleteStartFrameWhileStopping_movesToPreviousFrame() = runTest {
        // After "Stop" the recording is no longer in the state, but the recorder still reads its file: a frame deleted
        // meanwhile moves the voice by the same rule, to the frame before, not to the frame open (plan T-032, review).
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        recorder.holdStop()
        viewModel.onStopRecording()
        runCurrent()
        assertTrue("still saving", repository.addedSounds.isEmpty())
        // Another frame open (frame 30), then frame 12 deleted: the frame open is not the frame before.
        viewModel.onFrameClick(29)
        runCurrent()
        viewModel.onFrameLongPress(SAMPLE_FRAME_INDEX)
        viewModel.onFramesDelete()
        runCurrent()
        assertEquals(47, viewModel.ready().project.frames.size)
        assertEquals(sampleFrameId(30), viewModel.ready().project.frames[viewModel.ready().frameIndex].id)
        recorder.releaseStop()
        advanceUntilIdle()
        assertEquals(sampleFrameId(11), repository.addedSounds.single().first.startFrameId)
    }

    @Test
    fun configurationChange_whileRecording_keepsRecording() = runTest {
        // A rotation or a fold stops the activity, not the view model: the recording goes on, what is drawn is saved.
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onBackground(changingConfigurations = true)
        advanceTimeBy(1_000L)
        assertEquals(0, recorder.stops)
        assertTrue(repository.addedSounds.isEmpty())
        assertEquals("Voice 1", viewModel.ready().recording?.name)
        // Control: going to the background for real stops and keeps it.
        viewModel.onBackground(changingConfigurations = false)
        advanceUntilIdle()
        assertEquals(1, recorder.stops)
        assertEquals(1, repository.addedSounds.size)
    }

    @Test
    fun background_whileRecording_savesVoice() = runTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        viewModel.onBackground()
        advanceUntilIdle()
        assertEquals(1, recorder.stops)
        assertEquals(1, repository.addedSounds.size)
        assertNull(viewModel.ready().recording)
        // The sheet stays open, ready to record again.
        assertEquals(EditorSheet.SOUND, viewModel.ready().sheet)
    }

    @Test
    fun screenLeftWhileCopyingMusic_stillAddsIt() = runTest {
        // Leaving the screen while the music is copied does not cut the copy half way: no file is left without its
        // line in project.json (plan T-032, review).
        source.answer = lofi
        source.hold()
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer {
                EditorViewModel(
                    savedState,
                    repository,
                    FakeFeatureFlags(),
                    RecordingAnalytics(),
                    logger,
                    source,
                    recorder,
                    FakeSoundPlayer(),
                )
            }
        }
        val viewModel = ViewModelProvider.create(store, factory)[EditorViewModel::class]
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.onSoundOpen()
        viewModel.onMusicPicked("content://media/1")
        runCurrent()
        store.clear()
        source.release()
        advanceUntilIdle()
        assertEquals(1, repository.addedSounds.size)
    }

    @Test
    fun onCleared_whileRecording_cancels() = runTest {
        // In a store, as navigation keeps it: clearing the store clears the view model.
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer {
                EditorViewModel(
                    savedState,
                    repository,
                    FakeFeatureFlags(),
                    RecordingAnalytics(),
                    logger,
                    source,
                    recorder,
                    FakeSoundPlayer(),
                )
            }
        }
        val viewModel = ViewModelProvider.create(store, factory)[EditorViewModel::class]
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        viewModel.onSoundOpen()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        assertEquals(1, recorder.starts)
        store.clear()
        advanceUntilIdle()
        assertEquals(1, recorder.cancels)
        assertEquals(0, recorder.stops)
        assertTrue(repository.addedSounds.isEmpty())
    }

    @Test
    fun deleteVoiceStartFrame_rowMovesToPreviousFrame() = runTest {
        repository.project = sampleProject(sounds = listOf(sampleVoice(startFrame = 8)))
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(7)
        runCurrent()
        viewModel.onFrameLongPress(7)
        viewModel.onFramesDelete()
        advanceUntilIdle()
        val voice = viewModel.ready().project.sounds.single()
        assertEquals(sampleFrameId(7), voice.startFrameId)
    }

    @Test
    fun effects_click_opensBasicSet_notComingSoon() = runTest {
        // Plan T-033, section 3.5: "Effects" opens the basic set in the sheet instead of "Coming soon".
        val (viewModel, effects) = openSheet()
        viewModel.onEffectsClick()
        advanceUntilIdle()
        assertTrue(effects.none { it == EditorEffect.ComingSoon })
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
        assertEquals(EditorSheet.SOUND, viewModel.ready().sheet)
    }

    @Test
    fun savedSheet_reopensSound_notRecording() = runTest {
        savedState["sheet"] = EditorSheet.SOUND.name
        val (viewModel, _) = newViewModel()
        assertEquals(EditorSheet.SOUND, viewModel.ready().sheet)
        assertNull(viewModel.ready().recording)
    }
}
