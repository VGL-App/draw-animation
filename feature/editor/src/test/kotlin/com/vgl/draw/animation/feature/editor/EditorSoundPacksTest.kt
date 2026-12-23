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
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.EVENT_SOUND_PACK_UNLOCK_REWARDED
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.PRO_UNLOCK_MILLIS
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.STOP_TIMEOUT_MILLIS
import com.vgl.draw.animation.feature.editor.data.EffectPack
import com.vgl.draw.animation.feature.editor.data.EffectSetFailure
import com.vgl.draw.animation.feature.editor.data.EffectSetResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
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
 * The effect packs of the "Sound" sheet in [EditorViewModel] (plan T-034, section 4; spec editor, KB-14):
 * [sampleProject] opened on frame 12, a library of effects in memory, and a wall clock the test moves
 * ([FakeEditorRepository.now]). Every test runs through [packTest], which moves the clock past every end at the end, so
 * the timer of the packs stops. No test calls `advanceUntilIdle()` while the packs are open: the timer waits 24 hours.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorSoundPacksTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val library = FakeSoundEffectLibrary()
    private val source = FakeSoundSource(effects = library)
    private val recorder = FakeVoiceRecorder()
    private val savedState = SavedStateHandle(
        mapOf("projectId" to SAMPLE_PROJECT_ID.value, "frame" to sampleFrameId(12).value),
    )

    private fun newViewModel() = EditorViewModel(
        savedState,
        repository,
        FakeFeatureFlags(),
        analytics,
        logger,
        source,
        recorder,
        FakeSoundPlayer(),
    )

    /** A view model collected as the screen does, with the "Sound" sheet open. */
    private fun TestScope.openSheet(): Pair<EditorViewModel, List<EditorEffect>> {
        val viewModel = newViewModel()
        val effects = mutableListOf<EditorEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        viewModel.onSoundOpen()
        runCurrent()
        return viewModel to effects
    }

    private fun packTest(block: suspend TestScope.() -> Unit) = runTest {
        try {
            block()
        } finally {
            repository.now = Long.MAX_VALUE / 2
            advanceTimeBy(PRO_UNLOCK_MILLIS)
        }
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun rewardEvents() = analytics.events.filter { it.name == EVENT_SOUND_PACK_UNLOCK_REWARDED }

    /** Taps the locked [pack], lets the check end and the reward come: the list of [pack] shows. */
    private fun TestScope.unlockThrough(viewModel: EditorViewModel, pack: EffectPack = EffectPack.CARTOON) {
        viewModel.onLockedPackClick(pack)
        runCurrent()
        viewModel.onSoundPacksGranted(true)
        runCurrent()
    }

    @Test
    fun lockedPack_checksR2First_thenInvites() = packTest {
        val (viewModel, effects) = openSheet()
        assertFalse(viewModel.ready().packsUnlocked)
        val gate = library.holdCheck()

        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()
        assertEquals(PackOffer(EffectPack.CARTOON, PackOfferStep.CHECKING), viewModel.ready().packOffer)

        gate.complete(Unit)
        runCurrent()
        assertEquals(PackOffer(EffectPack.CARTOON, PackOfferStep.INVITE), viewModel.ready().packOffer)
        assertEquals(1, library.packChecks)
        assertTrue("no file of a pack before the ad", library.packLoads.isEmpty())
        assertEquals(0, library.loads)
        assertFalse(viewModel.ready().packsUnlocked)
        assertTrue(effects.none { it == EditorEffect.ComingSoon })
    }

    @Test
    fun packsNotOnR2_noInvite_retryInvites() = packTest {
        library.packsProblem = EffectSetFailure.MISSING
        val (viewModel, _) = openSheet()

        viewModel.onLockedPackClick(EffectPack.AMBIENCE)
        runCurrent()
        assertEquals(PackOffer(EffectPack.AMBIENCE, PackOfferStep.UNAVAILABLE), viewModel.ready().packOffer)
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message.contains("MISSING") })

        // The files are on R2 now: "Try again" asks again and invites.
        library.packsProblem = null
        viewModel.onLockedPackClick(EffectPack.AMBIENCE)
        runCurrent()
        assertEquals(PackOffer(EffectPack.AMBIENCE, PackOfferStep.INVITE), viewModel.ready().packOffer)
        assertEquals(2, library.packChecks)
        assertTrue(library.packLoads.isEmpty())
    }

    @Test
    fun secondPackTappedWhileChecking_lastOneWins() = packTest {
        val (viewModel, _) = openSheet()
        val firstGate = library.holdCheck()
        val secondGate = library.holdCheck()

        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()
        // The second tap finds the files missing; the first check would answer that they are there.
        library.packsProblem = EffectSetFailure.NETWORK
        viewModel.onLockedPackClick(EffectPack.AMBIENCE)
        runCurrent()
        assertEquals(PackOffer(EffectPack.AMBIENCE, PackOfferStep.CHECKING), viewModel.ready().packOffer)

        // The later check ends first, then the earlier one: the earlier answer must not replace the later.
        secondGate.complete(Unit)
        runCurrent()
        firstGate.complete(Unit)
        runCurrent()
        assertEquals(PackOffer(EffectPack.AMBIENCE, PackOfferStep.UNAVAILABLE), viewModel.ready().packOffer)
    }

    @Test
    fun sheetClosedWhileChecking_offerDropped() = packTest {
        val (viewModel, _) = openSheet()
        val gate = library.holdCheck()
        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()
        // Control: the check runs, so the test fails for the right reason before the code is there.
        assertEquals(PackOffer(EffectPack.CARTOON, PackOfferStep.CHECKING), viewModel.ready().packOffer)

        viewModel.onSheetDismiss()
        runCurrent()
        gate.complete(Unit)
        runCurrent()
        assertNull(viewModel.ready().packOffer)

        // Opened again, the sheet shows no card until a pack is tapped again.
        viewModel.onSoundOpen()
        runCurrent()
        assertNull(viewModel.ready().packOffer)
        assertNull(viewModel.ready().openPack)
    }

    @Test
    fun lockedPack_whileRecording_offersNothing() = packTest {
        val (viewModel, _) = openSheet()
        viewModel.onRecordClick(hasPermission = true, name = "Voice 1")
        runCurrent()
        assertTrue(viewModel.ready().recording != null)

        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()
        assertNull(viewModel.ready().packOffer)
        assertEquals(0, library.packChecks)

        // Control: once the recording stops, the same tap invites.
        viewModel.onStopRecording()
        runCurrent()
        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()
        assertEquals(PackOffer(EffectPack.CARTOON, PackOfferStep.INVITE), viewModel.ready().packOffer)
    }

    @Test
    fun granted_opensEveryPack24Hours_showsTheOneTapped() = packTest {
        repository.now = 5_000_000
        val (viewModel, _) = openSheet()
        viewModel.onLockedPackClick(EffectPack.AMBIENCE)
        runCurrent()

        viewModel.onSoundPacksGranted(true)
        runCurrent()

        assertEquals(listOf(5_000_000L), repository.packUnlockWrites)
        assertTrue(viewModel.ready().packsUnlocked)
        assertNull(viewModel.ready().packOffer)
        assertEquals(EffectPack.AMBIENCE, viewModel.ready().openPack)
        assertEquals(EffectsPanel.Ready(samplePackEffects(EffectPack.AMBIENCE)), viewModel.ready().effects)
        assertEquals(listOf(EffectPack.AMBIENCE), library.packLoads)
        assertFalse("the pro brushes stay locked", viewModel.ready().proUnlocked)
        assertTrue(repository.unlockWrites.isEmpty())
        assertTrue(logger.entries.any { it.message == "Effect packs unlocked, ad watched: true" })

        // "Cartoon" is open too, with no second ad.
        viewModel.onEffectsBack()
        viewModel.onPackClick(EffectPack.CARTOON)
        runCurrent()
        assertEquals(EffectsPanel.Ready(samplePackEffects(EffectPack.CARTOON)), viewModel.ready().effects)

        // Still open a millisecond before the end, closed at the end.
        repository.now = 5_000_000 + PRO_UNLOCK_MILLIS - 1
        advanceTimeBy(PRO_UNLOCK_MILLIS - 1)
        runCurrent()
        assertTrue(viewModel.ready().packsUnlocked)
        repository.now = 5_000_000 + PRO_UNLOCK_MILLIS
        advanceTimeBy(2)
        runCurrent()
        assertFalse(viewModel.ready().packsUnlocked)
    }

    @Test
    fun event_onlyWhenAdWatched() = packTest {
        repository.now = 1_000
        val (viewModel, _) = openSheet()
        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()

        // Opened with no ad (allow_after_2): open, kept, not counted.
        viewModel.onSoundPacksGranted(false)
        runCurrent()
        assertTrue(viewModel.ready().packsUnlocked)
        assertEquals(listOf(1_000L), repository.packUnlockWrites)
        assertTrue(rewardEvents().isEmpty())

        // Over 24 hours later, with an ad: counted once, with no parameter.
        repository.now = 1_000 + PRO_UNLOCK_MILLIS
        advanceTimeBy(PRO_UNLOCK_MILLIS)
        runCurrent()
        assertFalse(viewModel.ready().packsUnlocked)
        viewModel.onSoundPacksGranted(true)
        runCurrent()
        val event = rewardEvents().single()
        assertTrue(event.params.isEmpty())
    }

    @Test
    fun grantWhileOpen_noSecondWriteOrEvent() = packTest {
        repository.now = 1_000
        val (viewModel, _) = openSheet()
        unlockThrough(viewModel)

        repository.now = 2_000
        viewModel.onSoundPacksGranted(true)
        runCurrent()
        assertEquals(listOf(1_000L), repository.packUnlockWrites)
        assertEquals(1, rewardEvents().size)
        assertTrue(logger.entries.any { it.message == "Effect packs already unlocked" })

        // Control: once the 24 hours are over, a new reward writes again.
        repository.now = 1_000 + PRO_UNLOCK_MILLIS
        advanceTimeBy(PRO_UNLOCK_MILLIS)
        runCurrent()
        viewModel.onSoundPacksGranted(true)
        runCurrent()
        assertEquals(listOf(1_000L, 1_000L + PRO_UNLOCK_MILLIS), repository.packUnlockWrites)
        assertEquals(2, rewardEvents().size)
    }

    @Test
    fun grantAfterSheetClosed_unlocks_opensNothing() = packTest {
        val (viewModel, _) = openSheet()
        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()
        viewModel.onSheetDismiss()
        runCurrent()

        viewModel.onSoundPacksGranted(true)
        runCurrent()

        assertTrue(viewModel.ready().packsUnlocked)
        assertNull(viewModel.ready().sheet)
        assertNull(viewModel.ready().effects)
        assertTrue(library.packLoads.isEmpty())
        assertEquals(1, repository.packUnlockWrites.size)
    }

    /**
     * The user taps "Watch ad", closes the dialog and leaves the screen while the ad loads; the ad still shows and its
     * reward reaches the view model already cleared (review of plan T-034). The time must still be kept.
     */
    @Test
    fun grantAfterScreenLeft_isKept_nextScreenSeesPacksOpen() = packTest {
        repository.now = 3_000
        val store = ViewModelStore()
        val factory = viewModelFactory { initializer { newViewModel() } }
        val viewModel = ViewModelProvider.create(store, factory)[EditorViewModel::class]
        val collecting = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {}
        }
        viewModel.onSoundOpen()
        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()
        collecting.cancel()
        store.clear()

        viewModel.onSoundPacksGranted(true)
        runCurrent()

        assertEquals(listOf(3_000L), repository.packUnlockWrites)
        assertEquals(1, rewardEvents().size)
        val (next, _) = openSheet()
        assertTrue(next.ready().packsUnlocked)
    }

    @Test
    fun writeFails_staysUnlockedInSession_reports() = packTest {
        repository.failPackUnlockWrite = true
        val (viewModel, effects) = openSheet()

        unlockThrough(viewModel)

        assertTrue(viewModel.ready().packsUnlocked)
        assertTrue(repository.packUnlockWrites.isEmpty())
        assertTrue(EditorEffect.SettingNotSaved in effects)
        assertTrue(logger.entries.any { it.level == LogLevel.WARN && it.message.contains("IOException") })
    }

    @Test
    fun grantedWithFileMissing_showsRetry_staysUnlocked() = packTest {
        library.packAnswers[EffectPack.CARTOON] = EffectSetResult.Unavailable(EffectSetFailure.MISSING)
        val (viewModel, _) = openSheet()

        unlockThrough(viewModel)
        assertEquals(EffectsPanel.Failed, viewModel.ready().effects)
        assertEquals(EffectPack.CARTOON, viewModel.ready().openPack)
        assertTrue(viewModel.ready().packsUnlocked)

        // "Try again" loads the same pack again, not the basic set.
        library.packAnswers[EffectPack.CARTOON] = EffectSetResult.Ready(samplePackEffects(EffectPack.CARTOON))
        viewModel.onEffectsRetry()
        runCurrent()
        assertEquals(EffectsPanel.Ready(samplePackEffects(EffectPack.CARTOON)), viewModel.ready().effects)
        assertEquals(listOf(EffectPack.CARTOON, EffectPack.CARTOON), library.packLoads)
        assertEquals(0, library.loads)
    }

    @Test
    fun expiresWhileOpen_locksAgain_soundsAlreadyAddedStay() = packTest {
        repository.now = 1_000
        val (viewModel, _) = openSheet()
        unlockThrough(viewModel)
        viewModel.onEffectPicked("honk")
        runCurrent()
        val added = viewModel.ready().project.sounds.single()

        repository.now = 1_000 + PRO_UNLOCK_MILLIS
        advanceTimeBy(PRO_UNLOCK_MILLIS)
        runCurrent()

        assertFalse(viewModel.ready().packsUnlocked)
        assertEquals(listOf(added), viewModel.ready().project.sounds)
        assertEquals(EffectSource(packId = "cartoon", soundId = "honk"), added.effectSource)
        assertEquals(1, repository.addedSounds.size)
    }

    /** The 24 hours ended while the list of a pack shows: a tap there goes back to the sounds and asks again. */
    @Test
    fun lockedPackFromItsOwnList_backToSounds_offers() = packTest {
        repository.now = 1_000
        val (viewModel, _) = openSheet()
        unlockThrough(viewModel)
        repository.now = 1_000 + PRO_UNLOCK_MILLIS
        advanceTimeBy(PRO_UNLOCK_MILLIS)
        runCurrent()
        assertEquals(EffectPack.CARTOON, viewModel.ready().openPack)

        // What the gate of the sheet calls for a tap in the list once the packs are locked.
        viewModel.onLockedPackClick(EffectPack.CARTOON)
        runCurrent()

        assertNull(viewModel.ready().effects)
        assertNull(viewModel.ready().openPack)
        assertEquals(PackOffer(EffectPack.CARTOON, PackOfferStep.INVITE), viewModel.ready().packOffer)
        assertTrue(repository.addedSounds.isEmpty())
    }

    @Test
    fun expiredWhileNotCollected_locksOnReturn() = packTest {
        assertAfterReturn(nowOnReturn = PRO_UNLOCK_MILLIS + 1, expected = false)
        // Control: the same steps, back 2 ms sooner, a millisecond before the end.
        assertAfterReturn(nowOnReturn = PRO_UNLOCK_MILLIS - 1, expected = true)
    }

    /** Opened at 0, seen at 1 000; the screen goes away; [nowOnReturn] when it comes back, with no timer run. */
    private fun TestScope.assertAfterReturn(nowOnReturn: Long, expected: Boolean) {
        repository.packsUnlockedAt.value = 0
        repository.now = 1_000
        val viewModel = newViewModel()
        val first = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertTrue(viewModel.ready().packsUnlocked)
        first.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)
        repository.now = nowOnReturn
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(expected, viewModel.ready().packsUnlocked)
    }

    @Test
    fun effectsAfterPack_showsBasicSet() = packTest {
        val (viewModel, _) = openSheet()
        unlockThrough(viewModel)
        assertEquals(EffectPack.CARTOON, viewModel.ready().openPack)

        viewModel.onEffectsClick()
        runCurrent()

        assertNull(viewModel.ready().openPack)
        assertEquals(EffectsPanel.Ready(sampleBasicEffects()), viewModel.ready().effects)
        assertEquals(1, library.loads)

        // "Effects" again on the basic set does nothing, as before (plan T-033).
        viewModel.onEffectsClick()
        runCurrent()
        assertEquals(1, library.loads)
    }

    @Test
    fun effectOfPack_secondTapWhileReading_addsOnce() = packTest {
        val (viewModel, _) = openSheet()
        unlockThrough(viewModel)
        library.holdBytes()

        viewModel.onEffectPicked("boing")
        viewModel.onEffectPicked("boing")
        runCurrent()
        library.releaseBytes()
        runCurrent()

        val (clip, bytes) = repository.addedSounds.single()
        assertEquals(SoundType.EFFECT, clip.type)
        assertEquals("Big boing", clip.title)
        assertEquals(EffectSource(packId = "cartoon", soundId = "boing"), clip.effectSource)
        // The file of the pack, not the "boing" of the basic set.
        assertArrayEquals(byteArrayOf(1, 2, 3), bytes)
        assertNull(viewModel.ready().effects)
        assertNull(viewModel.ready().openPack)
    }

    @Test
    fun brushesAndPacks_openApart() = packTest {
        repository.now = 1_000
        val (viewModel, _) = openSheet()
        unlockThrough(viewModel)
        assertTrue(viewModel.ready().packsUnlocked)
        assertFalse(viewModel.ready().proUnlocked)

        viewModel.onProBrushesGranted(true)
        runCurrent()
        assertTrue(viewModel.ready().proUnlocked)
        assertEquals(listOf(1_000L), repository.unlockWrites)
        assertEquals(listOf(1_000L), repository.packUnlockWrites)
        assertEquals(1, rewardEvents().size)
        assertEquals(1, analytics.events.count { it.name == "brush_pack_unlock_rewarded" })
    }
}
