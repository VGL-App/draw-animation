package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Saving by itself (plan T-020, section 4; spec editor, KB-16): [EditorViewModel] over a repository in memory, on a
 * virtual clock. The view model lives in a [ViewModelStore], so clearing the store clears it as navigation does.
 * NATIVE graphics: strokes are drawn into real bitmaps, and copied for saving.
 *
 * Time: the timer of a stroke drawn at 0 is due at 25 000 ms. [advanceTo] runs what is due before the time it is
 * given, so the timer has not run at `advanceTo(25_000)` and has run at `advanceTo(25_001)`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorAutosaveTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))

    /** The first frame and the one layer of the project: the cell every stroke of [stroke] goes into. */
    private val firstCell = mapOf(sampleFrameId(1) to setOf(sampleLayerId(1)))

    private class Opened(val viewModel: EditorViewModel, val store: ViewModelStore, val effects: List<EditorEffect>)

    private fun TestScope.open(): Opened {
        val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
        val store = ViewModelStore()
        val factory = viewModelFactory {
            initializer {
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
            }
        }
        val viewModel = ViewModelProvider.create(store, factory)[EditorViewModel::class]
        val effects = mutableListOf<EditorEffect>()
        // The state is shared while collected (WhileSubscribed), as the screen does.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return Opened(viewModel, store, effects)
    }

    private fun TestScope.advanceTo(millis: Long) {
        advanceTimeBy(millis - currentTime)
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun EditorViewModel.status(): SaveStatus = ready().saveStatus

    /** A short stroke inside the canvas, through (200, 200), on frame [frame] (from 1). */
    private fun EditorViewModel.stroke(frame: Int = 1) {
        val before = ready().revision
        onStroke(
            sampleFrameId(frame),
            Stroke(brush, listOf(StrokePoint(100f, 100f, 1f), StrokePoint(300f, 300f, 1f))),
        )
        assertEquals("the stroke was drawn", before + 1, ready().revision)
    }

    /** Which cells a save was given. */
    private fun keys(cells: Map<FrameId, Map<LayerId, ByteArray>>): Map<FrameId, Set<LayerId>> =
        cells.mapValues { it.value.keys }

    private fun saveLogs(level: LogLevel): List<String> =
        logger.entries.filter { it.level == level && it.tag == "Editor" && it.message.startsWith("Save:") }
            .map { it.message }

    private fun saveFailed(outcome: SaveOutcome, leaving: Boolean = false): EditorEffect =
        EditorEffect.SaveFailed(outcome, leaving)

    @Test
    fun stroke_savesAfter25Seconds() = runTest {
        val opened = open()
        opened.viewModel.stroke()

        advanceTo(24_999)
        assertTrue(repository.saves.isEmpty())

        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(listOf("Save: ok cells=1 trigger=TIMER"), saveLogs(LogLevel.INFO))
        assertTrue(opened.effects.isEmpty())
    }

    @Test
    fun noStroke_neverSaves() = runTest {
        val opened = open()
        advanceTo(120_000)
        assertTrue(repository.calls.isEmpty())

        // Control: one stroke, and 25 seconds later there is one write.
        opened.viewModel.stroke()
        advanceTimeBy(25_001)
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun strokesWithinWindow_oneSave() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(10_000)
        opened.viewModel.stroke()
        advanceTo(20_000)
        opened.viewModel.stroke()

        // 25 seconds after the first stroke not saved, not after the latest one.
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())

        advanceTo(55_001)
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun strokeAfterSave_armsTimerAgain() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)

        advanceTo(30_000)
        opened.viewModel.stroke()
        advanceTo(55_000)
        assertEquals(1, repository.saves.size)
        advanceTo(55_001)
        assertEquals(2, repository.saves.size)
    }

    @Test
    fun status_followsSave() = runTest {
        val opened = open()
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())

        opened.viewModel.stroke()
        assertEquals(SaveStatus.UNSAVED, opened.viewModel.status())

        // While the write runs, the strokes are not saved yet.
        repository.holdSave()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(SaveStatus.UNSAVED, opened.viewModel.status())

        repository.releaseSave()
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun newViewModelAfterSave_readsFromStore() = runTest {
        val first = open()
        first.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(setOf(sampleLayerId(1)), repository.stored[sampleFrameId(1)]?.keys)

        // The app was stopped and opened again: a new view model, a new saved state, nothing in memory.
        val second = open()
        assertEquals(listOf(0, 0), repository.rendered)
        assertEquals(emptyMap<LayerId, ByteArray>(), repository.editedGiven[0])
        assertEquals(SaveStatus.SAVED, second.viewModel.status())
        assertEquals(setOf(sampleLayerId(1)), repository.stored[sampleFrameId(1)]?.keys)
    }

    @Test
    fun crashBeforeTimer_losesOnlyUnsaved() = runTest {
        val opened = open()
        // Stroke A is written at second 25.
        opened.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        val written = repository.saves.single().getValue(sampleFrameId(1)).getValue(sampleLayerId(1))

        // Stroke B at second 30; the app dies at second 40: the project holds A, 10 seconds of work are lost.
        advanceTo(30_000)
        opened.viewModel.stroke()
        advanceTo(40_000)
        assertEquals(1, repository.saves.size)
        assertSame(written, repository.stored[sampleFrameId(1)]?.get(sampleLayerId(1)))
    }

    @Test
    fun frameChangeDuringCountdown_savesBothFrames() = runTest {
        val opened = open()
        opened.viewModel.stroke(frame = 1)
        advanceTo(5_000)
        opened.viewModel.onFrameClick(1)
        advanceTo(10_000)
        opened.viewModel.stroke(frame = 2)

        advanceTo(25_000)
        assertTrue(repository.saves.isEmpty())

        // One write, 25 seconds after the first stroke, with the cells of both frames.
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(
            mapOf(sampleFrameId(1) to setOf(sampleLayerId(1)), sampleFrameId(2) to setOf(sampleLayerId(1))),
            keys(repository.saves.single()),
        )
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun writeFails_retriesAfter25Seconds() = runTest {
        repository.outcomes += SaveOutcome.FAILED
        val opened = open()
        opened.viewModel.stroke()

        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)
        assertEquals(SaveStatus.FAILED, opened.viewModel.status())

        advanceTo(50_000)
        assertEquals(1, repository.saves.size)

        // The second try has the same cells, and works.
        advanceTo(50_001)
        assertEquals(2, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves[1]))
        assertEquals(repository.saves[0], repository.saves[1])
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
        assertEquals(1, opened.effects.size)
    }

    @Test
    fun background_savesAtOnce() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(3_000)
        assertTrue(repository.calls.isEmpty())

        opened.viewModel.onBackground()
        assertEquals(1, repository.saves.size)
        assertEquals(listOf("save", "thumbnail"), repository.calls)
        assertEquals(listOf("Save: ok cells=1 trigger=BACKGROUND"), saveLogs(LogLevel.INFO))

        // The timer of the stroke was stopped.
        advanceTo(63_000)
        assertEquals(listOf("save", "thumbnail"), repository.calls)
    }

    @Test
    fun background_nothingUnsaved_noSave() = runTest {
        val opened = open()
        opened.viewModel.onBackground()
        assertTrue(repository.calls.isEmpty())

        // Control: with a stroke, going to the background writes once.
        opened.viewModel.stroke()
        opened.viewModel.onBackground()
        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.thumbnailUpdates)

        opened.viewModel.onBackground()
        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.thumbnailUpdates)
    }

    @Test
    fun editorFlagOffWhileOpen_stillSaves() = runTest {
        val opened = open()
        flags[FeatureFlag.EDITOR] = false
        opened.viewModel.stroke()

        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun back_savesThenLeaves() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()

        opened.viewModel.onBackClick()
        assertEquals(1, repository.saves.size)
        assertTrue(opened.effects.isEmpty())

        repository.releaseSave()
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), opened.effects)
        assertEquals(listOf("save", "thumbnail"), repository.calls)
    }

    @Test
    fun backAfterTimerSave_updatesThumbnailThenLeaves() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        // The write of the timer does not draw the thumbnail.
        advanceTo(25_001)
        assertEquals(listOf("save"), repository.calls)

        advanceTo(40_000)
        opened.viewModel.onBackClick()
        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.thumbnailUpdates)
        assertEquals(listOf("save", "thumbnail"), repository.calls)
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), opened.effects)
    }

    @Test
    fun back_nothingUnsaved_leavesAtOnce() = runTest {
        val opened = open()
        opened.viewModel.onBackClick()
        assertTrue(repository.calls.isEmpty())
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), opened.effects)
    }

    @Test
    fun back_notReady_leavesAtOnce() = runTest {
        repository.project = null
        val opened = open()
        assertEquals(EditorUiState.Failed, opened.viewModel.uiState.value)

        opened.viewModel.onBackClick()
        assertTrue(repository.calls.isEmpty())
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), opened.effects)
    }

    @Test
    fun backTwiceWhileSaving_leavesOnce() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()

        opened.viewModel.onBackClick()
        opened.viewModel.onBackClick()
        assertEquals(1, repository.saves.size)
        assertTrue(opened.effects.isEmpty())

        repository.releaseSave()
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), opened.effects)
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun backDuringTimerSave_waitsForExtraRound_thenLeaves() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)

        // A new stroke, then Back, while the write of the timer runs.
        opened.viewModel.stroke()
        opened.viewModel.onBackClick()
        assertEquals(1, repository.saves.size)

        // The first write is done: Back still waits, for a second write with the new stroke.
        repository.releaseSave(keepHolding = true)
        assertTrue(opened.effects.isEmpty())
        assertEquals(2, repository.saves.size)
        assertEquals(1, repository.maxActiveSaves)

        repository.releaseSave()
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), opened.effects)
        assertEquals(1, repository.thumbnailUpdates)
    }

    @Test
    fun backDuringTimerSave_failure_isLeaving() = runTest {
        repository.outcomes += listOf(SaveOutcome.SAVED, SaveOutcome.FAILED)
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()
        advanceTo(25_001)
        opened.viewModel.stroke()
        opened.viewModel.onBackClick()

        repository.releaseSave(keepHolding = true)
        assertTrue(opened.effects.isEmpty())
        // The extra round, asked for by Back, fails: the message is the one of leaving.
        repository.releaseSave()
        assertEquals(2, repository.saves.size)
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)
    }

    @Test
    fun exportThenBackWhileSaving_onlyExport() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()

        opened.viewModel.onExportClick()
        opened.viewModel.onBackClick()
        assertTrue(opened.effects.isEmpty())

        repository.releaseSave()
        assertEquals(listOf<EditorEffect>(EditorEffect.Export(SAMPLE_PROJECT_ID)), opened.effects)
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun backThenExportWhileSaving_onlyLeave() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()

        opened.viewModel.onBackClick()
        opened.viewModel.onExportClick()
        assertTrue(opened.effects.isEmpty())

        repository.releaseSave()
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), opened.effects)
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun export_savesThenEffect() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()

        opened.viewModel.onExportClick()
        assertEquals(1, repository.saves.size)
        assertTrue(opened.effects.isEmpty())

        repository.releaseSave()
        assertEquals(listOf<EditorEffect>(EditorEffect.Export(SAMPLE_PROJECT_ID)), opened.effects)
        assertEquals(1, repository.saves.size)
        // The Export screen reads the cells, not the thumbnail.
        assertEquals(0, repository.thumbnailUpdates)
    }

    @Test
    fun export_saveFails_noExportEffect() = runTest {
        repository.outcomes += SaveOutcome.NO_SPACE
        val opened = open()
        opened.viewModel.stroke()

        opened.viewModel.onExportClick()
        assertEquals(1, repository.saves.size)
        assertEquals(listOf(saveFailed(SaveOutcome.NO_SPACE)), opened.effects)
    }

    @Test
    fun noSpace_reportsAndKeepsStroke() = runTest {
        repository.outcomes += SaveOutcome.NO_SPACE
        val opened = open()
        val frame = opened.viewModel.ready().frame
        opened.viewModel.stroke()

        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(SaveStatus.FAILED, opened.viewModel.status())
        assertEquals(listOf(saveFailed(SaveOutcome.NO_SPACE)), opened.effects)
        // The stroke is still on the screen.
        assertSame(frame, opened.viewModel.ready().frame)
        assertEquals(brush.argb, frame?.layers?.single()?.bitmap?.getPixel(200, 200))
        // One warning, with nothing of the project in it.
        val warnings = logger.entries.filter { it.level == LogLevel.WARN && it.tag == "Editor" }
        assertEquals(listOf("Save: NO_SPACE trigger=TIMER"), warnings.map { it.message })
        assertNull(warnings.single().error)
        assertTrue(warnings.none { SAMPLE_PROJECT_ID.value in it.message })
    }

    @Test
    fun retryFailsAgain_noSecondMessage() = runTest {
        repository.outcomes += listOf(SaveOutcome.FAILED, SaveOutcome.FAILED)
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)

        advanceTo(50_001)
        assertEquals(2, repository.saves.size)
        assertEquals(SaveStatus.FAILED, opened.viewModel.status())
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)
    }

    @Test
    fun failThenSucceedThenFail_reportsAgain() = runTest {
        repository.outcomes += listOf(SaveOutcome.FAILED, SaveOutcome.SAVED, SaveOutcome.FAILED)
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(1, opened.effects.size)
        advanceTo(50_001)
        assertEquals(2, repository.saves.size)
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
        assertEquals(1, opened.effects.size)

        // A failure after a write that worked is reported again.
        opened.viewModel.stroke()
        advanceTimeBy(25_001)
        assertEquals(3, repository.saves.size)
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED), saveFailed(SaveOutcome.FAILED)), opened.effects)
    }

    @Test
    fun backWhenSaveFails_staysThenSecondBackLeaves() = runTest {
        repository.outcomes += SaveOutcome.FAILED
        val opened = open()
        opened.viewModel.stroke()

        opened.viewModel.onBackClick()
        assertEquals(1, repository.saves.size)
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)
        assertEquals(SaveStatus.FAILED, opened.viewModel.status())

        // The second Back leaves without another try.
        opened.viewModel.onBackClick()
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true), EditorEffect.Leave), opened.effects)
        assertEquals(listOf("save"), repository.calls)
    }

    @Test
    fun backFails_thenSaveWorks_nextBackSavesAgain() = runTest {
        repository.outcomes += SaveOutcome.FAILED
        val opened = open()
        opened.viewModel.stroke()
        opened.viewModel.onBackClick()
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)

        // The timer tries again, and it works.
        advanceTo(25_001)
        assertEquals(2, repository.saves.size)
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())

        // Back is back to saving first.
        opened.viewModel.stroke()
        repository.holdSave()
        opened.viewModel.onBackClick()
        assertEquals(3, repository.saves.size)
        assertEquals(1, opened.effects.size)
        repository.releaseSave()
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true), EditorEffect.Leave), opened.effects)
        assertEquals(1, repository.thumbnailUpdates)
    }

    @Test
    fun projectGone_reportsAndStopsSaving() = runTest {
        repository.outcomes += SaveOutcome.GONE
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(listOf(saveFailed(SaveOutcome.GONE)), opened.effects)
        assertEquals(SaveStatus.FAILED, opened.viewModel.status())

        // Nothing is written any more: not by the timer, not in the background.
        opened.viewModel.stroke()
        advanceTo(145_001)
        opened.viewModel.onBackground()
        assertEquals(listOf("save"), repository.calls)

        // Back leaves at once.
        opened.viewModel.onBackClick()
        assertEquals(listOf(saveFailed(SaveOutcome.GONE), EditorEffect.Leave), opened.effects)
        assertEquals(listOf("save"), repository.calls)
    }

    @Test
    fun strokeDuringSave_savedByNextRound() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)

        // Stroke B at second 27, while the write runs; the write is done at second 29.
        advanceTo(27_000)
        opened.viewModel.stroke()
        advanceTo(29_000)
        repository.releaseSave()
        assertEquals(SaveStatus.UNSAVED, opened.viewModel.status())
        assertEquals(1, repository.saves.size)

        // B is written 25 seconds after it was drawn.
        advanceTo(52_000)
        assertEquals(1, repository.saves.size)
        advanceTo(52_001)
        assertEquals(2, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves[1]))
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
        assertEquals(1, repository.maxActiveSaves)
    }

    @Test
    fun backgroundDuringTimerSave_oneExtraRoundAtMost() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)

        opened.viewModel.onBackground()
        opened.viewModel.onBackground()
        assertEquals(1, repository.saves.size)
        assertEquals(0, repository.thumbnailUpdates)

        repository.releaseSave()
        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.thumbnailUpdates)
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun frameLeftDuringSave_newStrokesKept() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()
        opened.viewModel.onBackground()
        assertEquals(1, repository.saves.size)

        // While the write runs: a new stroke on the same frame, which is then left and opened again.
        opened.viewModel.stroke()
        opened.viewModel.onFrameClick(1)
        opened.viewModel.onFrameClick(0)
        assertEquals(setOf(sampleLayerId(1)), repository.editedGiven[0]?.keys)

        // The write that ends did not hold the new stroke.
        repository.releaseSave()
        assertEquals(SaveStatus.UNSAVED, opened.viewModel.status())

        opened.viewModel.onBackground()
        assertEquals(2, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves[1]))
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun frameOpenedWhileSavePacks_waitsForPacking() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdPack()
        repository.holdSave()
        opened.viewModel.onBackground()
        // Control: the write took the stroke (its mark is cleared), so leaving the frame packs nothing more: the only
        // packing running is the one of the write.
        assertFalse(repository.contentOf(0).layers.single().edited)

        // The frame being packed for the write is left and chosen again: it opens only once its strokes are packed.
        opened.viewModel.onFrameClick(1)
        opened.viewModel.onFrameClick(0)
        assertEquals(listOf(0, 1), repository.rendered)
        assertNull(opened.viewModel.ready().frame)

        repository.releasePack()
        assertEquals(listOf(0, 1, 0), repository.rendered)
        assertEquals(setOf(sampleLayerId(1)), repository.editedGiven[0]?.keys)
        assertSame(repository.contentOf(0), opened.viewModel.ready().frame)
        // The write went on with the packed cell.
        assertEquals(1, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves.single()))
    }

    @Test
    fun savedCells_leaveMemory_frameReadsStore() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(1, repository.saves.size)

        // The frame is opened again: its cell comes from the project, no longer from memory.
        opened.viewModel.onFrameClick(1)
        opened.viewModel.onFrameClick(0)
        assertEquals(listOf(0, 1, 0), repository.rendered)
        assertEquals(emptyMap<LayerId, ByteArray>(), repository.editedGiven[0])
    }

    @Test
    fun cleared_savesWhatIsLeft() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        assertTrue(repository.calls.isEmpty())

        opened.store.clear()
        assertEquals(1, repository.saves.size)
        assertEquals(setOf(sampleLayerId(1)), repository.stored[sampleFrameId(1)]?.keys)
        assertEquals(1, repository.thumbnailUpdates)
    }

    @Test
    fun clearedDuringSave_writeFinishes() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        repository.holdSave()
        opened.viewModel.onBackground()
        assertEquals(1, repository.saves.size)
        assertTrue(repository.stored.isEmpty())

        opened.store.clear()
        repository.releaseSave()
        assertEquals(setOf(sampleLayerId(1)), repository.stored[sampleFrameId(1)]?.keys)
        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.thumbnailUpdates)
    }

    @Test
    fun clearedWhilePacking_strokesStillWritten() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        // The frame is left; its strokes are still being packed when the screen goes.
        repository.holdPack()
        opened.viewModel.onFrameClick(1)

        opened.store.clear()
        assertTrue(repository.saves.isEmpty())

        repository.releasePack()
        assertEquals(1, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(setOf(sampleLayerId(1)), repository.stored[sampleFrameId(1)]?.keys)
    }

    /**
     * Runs [body] while no cell can be copied for saving. The copy works again afterwards, also when an assertion of
     * [body] fails: while it fails the timer tries again every 25 seconds, and runTest would never get idle.
     */
    private inline fun whileCopyFails(body: () -> Unit) {
        repository.copyFails = true
        try {
            body()
        } finally {
            repository.copyFails = false
        }
    }

    @Test
    fun copyFails_timerTriesAgain() = runTest {
        val opened = open()
        whileCopyFails {
            opened.viewModel.stroke()

            // No memory to copy the cell: nothing to write, the save failed, once reported (plan T-061).
            advanceTo(25_001)
            assertTrue(repository.saves.isEmpty())
            assertEquals(SaveStatus.FAILED, opened.viewModel.status())
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)
            assertEquals(listOf("Save: NO_MEMORY trigger=TIMER"), saveLogs(LogLevel.WARN))
        }

        advanceTimeBy(25_000)
        assertEquals(1, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
        assertEquals(1, opened.effects.size)
    }

    @Test
    fun copyFails_back_staysAndReports() = runTest {
        val opened = open()
        whileCopyFails {
            opened.viewModel.stroke()

            // Nothing could be copied, so nothing is written: Back stays and says so, as for a write that failed.
            opened.viewModel.onBackClick()
            assertTrue(repository.saves.isEmpty())
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)
            assertEquals(SaveStatus.FAILED, opened.viewModel.status())
            assertEquals(listOf("Save: NO_MEMORY trigger=BACK"), saveLogs(LogLevel.WARN))
            // The stroke is still on the screen, and still marked for the next try.
            assertEquals(brush.argb, repository.contentOf(0).layers.single().bitmap?.getPixel(200, 200))
            assertTrue(repository.contentOf(0).layers.single().edited)

            // The second Back leaves without another try.
            opened.viewModel.onBackClick()
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true), EditorEffect.Leave), opened.effects)
            assertTrue(repository.calls.isEmpty())
        }
    }

    @Test
    fun copyFails_export_noExportEffect() = runTest {
        val opened = open()
        whileCopyFails {
            opened.viewModel.stroke()

            opened.viewModel.onExportClick()
            assertTrue(repository.saves.isEmpty())
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)
        }

        // Control: once the cell can be copied, Export saves and opens.
        opened.viewModel.onExportClick()
        assertEquals(1, repository.saves.size)
        assertEquals(EditorEffect.Export(SAMPLE_PROJECT_ID), opened.effects.last())
    }

    @Test
    fun copyFailsAfterOtherFrameWritten_roundFails() = runTest {
        val opened = open()
        opened.viewModel.stroke(frame = 1)
        opened.viewModel.onFrameClick(4)
        whileCopyFails {
            opened.viewModel.stroke(frame = 5)

            // Frame 1 is written; the open frame could not be copied: the round still failed.
            opened.viewModel.onBackClick()
            assertEquals(1, repository.saves.size)
            assertEquals(firstCell, keys(repository.saves.single()))
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)
            assertEquals(SaveStatus.FAILED, opened.viewModel.status())
            assertEquals(listOf("Save: ok cells=1 trigger=BACK"), saveLogs(LogLevel.INFO))
            assertEquals(0, repository.thumbnailUpdates)
        }
    }

    /** As [whileCopyFails], for the PNG: while packing fails the timer tries again every 25 seconds. */
    private inline fun whilePackFails(body: () -> Unit) {
        repository.packFails = true
        try {
            body()
        } finally {
            repository.packFails = false
        }
    }

    @Test
    fun copyFailsAndWriteFails_back_reportedOnce() = runTest {
        val opened = open()
        opened.viewModel.stroke(frame = 1)
        opened.viewModel.onFrameClick(4)
        repository.outcomes += SaveOutcome.FAILED
        whileCopyFails {
            opened.viewModel.stroke(frame = 5)

            // The write of frame 1 fails and frame 5 could not be copied: one failure, told once.
            opened.viewModel.onBackClick()
            assertEquals(1, repository.saves.size)
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)
            assertEquals(listOf("Save: FAILED trigger=BACK"), saveLogs(LogLevel.WARN))
        }
    }

    @Test
    fun copyFails_thenUndoFirstStroke_statusSaved_exportOpens() = runTest {
        val opened = open()
        whileCopyFails {
            opened.viewModel.stroke()
            opened.viewModel.onExportClick()
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)

            // The stroke is taken back: the cell never had a file, so nothing is left to write.
            opened.viewModel.onUndoClick()
            assertNull(repository.contentOf(0).layers.single().bitmap)

            // Export now opens, and the status line says saved: no failure is left (plan T-061, review).
            opened.viewModel.onExportClick()
            assertEquals(EditorEffect.Export(SAMPLE_PROJECT_ID), opened.effects.last())
            assertEquals(SaveStatus.SAVED, opened.viewModel.status())
            assertTrue(repository.saves.isEmpty())
        }
    }

    @Test
    fun packFails_reportsAndTriesAgain() = runTest {
        val opened = open()
        whilePackFails {
            opened.viewModel.stroke()

            // The PNG could not be made: nothing is written over the cell, the save failed (plan T-061).
            opened.viewModel.onBackClick()
            assertTrue(repository.saves.isEmpty())
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)
            assertEquals(SaveStatus.FAILED, opened.viewModel.status())
            assertEquals(listOf("Save: NOT_PACKED trigger=BACK"), saveLogs(LogLevel.WARN))
            // The cell is marked again: the stroke is tried again.
            assertTrue(repository.contentOf(0).layers.single().edited)
        }

        advanceTo(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun packFailsForFrameLeft_reported() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        whilePackFails {
            // Leaving the frame packs its strokes; that fails, and the app goes on.
            opened.viewModel.onFrameClick(4)
            assertEquals(4, opened.viewModel.ready().frameIndex)

            opened.viewModel.onBackClick()
            assertTrue(repository.saves.isEmpty())
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)
            assertEquals(SaveStatus.FAILED, opened.viewModel.status())
        }
    }

    @Test
    fun packFailsForFrameLeft_thenRetries() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        whilePackFails {
            opened.viewModel.onFrameClick(4)
            opened.viewModel.onBackground()
            assertTrue(repository.saves.isEmpty())
            assertEquals(SaveStatus.FAILED, opened.viewModel.status())
        }

        // The strokes of the frame left are still in memory: the timer packs them again and writes them.
        advanceTimeBy(25_001)
        assertEquals(1, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun packFailsForFrameLeft_exportNotSilent() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        whilePackFails {
            opened.viewModel.onFrameClick(4)
            opened.viewModel.onBackClick()
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)

            // Still failing: Export tries again and says so, it does not just do nothing.
            opened.viewModel.onExportClick()
            assertEquals(
                listOf(saveFailed(SaveOutcome.FAILED, leaving = true), saveFailed(SaveOutcome.FAILED)),
                opened.effects,
            )
        }
    }

    @Test
    fun packFailsForFrameLeft_frameOpenedAgain_keepsStrokes() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        whilePackFails {
            opened.viewModel.onFrameClick(4)
            // The frame whose strokes could not be packed is opened from memory, not read again without them.
            opened.viewModel.onFrameClick(0)
            assertEquals(listOf(0, 4), repository.rendered)
            assertEquals(brush.argb, opened.viewModel.ready().frame?.layers?.single()?.bitmap?.getPixel(200, 200))
        }
        val packEditedBefore = repository.packEditedCalls

        // Open again, the frame is saved as the open frame, not packed again as a frame left behind.
        opened.viewModel.onBackground()
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
        assertEquals(packEditedBefore, repository.packEditedCalls)
    }

    @Test
    fun packFailsWhileFrameLeft_frameKept() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        // The timer takes the cell and packs it; the packing waits.
        repository.holdPack()
        advanceTo(25_001)
        // Frame 1 is left while it is packed: it has no mark any more, so leaving it packs nothing.
        opened.viewModel.onFrameClick(4)
        whilePackFails {
            repository.releasePack()
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)

            // The strokes are only in the frame left behind: it is kept, and opened from memory.
            opened.viewModel.onFrameClick(0)
            assertEquals(listOf(0, 4), repository.rendered)
            assertEquals(brush.argb, opened.viewModel.ready().frame?.layers?.single()?.bitmap?.getPixel(200, 200))
        }

        opened.viewModel.onBackground()
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(SaveStatus.SAVED, opened.viewModel.status())
    }

    @Test
    fun copyFails_backThenUndo_failureGone_nextBackSavesBeforeLeaving() = runTest {
        val opened = open()
        whileCopyFails {
            opened.viewModel.stroke()
            // Back stays: the next Back would leave without saving.
            opened.viewModel.onBackClick()
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true)), opened.effects)

            // The stroke is taken back; the round of the timer finds nothing left to write: no failure is left.
            opened.viewModel.onUndoClick()
            advanceTimeBy(25_001)
            assertEquals(SaveStatus.SAVED, opened.viewModel.status())
        }

        // A new stroke: Back saves it first, it does not leave without saving.
        opened.viewModel.stroke()
        opened.viewModel.onBackClick()
        assertEquals(1, repository.saves.size)
        assertEquals(firstCell, keys(repository.saves.single()))
        assertEquals(listOf(saveFailed(SaveOutcome.FAILED, leaving = true), EditorEffect.Leave), opened.effects)
    }

    @Test
    fun copyFails_undoThenFailsAgain_reportedAgain() = runTest {
        val opened = open()
        whileCopyFails {
            opened.viewModel.stroke()
            advanceTo(25_001)
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED)), opened.effects)

            // The stroke is taken back; the round of the timer finds nothing left to write: no failure is left.
            opened.viewModel.onUndoClick()
            advanceTimeBy(25_001)
            assertEquals(SaveStatus.SAVED, opened.viewModel.status())
            assertEquals(1, opened.effects.size)

            // A new failure is a new one: the timer says so again, it does not stay quiet.
            opened.viewModel.stroke()
            advanceTimeBy(25_001)
            assertEquals(listOf(saveFailed(SaveOutcome.FAILED), saveFailed(SaveOutcome.FAILED)), opened.effects)
        }
    }

    @Test
    fun packFailsForFrameLeft_undoOnOpenFrame_statusStaysUnsaved() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        whilePackFails {
            // The strokes of frame 1 could not be packed: the frame is kept in memory, no round has run yet.
            opened.viewModel.onFrameClick(4)
            opened.viewModel.stroke(frame = 5)
            // Nothing is left to write on the open frame, but frame 1 is still not saved.
            opened.viewModel.onUndoClick()
            assertNull(opened.viewModel.ready().frame?.layers?.single()?.bitmap)
            assertEquals(SaveStatus.UNSAVED, opened.viewModel.status())
            assertTrue(repository.saves.isEmpty())
        }
    }

    @Test
    fun timerSave_thumbnailOnBackgroundOnce() = runTest {
        val opened = open()
        opened.viewModel.stroke()
        advanceTo(25_001)
        assertEquals(listOf("save"), repository.calls)

        opened.viewModel.onBackground()
        assertEquals(listOf("save", "thumbnail"), repository.calls)

        opened.viewModel.onBackground()
        assertEquals(listOf("save", "thumbnail"), repository.calls)
    }
}
