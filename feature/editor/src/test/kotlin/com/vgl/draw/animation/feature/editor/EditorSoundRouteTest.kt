package com.vgl.draw.animation.feature.editor

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.data.EffectSetFailure
import com.vgl.draw.animation.feature.editor.data.EffectSetResult
import com.vgl.draw.animation.feature.editor.data.MusicFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Sound" sheet through [EditorRoute] (plan T-032, section 4): a real [EditorViewModel] over fakes, and
 * [FakeSoundLaunchers] in place of the screens of the system, answered by hand through the callbacks the route gives.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorSoundRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeEditorRepository()
    private val effectLibrary = FakeSoundEffectLibrary()
    private val source = FakeSoundSource(effects = effectLibrary)
    private val recorder = FakeVoiceRecorder()
    private val launchers = FakeSoundLaunchers()
    private lateinit var viewModel: EditorViewModel

    /**
     * The rewarded ad of the effect packs (plan T-034): null keeps the real one, with no controller (no ad, open at
     * once); a value stands for the gate of :core:ads. [packUnlockedSeen] is every `unlocked` the route gave it,
     * [packGrant] what it gave to call once the ad is watched; "Watch ad" only counts ([packStarts]).
     */
    private var packGate: Boolean? = null
    private val packUnlockedSeen = mutableListOf<Boolean>()
    private var packGrant: ((Boolean) -> Unit)? = null
    private var packStarts = 0

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            val model = viewModel {
                EditorViewModel(
                    SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value)),
                    repository,
                    FakeFeatureFlags(),
                    RecordingAnalytics(),
                    RecordingAppLogger(),
                    source,
                    recorder,
                    FakeSoundPlayer(),
                )
            }
            viewModel = model
            EditorRoute(
                onBack = {},
                onDisabled = {},
                onExport = {},
                viewModel = model,
                soundPackUnlock = { unlocked, onGranted ->
                    val gate = packGate
                    if (gate == null) {
                        rememberSoundPackUnlock(unlocked, onGranted)
                    } else {
                        packUnlockedSeen += unlocked
                        packGrant = onGranted
                        SoundPackUnlock(gate) { packStarts++ }
                    }
                },
                soundLaunchers = { callbacks ->
                    launchers.callbacks = callbacks
                    launchers
                },
            )
        }
    }

    private val content: @Composable () -> Unit = { Content() }

    /** The screen with the "Sound" sheet open. */
    private fun showSheet() {
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { viewModel.onSoundOpen() }
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun waitForText(text: String) {
        composeRule.waitUntil(WAIT_MILLIS) { hasText(text) }
    }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun pickMusic_effect_launchesPicker_thenAddsMusic() {
        source.answer = MusicFile.Ok("Lofi beat.mp3", "mp3", 4_000L, byteArrayOf(1))
        showSheet()
        tap(EditorTestTags.SOUND_MUSIC)
        assertEquals(1, launchers.pickMusicCalls)
        composeRule.runOnIdle { checkNotNull(launchers.callbacks).onMusicPicked("content://media/1") }
        waitForText("Lofi beat.mp3")
        assertTrue(hasText("Music · from 0:00 · 4.0 s"))
        assertEquals(1, repository.addedSounds.size)
    }

    @Test
    fun pickerMissing_saysSo() {
        launchers.pickerMissing = true
        showSheet()
        tap(EditorTestTags.SOUND_MUSIC)
        waitForText("Couldn't open the file picker.")
    }

    @Test
    fun record_noMicrophone_saysSo_asksNothing() {
        // The app installs on a device without a microphone (uses-feature required="false"): "Record" says so.
        launchers.microphone = false
        launchers.micAllowed = true
        showSheet()
        tap(EditorTestTags.SOUND_RECORD)
        waitForText("This device has no microphone.")
        assertEquals(0, launchers.requestMicCalls)
        assertEquals(0, recorder.starts)
        // "Music" still works.
        tap(EditorTestTags.SOUND_MUSIC)
        assertEquals(1, launchers.pickMusicCalls)
    }

    @Test
    fun record_refusedForGood_cardOpensSettings_thenRecords() {
        showSheet()
        tap(EditorTestTags.SOUND_RECORD)
        assertEquals(1, launchers.requestMicCalls)
        composeRule.runOnIdle { checkNotNull(launchers.callbacks).onMicResult(false, false) }
        waitForText("Microphone access is needed to record.")
        assertFalse(exists(EditorTestTags.MIC_SETTINGS_CARD))

        tap(EditorTestTags.SOUND_RECORD)
        assertEquals("the system asks no more", 1, launchers.requestMicCalls)
        assertTrue(exists(EditorTestTags.MIC_SETTINGS_CARD))
        tap(EditorTestTags.MIC_SETTINGS_OPEN)
        assertEquals(1, launchers.openSettingsCalls)

        launchers.micAllowed = true
        composeRule.runOnIdle { checkNotNull(launchers.callbacks).onSettingsReturn(true) }
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.MIC_SETTINGS_CARD))
        tap(EditorTestTags.SOUND_RECORD)
        assertEquals(1, recorder.starts)
        assertTrue(hasText("Stop"))
    }

    @Test
    fun recording_activityStopped_savesVoice() {
        launchers.micAllowed = true
        showSheet()
        tap(EditorTestTags.SOUND_RECORD)
        assertEquals(1, recorder.starts)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.waitForIdle()
        assertEquals(1, recorder.stops)
        composeRule.waitUntil(WAIT_MILLIS) { repository.addedSounds.size == 1 }

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals("not recording again by itself", 1, recorder.starts)
        assertTrue(hasText("Record"))
        assertTrue(hasText("Voice 1"))
    }

    @Test
    fun recreate_whileRecording_keepsRecording() {
        // A rotation, a fold or the dark theme builds the activity again: the view model and the recorder live on,
        // so the recording goes on (plan T-032, independent review, point 4).
        launchers.micAllowed = true
        showSheet()
        tap(EditorTestTags.SOUND_RECORD)
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
        assertTrue("the sheet is open again", exists(EditorTestTags.SOUND_RECORD))
        assertTrue("still recording", exists(EditorTestTags.SOUND_TIMER))
        assertTrue(hasText("Stop"))
        assertEquals(0, recorder.stops)
        assertTrue(repository.addedSounds.isEmpty())
        // "Stop" after the rotation keeps the voice.
        tap(EditorTestTags.SOUND_RECORD)
        composeRule.waitUntil(WAIT_MILLIS) { repository.addedSounds.size == 1 }
        assertEquals(1, recorder.stops)
    }

    @Test
    fun settingsMissing_saysSo() {
        launchers.settingsMissing = true
        showSheet()
        composeRule.runOnIdle { viewModel.onOpenMicSettings() }
        waitForText("Couldn't open the settings.")
        assertFalse(hasText("Couldn't open the file picker."))
    }

    @Test
    fun effects_showsBasicSet_tapAddsEffectAtOpenFrame() {
        // Plan T-033, section 3.5: in place of "Coming soon", the list of the basic set; a tap adds the effect.
        showSheet()
        tap(EditorTestTags.SOUND_EFFECTS)
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.effectRow("boing")) }
        assertFalse(hasText("Coming soon"))
        tap(EditorTestTags.effectRow("boing"))
        composeRule.waitUntil(WAIT_MILLIS) { repository.addedSounds.size == 1 }
        waitForText("Sound effect · frame 1")
        assertFalse(exists(EditorTestTags.EFFECTS_PANEL))
    }

    @Test
    fun effects_unavailable_showsErrorAndRetry_musicStillWorks() {
        effectLibrary.answers += EffectSetResult.Unavailable(EffectSetFailure.MISSING)
        showSheet()
        tap(EditorTestTags.SOUND_EFFECTS)
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.EFFECTS_ERROR) }
        waitForText("Sound effects could not be loaded.")
        tap(EditorTestTags.SOUND_MUSIC)
        assertEquals(1, launchers.pickMusicCalls)
        tap(EditorTestTags.EFFECTS_RETRY)
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.effectRow("boing")) }
        assertEquals(2, effectLibrary.loads)
    }

    /** The system Back on the list of effects goes back to the sounds; the next Back closes the sheet. */
    @Test
    fun effectsPanel_systemBack_returnsToSounds_thenClosesSheet() {
        showSheet()
        tap(EditorTestTags.SOUND_EFFECTS)
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.effectRow("boing")) }

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.EFFECTS_PANEL))
        assertTrue("the sheet stays", exists(EditorTestTags.SOUND_MUSIC))

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.SOUND_MUSIC))
    }

    /** Before T-055 the packs are not on R2: a tap shows the line and "Try again", never "Watch ad". */
    @Test
    fun lockedPack_filesMissing_errorNoAd_retryInvites() {
        packGate = true
        effectLibrary.packsProblem = EffectSetFailure.MISSING
        showSheet()
        tap(EditorTestTags.packRow("cartoon"))
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.PACKS_ERROR) }
        assertTrue(hasText("Effect packs could not be loaded."))
        assertFalse(exists(EditorTestTags.PACKS_WATCH))

        effectLibrary.packsProblem = null
        tap(EditorTestTags.PACKS_RETRY)
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.PACKS_INVITE) }
        assertEquals(0, packStarts)
        assertTrue(repository.packUnlockWrites.isEmpty())
    }

    @Test
    fun lockedPack_watchAd_opensThePack_addsItsEffect() {
        packGate = true
        showSheet()
        assertTrue(
            composeRule.onAllNodesWithTag(EditorTestTags.packLock("cartoon"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        tap(EditorTestTags.packRow("cartoon"))
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.PACKS_INVITE) }
        tap(EditorTestTags.PACKS_WATCH)
        assertEquals(1, packStarts)
        // No reward yet (the ad closed early, KB-14, criterion 4): the card stays, nothing is kept.
        assertTrue(exists(EditorTestTags.PACKS_INVITE))
        assertTrue(repository.packUnlockWrites.isEmpty())

        composeRule.runOnIdle { checkNotNull(packGrant).invoke(true) }
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.effectRow("honk")) }
        assertEquals(1, repository.packUnlockWrites.size)
        assertFalse(exists(EditorTestTags.PACKS_INVITE))
        tap(EditorTestTags.effectRow("honk"))
        composeRule.waitUntil(WAIT_MILLIS) { repository.addedSounds.size == 1 }
        assertEquals("cartoon", repository.addedSounds.single().first.effectSource?.packId)
        waitForText("Honk")
    }

    /**
     * "Watch ad" of the packs, then the app goes to the background and back with no reward (the ad never came, or was
     * closed early): the card and the locks stay, nothing is kept (as the pro brushes of T-023).
     */
    @Test
    fun packWatch_background_noGrant_nothingChanges() {
        packGate = true
        showSheet()
        tap(EditorTestTags.packRow("cartoon"))
        composeRule.waitUntil(WAIT_MILLIS) { exists(EditorTestTags.PACKS_INVITE) }
        tap(EditorTestTags.PACKS_WATCH)
        assertEquals(1, packStarts)

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        assertTrue(exists(EditorTestTags.PACKS_INVITE))
        assertTrue(
            composeRule.onAllNodesWithTag(EditorTestTags.packLock("cartoon"), useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty(),
        )
        assertFalse(exists(EditorTestTags.EFFECTS_PANEL))
        assertTrue(repository.packUnlockWrites.isEmpty())
        assertEquals(false, packUnlockedSeen.last())
    }

    /** The route gives the packs their own state: the reward of the pro brushes does not open them. */
    @Test
    fun soundPackUnlock_getsPacksUnlocked_notBrushes() {
        packGate = true
        showSheet()
        assertEquals(false, packUnlockedSeen.last())

        composeRule.runOnIdle { viewModel.onProBrushesGranted(true) }
        composeRule.waitForIdle()
        assertEquals(false, packUnlockedSeen.last())

        composeRule.runOnIdle { checkNotNull(packGrant).invoke(true) }
        composeRule.waitForIdle()
        assertEquals(true, packUnlockedSeen.last())
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
    }
}
