package com.vgl.draw.animation.feature.editor

import android.graphics.Color
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.EVENT_BRUSH_PACK_UNLOCK_REWARDED
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.PRO_UNLOCK_MILLIS
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.STOP_TIMEOUT_MILLIS
import com.vgl.draw.animation.feature.editor.EditorViewModel.Companion.proBrushesOpen
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.BrushSpec
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.pro
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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
 * The pack of pro brushes in [EditorViewModel] (plan T-023, section 4; spec editor, KB-3): a repository in memory with
 * a wall clock the test moves ([FakeEditorRepository.now]); the virtual time of `runTest` drives the timer that locks
 * the pack again. Every test that leaves a timer running moves the clock far ahead at the end, so the timer stops.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorProBrushesTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val savedStates = mutableMapOf<EditorViewModel, SavedStateHandle>()

    private fun handle(vararg extra: Pair<String, Any?>) =
        SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value, *extra))

    private fun TestScope.newViewModel(
        savedState: SavedStateHandle = handle(),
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
        savedStates[viewModel] = savedState
        val effects = mutableListOf<EditorEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    /**
     * Runs [block], then moves the wall clock past every end and the virtual time by a whole pack, so a timer of the
     * pack still running ends, also when [block] failed halfway.
     */
    private fun proTest(block: suspend TestScope.() -> Unit) = runTest {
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

    private fun rewardEvents() = analytics.events.filter { it.name == "brush_pack_unlock_rewarded" }

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** From (100, 100) to (300, 300) through (200, 200), with [brush]. */
    private fun line(brush: BrushSpec) = Stroke(brush, listOf(point(100f, 100f), point(200f, 200f), point(300f, 300f)))

    private fun pixel(x: Int, y: Int): Int =
        repository.contentOf(0).layers.single().bitmap?.getPixel(x, y) ?: Color.TRANSPARENT

    @Test
    fun proBrushesOpen_window() {
        assertFalse(proBrushesOpen(null, 0))
        assertTrue(proBrushesOpen(1_000, 1_000))
        assertTrue(proBrushesOpen(1_000, 1_000 + PRO_UNLOCK_MILLIS - 1))
        assertFalse(proBrushesOpen(1_000, 1_000 + PRO_UNLOCK_MILLIS))
        assertFalse(proBrushesOpen(1_000, 999))
    }

    @Test
    fun neverUnlocked_proLocked() = proTest {
        repository.now = 10_000_000
        val (viewModel, _) = newViewModel()
        assertFalse(viewModel.ready().proUnlocked)

        // Control: a pack opened a second ago is open.
        repository.unlockedAt.value = repository.now - 1_000
        assertTrue(viewModel.ready().proUnlocked)
    }

    @Test
    fun lockedClick_showsInvite_keepsBrush() = proTest {
        val (viewModel, _) = newViewModel()
        viewModel.onBrushClick(BrushKind.INK)
        // A basic brush is never locked: nothing changes.
        viewModel.onLockedBrushClick(BrushKind.MARKER)
        assertFalse(viewModel.ready().proInvite)
        assertNull(viewModel.savedStateValue("proPending"))

        viewModel.onLockedBrushClick(BrushKind.GLOW)
        assertTrue(viewModel.ready().proInvite)
        assertEquals(BrushKind.INK, viewModel.ready().brush.kind)
        assertEquals("GLOW", viewModel.savedStateValue("proPending"))
    }

    @Test
    fun sheetClosed_hidesInvite() = proTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolAgain(EditorTool.BRUSH)
        viewModel.onLockedBrushClick(BrushKind.GLOW)
        assertTrue(viewModel.ready().proInvite)

        viewModel.onSheetDismiss()
        assertFalse(viewModel.ready().proInvite)
    }

    @Test
    fun granted_unlocksAll_selectsTapped_writesTime() = proTest {
        repository.now = 5_000_000
        val (viewModel, _) = newViewModel()
        viewModel.onBrushClick(BrushKind.INK)
        viewModel.onLockedBrushClick(BrushKind.GRAIN)
        viewModel.onProBrushesGranted(true)

        val state = viewModel.ready()
        assertEquals(BrushKind.GRAIN, state.brush.kind)
        assertTrue(state.proUnlocked)
        assertFalse(state.proInvite)
        assertEquals(listOf(5_000_000L), repository.unlockWrites)
        assertNull(viewModel.savedStateValue("proPending"))

        // Control of "from that moment": a millisecond before the 24 hours end, still open.
        repository.now = 5_000_000 + PRO_UNLOCK_MILLIS - 1
        advanceTimeBy(PRO_UNLOCK_MILLIS - 1)
        assertTrue(viewModel.ready().proUnlocked)
    }

    @Test
    fun event_onlyWhenAdWatched() = proTest {
        repository.now = 1_000
        val (viewModel, _) = newViewModel()
        viewModel.onProBrushesGranted(false)
        assertTrue(rewardEvents().isEmpty())
        assertTrue(viewModel.ready().proUnlocked)

        // The pack opened above would hold back a second grant (grantWhileOpen_noSecondWriteOrEvent): its 24 hours
        // end first, on the wall clock and in virtual time.
        repository.now = 1_000 + PRO_UNLOCK_MILLIS
        advanceTimeBy(PRO_UNLOCK_MILLIS)
        runCurrent()
        assertFalse(viewModel.ready().proUnlocked)
        viewModel.onProBrushesGranted(true)
        val events = rewardEvents()
        assertEquals(1, events.size)
        assertTrue(events.single().params.isEmpty())
        assertEquals("brush_pack_unlock_rewarded", EVENT_BRUSH_PACK_UNLOCK_REWARDED)
    }

    @Test
    fun grantWhileOpen_noSecondWriteOrEvent() = proTest {
        repository.now = 1_000
        val (viewModel, _) = newViewModel()
        viewModel.onLockedBrushClick(BrushKind.GLOW)
        viewModel.onProBrushesGranted(true)
        // A tap on a tile before its lock went, then a second reward.
        viewModel.onLockedBrushClick(BrushKind.SPRAY)
        viewModel.onProBrushesGranted(true)

        assertEquals(1, repository.unlockWrites.size)
        assertEquals(1, rewardEvents().size)
        assertEquals(listOf(1_000L), repository.unlockWrites)
        assertEquals(BrushKind.SPRAY, viewModel.ready().brush.kind)

        // Control: once the 24 hours are over, a reward opens the pack again.
        repository.now = 1_000 + PRO_UNLOCK_MILLIS
        viewModel.onProBrushesGranted(true)
        assertEquals(2, repository.unlockWrites.size)
        assertEquals(2, rewardEvents().size)
    }

    @Test
    fun writeFails_staysUnlockedInSession_reports() = proTest {
        repository.now = 1_000
        repository.failUnlockWrite = true
        val (viewModel, effects) = newViewModel()
        viewModel.onProBrushesGranted(true)

        assertTrue(viewModel.ready().proUnlocked)
        assertEquals(listOf<EditorEffect>(EditorEffect.SettingNotSaved), effects)
        val warnings = logger.entries.filter { it.level == LogLevel.WARN }.map { it.message }
        assertTrue("warnings: $warnings", warnings.any { "IOException" in it })
        assertTrue("warnings: $warnings", warnings.none { "cannot write" in it })
    }

    @Test
    fun expiredWhileNotCollected_relocksOnReturn() = proTest {
        assertAfterReturn(nowOnReturn = PRO_UNLOCK_MILLIS + 1, expected = false)
        // Control: the same steps, back a millisecond before the end.
        assertAfterReturn(nowOnReturn = PRO_UNLOCK_MILLIS - 1, expected = true)
    }

    /** Opened at 0, seen at 1 000; the screen goes away; [nowOnReturn] when it comes back, with no timer run. */
    private suspend fun TestScope.assertAfterReturn(nowOnReturn: Long, expected: Boolean) {
        repository.unlockedAt.value = 0
        repository.now = 1_000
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
        assertTrue(viewModel.ready().proUnlocked)
        first.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)
        repository.now = nowOnReturn
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        assertEquals(expected, viewModel.ready().proUnlocked)
    }

    @Test
    fun grantWhileNotCollected_opensOnReturn() = proTest {
        repository.now = 1_000
        val viewModel = grantWhileAway(grants = 1)
        assertTrue(viewModel.ready().proUnlocked)
        assertEquals(BrushKind.GLOW, viewModel.ready().brush.kind)
        assertEquals(1, repository.unlockWrites.size)
        assertEquals(1, rewardEvents().size)

        // Control: a second reward before the screen comes back, once the first is over, still one write and event.
        repository.now = 1_000 + 2 * PRO_UNLOCK_MILLIS
        val again = grantWhileAway(grants = 2)
        assertTrue(again.ready().proUnlocked)
        assertEquals(2, repository.unlockWrites.size)
        assertEquals(2, rewardEvents().size)
    }

    /**
     * Taps a locked "Glow" while the screen is seen; the screen goes away (an ad covers it) until nothing runs; the
     * reward comes [grants] times; the screen comes back.
     */
    private fun TestScope.grantWhileAway(grants: Int): EditorViewModel {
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
        assertFalse(viewModel.ready().proUnlocked)
        viewModel.onLockedBrushClick(BrushKind.GLOW)
        first.cancel()
        advanceTimeBy(STOP_TIMEOUT_MILLIS + 1)
        repeat(grants) { viewModel.onProBrushesGranted(true) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return viewModel
    }

    @Test
    fun pendingBrush_pickedOnOpen_whenUnlocked() = proTest {
        repository.now = 10_000_000
        repository.unlockedAt.value = repository.now - 1_000
        val opened = handle("proPending" to "GLOW")
        val (viewModel, _) = newViewModel(opened)
        assertEquals(BrushKind.GLOW, viewModel.ready().brush.kind)
        assertNull(opened.get<String>("proPending"))

        // Control: the same saved state, the pack never opened: the brush waits.
        repository.unlockedAt.value = null
        val locked = handle("proPending" to "GLOW")
        val (waiting, _) = newViewModel(locked)
        assertEquals(BrushKind.PENCIL, waiting.ready().brush.kind)
        assertEquals("GLOW", locked.get<String>("proPending"))
    }

    @Test
    fun expiresWhileOpen_relocks() = proTest {
        repository.unlockedAt.value = 0
        repository.now = 1_000
        val (viewModel, _) = newViewModel()
        assertTrue(viewModel.ready().proUnlocked)

        // Control: a millisecond before the end, still open.
        repository.now = PRO_UNLOCK_MILLIS - 1
        advanceTimeBy(PRO_UNLOCK_MILLIS - 1_000 - 2)
        assertTrue(viewModel.ready().proUnlocked)

        repository.now = PRO_UNLOCK_MILLIS
        advanceTimeBy(2)
        runCurrent()
        assertFalse(viewModel.ready().proUnlocked)
    }

    @Test
    fun expiry_keepsStrokesAndHistory() = proTest {
        repository.unlockedAt.value = 0
        repository.now = 1_000
        val (viewModel, _) = newViewModel()
        // Control: the pack is open before its end.
        assertTrue(viewModel.ready().proUnlocked)
        viewModel.onBrushClick(BrushKind.WATERCOLOR)
        viewModel.onStroke(sampleFrameId(1), line(checkNotNull(viewModel.ready().strokeSpec())))
        val canUndo = viewModel.ready().canUndo
        val revision = viewModel.ready().revision
        val drawn = pixel(200, 200)
        assertTrue("the stroke drew", Color.alpha(drawn) > 0)
        assertTrue(canUndo)

        // Control: a millisecond before the end, still open; the autosave has written the cell meanwhile.
        repository.now = PRO_UNLOCK_MILLIS - 1
        advanceTimeBy(PRO_UNLOCK_MILLIS - 1_000 - 2)
        assertTrue(viewModel.ready().proUnlocked)
        val saved = storedCell()
        assertTrue("the autosave wrote the cell", saved != null)

        repository.now = PRO_UNLOCK_MILLIS
        advanceTimeBy(2)
        runCurrent()
        assertFalse(viewModel.ready().proUnlocked)
        assertEquals(canUndo, viewModel.ready().canUndo)
        assertEquals(revision, viewModel.ready().revision)
        assertEquals(drawn, pixel(200, 200))
        // Nothing took the saved cell back.
        assertEquals(saved, storedCell())
    }

    /** The bytes of the layers saved for the frame drawn on, comparable by value; null when none is saved. */
    private fun storedCell(): Map<*, List<Byte>>? =
        repository.stored[sampleFrameId(1)]?.mapValues { (_, bytes) -> bytes.toList() }

    @Test
    fun expiredWhileChosen_keepsDrawing() = proTest {
        repository.unlockedAt.value = 0
        repository.now = 1_000
        val (viewModel, _) = newViewModel()
        // Control: the pack is open before its end.
        assertTrue(viewModel.ready().proUnlocked)
        viewModel.onBrushClick(BrushKind.GLOW)
        repository.now = PRO_UNLOCK_MILLIS
        advanceTimeBy(PRO_UNLOCK_MILLIS)
        runCurrent()
        assertFalse(viewModel.ready().proUnlocked)

        assertEquals(BrushKind.GLOW, viewModel.ready().brush.kind)
        val spec = checkNotNull(viewModel.ready().strokeSpec())
        assertEquals(BrushKind.GLOW, spec.kind)
        val revision = viewModel.ready().revision
        viewModel.onStroke(sampleFrameId(1), line(spec))
        assertEquals(revision + 1, viewModel.ready().revision)
        assertTrue(viewModel.ready().canUndo)
    }

    @Test
    fun reopenAfterExpiry_backToPencil() = proTest {
        repository.unlockedAt.value = 0
        repository.now = PRO_UNLOCK_MILLIS
        val expired = handle("brush" to "SPRAY")
        val (viewModel, _) = newViewModel(expired)
        assertEquals(BrushKind.PENCIL, viewModel.ready().brush.kind)
        assertEquals("PENCIL", expired.get<String>("brush"))

        // Control: a millisecond before the end, the pro brush stays.
        repository.now = PRO_UNLOCK_MILLIS - 1
        val (open, _) = newViewModel(handle("brush" to "SPRAY"))
        assertEquals(BrushKind.SPRAY, open.ready().brush.kind)

        // A basic brush stays, also after the end.
        repository.now = PRO_UNLOCK_MILLIS
        val (basic, _) = newViewModel(handle("brush" to "INK"))
        assertEquals(BrushKind.INK, basic.ready().brush.kind)
    }

    @Test
    fun retryOpen_checksPro() = proTest {
        repository.unlockedAt.value = 0
        repository.now = 1_000
        val (viewModel, _) = newViewModel()
        viewModel.onBrushClick(BrushKind.GLOW)
        assertEquals(BrushKind.GLOW, viewModel.ready().brush.kind)
        repository.now = PRO_UNLOCK_MILLIS
        viewModel.open()
        assertEquals(BrushKind.PENCIL, viewModel.ready().brush.kind)
    }

    @Test
    fun proFlags() {
        assertEquals(
            listOf(BrushKind.WATERCOLOR, BrushKind.GLOW, BrushKind.GRAIN, BrushKind.SPRAY),
            BrushKind.entries.filter { it.pro },
        )
        assertEquals(8, BrushKind.entries.count { !it.pro })
    }

    @Test
    fun oneGrant_opensAllFour() = proTest {
        repository.now = 1_000
        val (viewModel, _) = newViewModel()
        viewModel.onProBrushesGranted(true)
        for (kind in listOf(BrushKind.WATERCOLOR, BrushKind.GLOW, BrushKind.GRAIN, BrushKind.SPRAY)) {
            viewModel.onBrushClick(kind)
            assertEquals(kind, viewModel.ready().brush.kind)
            assertTrue(viewModel.ready().proUnlocked)
        }
        assertEquals(1, repository.unlockWrites.size)
    }

    /**
     * A view model in a [ViewModelStore], as navigation holds it: clearing the store clears it, as leaving the screen
     * does (plan T-067). Its state is collected as the screen does, until [cancelCollection] or the end of the test.
     */
    private class Stored(val viewModel: EditorViewModel, val store: ViewModelStore, val collection: Job)

    private fun TestScope.storedViewModel(): Stored {
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer {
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
            }
        }
        val viewModel = ViewModelProvider.create(store, factory)[EditorViewModel::class]
        val collection =
            backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        return Stored(viewModel, store, collection)
    }

    /** "Watch ad" tapped, the dialog closed, the screen left; the reward comes after (plan T-067, FB-20261222-01). */
    private fun TestScope.leftBeforeReward(): EditorViewModel {
        val left = storedViewModel()
        assertFalse(left.viewModel.ready().proUnlocked)
        left.viewModel.onLockedBrushClick(BrushKind.GLOW)
        left.collection.cancel()
        left.store.clear()
        return left.viewModel
    }

    @Test
    fun grantAfterScreenLeft_timeKept_nextOpeningUnlocked() = proTest {
        repository.now = 5_000_000
        val left = leftBeforeReward()
        // Control: leaving the screen writes no time by itself.
        assertTrue(repository.unlockWrites.isEmpty())

        left.onProBrushesGranted(true)
        runCurrent()
        assertEquals(listOf(5_000_000L), repository.unlockWrites)
        assertEquals(1, rewardEvents().size)

        // The editor opened again on the same device: the pack is open, from the time of the reward.
        repository.now = 5_000_000 + PRO_UNLOCK_MILLIS - 1
        val (again, _) = newViewModel()
        assertTrue(again.ready().proUnlocked)
    }

    @Test
    fun grantAfterScreenLeft_nextScreenAlreadyOpen_unlocks() = proTest {
        repository.now = 1_000
        val left = leftBeforeReward()
        // The user went back to the editor while the ad was on its way.
        val (next, _) = newViewModel()
        assertFalse(next.ready().proUnlocked)

        left.onProBrushesGranted(true)
        runCurrent()
        assertTrue("the next screen sees the pack open", next.ready().proUnlocked)
        assertEquals(1, repository.unlockWrites.size)
    }

    @Test
    fun grantWithoutAdAfterScreenLeft_timeKept_noEvent() = proTest {
        // :core:ads grants with no ad after two tries without one (AllowAfter(2)), also once the screen is left.
        repository.now = 2_000
        val left = leftBeforeReward()

        left.onProBrushesGranted(false)
        runCurrent()
        assertEquals(listOf(2_000L), repository.unlockWrites)
        assertTrue(rewardEvents().isEmpty())
    }

    @Test
    fun screenLeftDuringWrite_writeFinishes() = proTest {
        repository.now = 1_000
        repository.holdUnlockWrite()
        val opened = storedViewModel()
        opened.viewModel.onProBrushesGranted(true)
        // Control: the write has begun and waits.
        assertEquals(1, repository.unlockWritesStarted)
        assertTrue(repository.unlockWrites.isEmpty())

        opened.collection.cancel()
        opened.store.clear()
        repository.releaseUnlockWrite()
        runCurrent()
        assertEquals(listOf(1_000L), repository.unlockWrites)
    }

    @Test
    fun grantAfterScreenLeft_writeFails_logged() = proTest {
        repository.now = 1_000
        repository.failUnlockWrite = true
        val left = leftBeforeReward()

        left.onProBrushesGranted(true)
        runCurrent()
        assertEquals(1, repository.unlockWritesStarted)
        val warnings = logger.entries.filter { it.level == LogLevel.WARN }.map { it.message }
        assertTrue("warnings: $warnings", warnings.any { "Pro brushes: not saved" in it && "IOException" in it })
        assertTrue("warnings: $warnings", warnings.none { "cannot write" in it })
    }

    /** A value of the saved state [newViewModel] gave this view model. */
    private fun EditorViewModel.savedStateValue(key: String): String? = savedStates.getValue(this).get<String>(key)
}
