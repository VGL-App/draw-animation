package com.vgl.draw.animation.feature.export

import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.data.ExportRunResult
import com.vgl.draw.animation.feature.export.data.GallerySaveResult
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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

/**
 * [ExportViewModel] over a repository in memory (plans T-042, T-045, section 4). The main dispatcher is unconfined and the
 * repository never waits, so the screen is open as soon as the view model is made. Robolectric: the preview is an
 * `ImageBitmap`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class ExportViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeExportRepository()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private var runner = FakeExportRunner()
    private val saver = FakeGallerySaver()
    private var now = 0L

    private fun savedState(id: String = SAMPLE_PROJECT_ID.value) = SavedStateHandle(mapOf("projectId" to id))

    private fun viewModel(savedState: SavedStateHandle = savedState()) =
        ExportViewModel(savedState, repository, analytics, logger, runner, { now }, saver)

    private fun ExportViewModel.options(): ExportUiState.Options {
        val state = uiState.value
        assertTrue("expected Options, was $state", state is ExportUiState.Options)
        return state as ExportUiState.Options
    }

    private fun ExportViewModel.exporting(): ExportUiState.Exporting {
        val state = uiState.value
        assertTrue("expected Exporting, was $state", state is ExportUiState.Exporting)
        return state as ExportUiState.Exporting
    }

    private fun events(name: String) = analytics.events.filter { it.name == name }

    /** The taps of the three locked options, each with what it asks for. */
    private val lockedTaps: List<Pair<ExportExtra, (ExportViewModel) -> Boolean>> = listOf(
        ExportExtra.PNG_SEQUENCE to { it.onFormatClick(ExportFormat.PNG_SEQUENCE) },
        ExportExtra.TRANSPARENT_GIF to { it.onFormatClick(ExportFormat.TRANSPARENT_GIF) },
        ExportExtra.NO_WATERMARK to { it.onWatermarkChange(false) },
    )

    private fun applied(extra: ExportExtra, options: ExportOptions): Boolean = when (extra) {
        ExportExtra.PNG_SEQUENCE -> options.format == ExportFormat.PNG_SEQUENCE
        ExportExtra.TRANSPARENT_GIF -> options.format == ExportFormat.TRANSPARENT_GIF
        ExportExtra.NO_WATERMARK -> !options.watermark
    }

    @Test
    fun defaults_followProject() {
        val state = viewModel().options()
        assertEquals(ExportOptions(ExportFormat.MP4, Resolution.P1080, watermark = true), state.options)
        assertFalse(state.extrasUnlocked)
        assertEquals(repository.project, state.project)

        // A 720p project opens at 720p and cannot go up.
        repository.project = sampleProject(resolution = Resolution.P720)
        val small = viewModel()
        assertEquals(ExportOptions(ExportFormat.MP4, Resolution.P720, watermark = true), small.options().options)
        small.onResolutionClick(Resolution.P1080)
        assertEquals(Resolution.P720, small.options().options.resolution)
    }

    @Test
    fun freeChoices_changeWithoutAsking() {
        val viewModel = viewModel()
        assertFalse(viewModel.onFormatClick(ExportFormat.GIF))
        assertEquals(ExportFormat.GIF, viewModel.options().options.format)
        viewModel.onResolutionClick(Resolution.P720)
        assertEquals(Resolution.P720, viewModel.options().options.resolution)
        viewModel.onResolutionClick(Resolution.P1080)
        assertEquals(Resolution.P1080, viewModel.options().options.resolution)
        assertFalse(viewModel.onFormatClick(ExportFormat.MP4))
        assertEquals(ExportFormat.MP4, viewModel.options().options.format)
        // Turning the watermark on is never locked.
        assertFalse(viewModel.onWatermarkChange(true))
        assertTrue(viewModel.options().options.watermark)
        assertFalse(viewModel.options().extrasUnlocked)
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun missingProject_failed_retryOpens() {
        repository.project = null
        val viewModel = viewModel()
        assertEquals(ExportUiState.Failed, viewModel.uiState.value)
        assertEquals(1, repository.opens)
        // Nothing to choose on a screen that did not open.
        assertFalse(viewModel.onFormatClick(ExportFormat.PNG_SEQUENCE))
        assertFalse(viewModel.onWatermarkChange(false))
        assertEquals(ExportUiState.Failed, viewModel.uiState.value)

        repository.project = sampleProject()
        viewModel.open()
        assertEquals(2, repository.opens)
        assertEquals(defaultOptions(), viewModel.options().options)

        // A project without frames and an id that is no id do not open either.
        repository.project = sampleProject(holds = emptyList())
        assertEquals(ExportUiState.Failed, viewModel().uiState.value)
        repository.project = sampleProject()
        assertEquals(ExportUiState.Failed, viewModel(savedState(id = "not-an-id")).uiState.value)
        assertEquals(ExportUiState.Failed, viewModel(SavedStateHandle()).uiState.value)
    }

    @Test
    fun previewFails_optionsStillWork() {
        // Control: a preview that can be read is shown.
        val readable = viewModel()
        assertSame(repository.image, readable.options().preview)
        assertTrue(logger.entries.none { it.level == LogLevel.WARN })

        repository.previewFails = true
        val viewModel = viewModel()
        assertNull(viewModel.options().preview)
        assertEquals(2, repository.previews)
        assertFalse(viewModel.onFormatClick(ExportFormat.GIF))
        assertEquals(ExportFormat.GIF, viewModel.options().options.format)
        val warning = logger.entries.single { it.level == LogLevel.WARN }
        assertEquals("Export", warning.tag)
        assertTrue("error kept: ${warning.error}", warning.error is IOException)
    }

    /** An export may run next to this read: too little memory for the picture is no reason to stop the app. */
    @Test
    fun previewOutOfMemory_optionsStillWork() {
        repository.previewError = OutOfMemoryError("bitmap")
        val viewModel = viewModel()
        assertNull(viewModel.options().preview)
        assertEquals("Preview not read", logger.entries.single { it.level == LogLevel.WARN }.message)
        viewModel.onExport()
        assertEquals(1, runner.runs.size)
    }

    @Test
    fun newViewModel_sameSavedState_keepsChoicesAndUnlock() {
        val saved = savedState()
        val first = viewModel(saved)
        assertTrue(first.onFormatClick(ExportFormat.TRANSPARENT_GIF))
        first.onExtrasGranted(adWatched = true)
        first.onResolutionClick(Resolution.P720)
        assertFalse(first.onWatermarkChange(false))
        val expected = ExportOptions(ExportFormat.TRANSPARENT_GIF, Resolution.P720, watermark = false)
        assertEquals(expected, first.options().options)
        assertTrue(first.options().extrasUnlocked)

        // The system stopped the app: a new view model over what was saved.
        val second = viewModel(saved)
        assertEquals(expected, second.options().options)
        assertTrue(second.options().extrasUnlocked)
        assertFalse(second.onFormatClick(ExportFormat.PNG_SEQUENCE))
        assertEquals(ExportFormat.PNG_SEQUENCE, second.options().options.format)
        // Still the one unlock: no second event.
        assertEquals(1, analytics.events.size)

        // Control: the screen opened again (a new saved state) starts from the defaults, locked.
        val reopened = viewModel(savedState())
        assertEquals(defaultOptions(), reopened.options().options)
        assertFalse(reopened.options().extrasUnlocked)
        assertTrue(reopened.onFormatClick(ExportFormat.PNG_SEQUENCE))
        assertEquals(ExportFormat.MP4, reopened.options().options.format)
    }

    @Test
    fun lockedOption_asksAndChangesNothing() {
        lockedTaps.forEach { (extra, tap) ->
            val viewModel = viewModel()
            val before = viewModel.uiState.value
            assertTrue("$extra asks", tap(viewModel))
            assertEquals("$extra changes nothing", before, viewModel.uiState.value)
            // Asked again, it asks again.
            assertTrue("$extra asks again", tap(viewModel))
            assertEquals(before, viewModel.uiState.value)
        }
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun granted_appliesTappedAndOpensAll() {
        lockedTaps.forEach { (extra, tap) ->
            val viewModel = viewModel()
            // Every value of the state, each seen as it is set: the collector runs inside the assignment.
            val seen = mutableListOf<ExportUiState>()
            val scope = CoroutineScope(Dispatchers.Unconfined)
            scope.launch { viewModel.uiState.collect { seen += it } }
            try {
                assertTrue("$extra asks", tap(viewModel))
                viewModel.onExtrasGranted(adWatched = true)

                val state = viewModel.options()
                assertTrue("$extra unlocked", state.extrasUnlocked)
                assertTrue("$extra applied: ${state.options}", applied(extra, state.options))
                // Only the tapped option changed.
                val expected = extra.applyTo(defaultOptions())
                assertEquals(expected, state.options)
                assertTrue("applyTo applies $extra", applied(extra, expected))

                // The two others are chosen without asking.
                lockedTaps.filter { it.first != extra }.forEach { (other, otherTap) ->
                    assertFalse("$other asks after the unlock", otherTap(viewModel))
                    assertTrue("$other applied", applied(other, viewModel.options().options))
                }
                // Back to the free ones and to the extras again, still without asking.
                assertFalse(viewModel.onFormatClick(ExportFormat.MP4))
                assertFalse(viewModel.onWatermarkChange(true))
                assertFalse(tap(viewModel))
                assertTrue(applied(extra, viewModel.options().options))

                // Never unlocked with the tapped option still not applied.
                val unlocked = seen.filterIsInstance<ExportUiState.Options>().filter { it.extrasUnlocked }
                assertTrue("$extra: unlocked states seen", unlocked.isNotEmpty())
                assertTrue(
                    "$extra: first unlocked state ${unlocked.first().options}",
                    applied(extra, unlocked.first().options),
                )
                assertTrue("$extra: states before the unlock seen", seen.size > unlocked.size)
            } finally {
                scope.cancel()
            }
        }
    }

    @Test
    fun unlock_logsOnlyWhenAdWatched() {
        lockedTaps.forEach { (extra, tap) ->
            val before = analytics.events.size
            val viewModel = viewModel()
            assertTrue(tap(viewModel))
            assertEquals("no event for the question", before, analytics.events.size)
            viewModel.onExtrasGranted(adWatched = true)
            assertEquals(
                listOf(AnalyticsEvent("export_option_unlock_rewarded", mapOf("option" to extra.code))),
                analytics.events.drop(before),
            )
            // The result arrives again (the dialog of a screen built again): nothing more.
            viewModel.onExtrasGranted(adWatched = true)
            viewModel.onExtrasGranted(adWatched = false)
            assertEquals(before + 1, analytics.events.size)
            assertTrue(applied(extra, viewModel.options().options))
        }
        assertEquals(
            listOf("png_sequence", "transparent_gif", "no_watermark"),
            analytics.events.map {
                it.params["option"]
            },
        )
        val logged = logger.entries.filter { it.message.startsWith("Extras unlocked") }.map { it.message }
        assertEquals("Extras unlocked: png_sequence, ad watched: true", logged.first())
        assertEquals(3, logged.size)

        // Opened without an ad (no ad twice, or the placement off): unlocked and applied, but not counted.
        val events = analytics.events.size
        val free = viewModel()
        assertTrue(free.onWatermarkChange(false))
        free.onExtrasGranted(adWatched = false)
        assertTrue(free.options().extrasUnlocked)
        assertFalse(free.options().options.watermark)
        assertFalse(free.onFormatClick(ExportFormat.PNG_SEQUENCE))
        assertEquals(events, analytics.events.size)
        assertNotNull(logger.entries.singleOrNull { it.message == "Extras unlocked: no_watermark, ad watched: false" })
    }

    @Test
    fun export_exportingThenProgress() {
        val viewModel = viewModel()
        viewModel.onFormatClick(ExportFormat.GIF)
        val base = viewModel.options()
        viewModel.onExport()

        assertEquals(ExportUiState.Exporting(base, null, 0, 48, null), viewModel.exporting())
        assertEquals(0, viewModel.exporting().percent)
        val run = runner.runs.single()
        assertSame(repository.project, run.project)
        assertEquals(ExportOptions(ExportFormat.GIF, Resolution.P1080, watermark = true), run.options)

        run.frameDone(29, 48)
        assertEquals(29, viewModel.exporting().framesDone)
        assertEquals(60, viewModel.exporting().percent)
        run.frameDone(47, 48)
        assertEquals("rounded down", 97, viewModel.exporting().percent)
        run.frameDone(48, 48)
        assertEquals(100, viewModel.exporting().percent)

        // Nothing is chosen, and no second export starts, meanwhile.
        assertFalse(viewModel.onFormatClick(ExportFormat.MP4))
        viewModel.onExport()
        assertEquals(1, runner.runs.size)
        assertEquals(ExportFormat.GIF, viewModel.exporting().base.options.format)
    }

    @Test
    fun progress_neverGoesBack() {
        val viewModel = viewModel()
        viewModel.onExport()
        val first = runner.runs.single()
        listOf(1, 3, 2).forEach { first.frameDone(it, 48) }
        assertEquals(3, viewModel.exporting().framesDone)

        // The last frame of a cancelled export comes when the next one has started.
        viewModel.onCancel()
        viewModel.onExport()
        first.frameDone(4, 48)
        assertEquals(0, viewModel.exporting().framesDone)
        runner.runs.last().frameDone(1, 48)
        assertEquals(1, viewModel.exporting().framesDone)
    }

    @Test
    fun secondsLeft_fromFramesDone() {
        val viewModel = viewModel()
        viewModel.onExport()
        val run = runner.runs.single()
        // The sounds take 5 s before the first frame, then each frame half a second.
        now = 5_000L
        run.frameDone(1, 48)
        assertNull(viewModel.exporting().secondsLeft)
        now += 500L
        run.frameDone(2, 48)
        assertNull("less than a second", viewModel.exporting().secondsLeft)
        for (done in 3..11) {
            now += 500L
            run.frameDone(done, 48)
        }
        // 37 frames of half a second.
        assertEquals(19, viewModel.exporting().secondsLeft)
        now += 18_500L
        run.frameDone(48, 48)
        assertNull("nothing left", viewModel.exporting().secondsLeft)
    }

    @Test
    fun preview_followsLatestFrame() = runTest {
        val viewModel = viewModel()
        assertEquals(listOf(0), repository.previewFrames)
        viewModel.onExport()
        assertNull(viewModel.exporting().framePreview)
        val run = runner.runs.single()
        repeat(10) {
            run.frameDone(it + 1, 48)
            advanceTimeBy(40L)
        }
        advanceTimeBy(1_000L)
        runCurrent()
        assertEquals("the first frame, then the newest", listOf(0, 0, 9), repository.previewFrames)
        assertSame(repository.image(9), viewModel.exporting().framePreview)

        // Pictures that cannot be read: the one before stays, the export goes on.
        repository.previewFails = true
        run.frameDone(11, 48)
        advanceTimeBy(501L)
        repository.previewFails = false
        repository.previewError = OutOfMemoryError("bitmap")
        run.frameDone(12, 48)
        advanceTimeBy(501L)
        assertEquals(listOf(0, 0, 9, 10, 11), repository.previewFrames)
        assertSame(repository.image(9), viewModel.exporting().framePreview)
        assertFalse(run.cancelled)

        // Read again, and no more after the export.
        repository.previewError = null
        run.frameDone(13, 48)
        advanceTimeBy(501L)
        assertSame(repository.image(12), viewModel.exporting().framePreview)
        viewModel.onCancel()
        run.frameDone(14, 48)
        advanceTimeBy(2_000L)
        assertEquals(12, repository.previewFrames.last())
    }

    @Test
    fun cancel_backToOptions() {
        val viewModel = viewModel()
        viewModel.onFormatClick(ExportFormat.PNG_SEQUENCE)
        viewModel.onExtrasGranted(adWatched = false)
        val before = viewModel.options()
        viewModel.onExport()
        val run = runner.runs.single()
        run.frameDone(29, 48)
        assertSame(repository.image(28), viewModel.exporting().framePreview)

        viewModel.onCancel()
        assertTrue(run.cancelled)
        assertEquals(before, viewModel.options())
        assertSame("the first frame again", repository.image, viewModel.options().preview)
        assertTrue(events("export_fail").isEmpty())
        assertFalse(viewModel.stoppedNotice.value)
        // Nothing to cancel any more.
        viewModel.onCancel()
        assertEquals(before, viewModel.options())
    }

    /** The runner failed at the moment of the cancel: the screen stays where the user went. */
    @Test
    fun cancelled_lateResultIgnored() {
        listOf(ExportRunResult.Failed(ExportFailure.Other), EMPTY_DONE).forEach { late ->
            runner.ignoresCancel = true
            val viewModel = viewModel()
            viewModel.onExport()
            viewModel.onCancel()
            val before = viewModel.options()
            val discards = runner.discards
            runner.runs.last().result.complete(late)
            assertEquals(before, viewModel.uiState.value)
            // The runner keeps the files of an export that finished: the screen has them deleted.
            assertEquals(if (late == EMPTY_DONE) discards + 1 else discards, runner.discards)
            assertTrue(events("export_fail").isEmpty())
            assertTrue("not saved", saver.saves.isEmpty())
        }
    }

    @Test
    fun exportBeforeFirstPreview_cancel_previewShows() {
        val gate = CompletableDeferred<Unit>()
        repository.previewGate = gate
        val viewModel = viewModel()
        assertNull(viewModel.options().preview)
        viewModel.onExport()
        gate.complete(Unit)
        assertSame(repository.image, viewModel.exporting().base.preview)
        viewModel.onCancel()
        assertSame(repository.image, viewModel.options().preview)
    }

    @Test
    fun grantedWhileExporting_kept() {
        val saved = savedState()
        val viewModel = viewModel(saved)
        assertTrue(viewModel.onFormatClick(ExportFormat.PNG_SEQUENCE))
        viewModel.onExport()
        viewModel.onExtrasGranted(adWatched = true)
        assertTrue(viewModel.exporting().base.extrasUnlocked)
        assertEquals("not the running export's", ExportFormat.MP4, viewModel.exporting().base.options.format)
        assertEquals(1, events("export_option_unlock_rewarded").size)

        viewModel.onCancel()
        assertTrue(viewModel.options().extrasUnlocked)
        assertEquals(defaultOptions(), viewModel.options().options)
        assertFalse(viewModel.onFormatClick(ExportFormat.PNG_SEQUENCE))
        assertTrue(viewModel(saved).options().extrasUnlocked)
    }

    @Test
    fun fails_error_retryFromZero() {
        val viewModel = viewModel()
        viewModel.onFormatClick(ExportFormat.GIF)
        val base = viewModel.options()
        viewModel.onExport()
        runner.runs.single().frameDone(29, 48)
        runner.runs.single().result.complete(ExportRunResult.Failed(ExportFailure.LowStorage(50)))
        assertEquals(ExportUiState.Error(base, ExportFailure.LowStorage(50)), viewModel.uiState.value)

        viewModel.onTryAgain()
        assertEquals(ExportUiState.Exporting(base, null, 0, 48, null), viewModel.uiState.value)
        assertEquals(2, runner.runs.size)
        assertEquals(base.options, runner.runs.last().options)
        assertEquals(2, events("export_start").size)

        runner.runs.last().result.complete(ExportRunResult.Failed(ExportFailure.Other))
        assertEquals(ExportUiState.Error(base, ExportFailure.Other), viewModel.uiState.value)
    }

    /** Trying the same size again cannot help: the options, to choose 720p (spec export, KB-6). */
    @Test
    fun sizeNotSupported_backToOptions() {
        val viewModel = viewModel()
        val base = viewModel.options()
        viewModel.onExport()
        runner.runs.single().result.complete(ExportRunResult.Failed(ExportFailure.SizeNotSupported))
        assertEquals(ExportUiState.Error(base, ExportFailure.SizeNotSupported), viewModel.uiState.value)
        assertEquals("other", events("export_fail").single().params["reason"])

        viewModel.onTryAgain()
        assertEquals(base, viewModel.uiState.value)
        assertEquals(1, runner.runs.size)
        assertEquals(1, events("export_start").size)
        viewModel.onResolutionClick(Resolution.P720)
        viewModel.onExport()
        assertEquals(Resolution.P720, runner.runs.last().options.resolution)
    }

    @Test
    fun events_startAndFail() {
        val viewModel = viewModel()
        viewModel.onExport()
        viewModel.onExport()
        assertEquals(
            listOf(
                AnalyticsEvent("export_start", mapOf("format" to "mp4", "quality" to "1080p", "watermark" to "true")),
            ),
            analytics.events,
        )
        runner.runs.last().result.complete(ExportRunResult.Failed(ExportFailure.LowStorage(10)))
        assertEquals(
            AnalyticsEvent("export_fail", mapOf("format" to "mp4", "reason" to "low_storage")),
            analytics.events.last(),
        )

        val other = viewModel()
        other.onFormatClick(ExportFormat.TRANSPARENT_GIF)
        other.onExtrasGranted(adWatched = false)
        other.onWatermarkChange(false)
        other.onResolutionClick(Resolution.P720)
        other.onExport()
        assertEquals(
            AnalyticsEvent(
                "export_start",
                mapOf("format" to "transparent_gif", "quality" to "720p", "watermark" to "false"),
            ),
            analytics.events.last(),
        )
        runner.runs.last().result.complete(ExportRunResult.Failed(ExportFailure.Other))
        assertEquals(
            AnalyticsEvent("export_fail", mapOf("format" to "transparent_gif", "reason" to "other")),
            analytics.events.last(),
        )

        // Neither a cancel nor leaving the app is a failure.
        other.onTryAgain()
        other.onCancel()
        other.onExport()
        other.onLeftApp()
        assertEquals(2, events("export_fail").size)
        assertEquals(4, events("export_start").size)
    }

    @Test
    fun leftApp_stopsAndNotes() {
        val viewModel = viewModel()
        // Nothing running: nothing to say.
        viewModel.onLeftApp()
        assertFalse(viewModel.stoppedNotice.value)

        viewModel.onExport()
        viewModel.onLeftApp()
        assertTrue(runner.runs.single().cancelled)
        assertEquals(defaultOptions(), viewModel.options().options)
        assertTrue(viewModel.stoppedNotice.value)
        viewModel.onStoppedNoticeShown()
        assertFalse(viewModel.stoppedNotice.value)
    }

    @Test
    fun killedWhileExporting_notice() {
        val saved = savedState()
        val first = viewModel(saved)
        first.onFormatClick(ExportFormat.GIF)
        first.onExport()

        // The system stopped the app: a new view model over what was saved, and nothing of the old process.
        runner = FakeExportRunner()
        val second = viewModel(saved)
        assertEquals(ExportFormat.GIF, second.options().options.format)
        assertTrue(second.stoppedNotice.value)
        second.onStoppedNoticeShown()
        assertFalse(viewModel(saved).stoppedNotice.value)

        // Control: every end of an export takes the mark away.
        val ends: List<(ExportViewModel) -> Unit> = listOf(
            { it.onCancel() },
            {
                runner.runs.last().result.complete(EMPTY_DONE)
                saver.saves.last().result.complete(GallerySaveResult.Saved(savedExport()))
            },
            { runner.runs.last().result.complete(ExportRunResult.Failed(ExportFailure.Other)) },
            {
                runner.runs.last().result.complete(EMPTY_DONE)
                saver.saves.last().result.complete(GallerySaveResult.Failed(ExportFailure.Other))
            },
        )
        ends.forEach { end ->
            val state = savedState()
            val viewModel = viewModel(state)
            viewModel.onExport()
            end(viewModel)
            assertFalse(viewModel(state).stoppedNotice.value)
        }

        // Made but not saved yet: still an export the system stopped.
        val state = savedState()
        viewModel(state).onExport()
        runner.runs.last().result.complete(EMPTY_DONE)
        assertTrue(viewModel(state).stoppedNotice.value)
    }

    /** What a new process gets: the saved state written to bytes and read again. */
    private fun throughParcel(state: SavedStateHandle): SavedStateHandle {
        val written = Parcel.obtain()
        val read = Parcel.obtain()
        try {
            written.writeBundle(state.savedStateProvider().saveState())
            val bytes = written.marshall()
            assertTrue("${bytes.size} bytes", bytes.size < 200_000)
            read.unmarshall(bytes, 0, bytes.size)
            read.setDataPosition(0)
            return SavedStateHandle.createHandle(read.readBundle(javaClass.classLoader), null)
        } finally {
            written.recycle()
            read.recycle()
        }
    }

    /** Opening the gallery is enough for a phone with little memory to stop the app. */
    @Test
    fun killedWhenDone_showsDoneAgain() {
        for (count in listOf(1, 3, 501, 600)) {
            val state = savedState()
            val first = viewModel(state)
            first.onFormatClick(ExportFormat.GIF)
            first.exportMade()
            val export = savedExport(count = count, path = "Pictures/Frameloop/Ball/", mimeType = "image/png")
            saver.saves.last().result.complete(GallerySaveResult.Saved(export))
            val events = analytics.events.size

            val again = viewModel(throughParcel(state))
            assertFalse(again.stoppedNotice.value)
            val done = again.uiState.value as ExportUiState.Done
            // Above the most one share holds, the rest is never used: not kept, so the saved state stays small.
            assertEquals(export.copy(uris = export.uris.take(MAX_SHARED_FILES + 1)), done.saved)
            assertEquals(ExportFormat.GIF, done.base.options.format)
            assertEquals("counted once", events, analytics.events.size)
        }
        // Control: an error is not kept.
        val state = savedState()
        viewModel(state).onExport()
        runner.runs.last().result.complete(ExportRunResult.Failed(ExportFailure.Other))
        assertTrue(viewModel(state).uiState.value is ExportUiState.Options)
    }

    private val made = ExportRunResult.Done(ExportedFiles(listOf(File("animation.mp4")), 2_400_000L))

    private fun ExportViewModel.exportMade() {
        onExport()
        runner.runs.last().result.complete(made)
    }

    @Test
    fun done_savesThenShows() {
        val viewModel = viewModel()
        viewModel.onFormatClick(ExportFormat.GIF)
        val base = viewModel.options()
        viewModel.onExport()
        runner.runs.single().frameDone(29, 48)
        assertTrue(saver.saves.isEmpty())
        runner.runs.single().result.complete(made)

        val save = saver.saves.single()
        assertEquals(made.files, save.files)
        assertEquals(repository.project, save.project)
        assertEquals(base.options, save.options)
        // Copying: every frame is made, and no time is told.
        assertEquals(48, viewModel.exporting().framesDone)
        assertNull(viewModel.exporting().secondsLeft)
        assertEquals("the files are still needed", 1, runner.discards)

        save.result.complete(GallerySaveResult.Saved(savedExport()))
        assertEquals(ExportUiState.Done(base, savedExport()), viewModel.uiState.value)
        assertEquals(2, runner.discards)
        // Nothing to cancel, nothing to export from here.
        viewModel.onCancel()
        viewModel.onLeftApp()
        viewModel.onExport()
        assertEquals(ExportUiState.Done(base, savedExport()), viewModel.uiState.value)
        assertFalse(viewModel.stoppedNotice.value)
        assertEquals(1, runner.runs.size)
    }

    @Test
    fun cancelWhileSaving_backToOptions() {
        val ways: List<(ExportViewModel) -> Unit> = listOf({ it.onCancel() }, { it.onLeftApp() })
        ways.forEachIndexed { index, leave ->
            val viewModel = viewModel()
            viewModel.exportMade()
            val discards = runner.discards
            leave(viewModel)
            assertTrue(saver.saves.last().cancelled)
            assertEquals(defaultOptions(), viewModel.options().options)
            assertEquals(discards + 1, runner.discards)
            assertEquals(index == 1, viewModel.stoppedNotice.value)
        }
        assertTrue(events("export_success").isEmpty())
        assertTrue(events("export_fail").isEmpty())
    }

    /** The files of the new export must not go with those of the cancelled one, still being deleted. */
    @Test
    fun exportAgain_waitsForCleaning() {
        val viewModel = viewModel()
        viewModel.exportMade()
        val gate = CompletableDeferred<Unit>()
        saver.cleanGate = gate
        viewModel.onCancel()
        viewModel.onExport()
        assertEquals("shows at once", 0, viewModel.exporting().framesDone)
        assertEquals("but waits", 1, runner.runs.size)
        assertEquals(1, runner.discards)
        // One more that is cancelled while it waits, and the third still waits for the first.
        viewModel.onCancel()
        viewModel.onExport()
        assertEquals(1, runner.runs.size)

        saver.cleanGate = null
        val discardGate = CompletableDeferred<Unit>()
        runner.discardGate = discardGate
        gate.complete(Unit)
        assertEquals("the temporary files are still there", 1, runner.runs.size)
        discardGate.complete(Unit)
        assertEquals("the first cleaned up", 2, runner.discards)
        assertEquals(2, runner.runs.size)
        runner.runs.last().result.complete(made)
        saver.saves.last().result.complete(GallerySaveResult.Saved(savedExport()))
        assertTrue(viewModel.uiState.value is ExportUiState.Done)
        assertEquals(3, runner.discards)
    }

    /** The screen closed and opened again is another view model over the same runner. */
    @Test
    fun exportOnNewScreen_waitsForCleaning() {
        val old = viewModel()
        old.exportMade()
        val gate = CompletableDeferred<Unit>()
        saver.cleanGate = gate
        old.onCancel()
        val new = viewModel()
        new.onExport()
        assertEquals("waits", 1, runner.runs.size)
        saver.cleanGate = null
        val discards = runner.discards
        val discardGate = CompletableDeferred<Unit>()
        runner.discardGate = discardGate
        gate.complete(Unit)
        assertEquals("the temporary files are still there", 1, runner.runs.size)
        discardGate.complete(Unit)
        assertEquals("the old one cleaned up", discards + 1, runner.discards)
        assertEquals(2, runner.runs.size)
        runner.runs.last().result.complete(made)
        saver.saves.last().result.complete(GallerySaveResult.Saved(savedExport()))
        assertTrue(new.uiState.value is ExportUiState.Done)
    }

    /** Saved is saved: a cancel while the temporary files are being deleted changes nothing. */
    @Test
    fun saved_doneBeforeDiscard() {
        val viewModel = viewModel()
        viewModel.exportMade()
        val gate = CompletableDeferred<Unit>()
        runner.discardGate = gate
        saver.saves.single().result.complete(GallerySaveResult.Saved(savedExport()))
        assertEquals("discard waits", 1, runner.discards)
        assertTrue(viewModel.uiState.value is ExportUiState.Done)
        viewModel.onCancel()
        viewModel.onLeftApp()
        assertTrue(viewModel.uiState.value is ExportUiState.Done)
        gate.complete(Unit)
        assertEquals(2, runner.discards)
        assertEquals(1, events("export_success").size)
    }

    @Test
    fun saveFails_error() {
        val viewModel = viewModel()
        val base = viewModel.options()
        viewModel.exportMade()
        saver.saves.single().result.complete(GallerySaveResult.Failed(ExportFailure.LowStorage(20)))
        assertEquals(ExportUiState.Error(base, ExportFailure.LowStorage(20)), viewModel.uiState.value)
        assertEquals("low_storage", events("export_fail").single().params["reason"])
        assertTrue(events("export_success").isEmpty())
        assertEquals(2, runner.discards)

        // The files are gone: from the first frame again.
        viewModel.onTryAgain()
        assertEquals(ExportUiState.Exporting(base, null, 0, 48, null), viewModel.uiState.value)
        assertEquals(2, runner.runs.size)
    }

    @Test
    fun storageAnswer_startsOrSaysWhy() {
        val viewModel = viewModel()
        viewModel.onStorageAnswer(granted = false, canAskAgain = true)
        val first = viewModel.storageRefusal.value!!
        assertTrue(first.canAskAgain)
        assertTrue(viewModel.uiState.value is ExportUiState.Options)
        assertTrue(runner.runs.isEmpty())
        assertTrue("nothing started", events("export_start").isEmpty())

        // The end of an old message does not take the new one away.
        viewModel.onStorageAnswer(granted = false, canAskAgain = false)
        viewModel.onStorageRefusalShown(first)
        assertFalse(viewModel.storageRefusal.value!!.canAskAgain)

        viewModel.onStorageSettingsReturn(granted = false)
        assertTrue(runner.runs.isEmpty())
        viewModel.onStorageSettingsReturn(granted = true)
        assertEquals(1, runner.runs.size)
        assertNull("the message goes", viewModel.storageRefusal.value)
        assertEquals(1, events("export_start").size)
    }

    /** "Try again" asks too. */
    @Test
    fun storageRefused_onError_backToOptions() {
        val viewModel = viewModel()
        viewModel.onFormatClick(ExportFormat.GIF)
        viewModel.onExport()
        runner.runs.single().result.complete(ExportRunResult.Failed(ExportFailure.Other))
        assertTrue(viewModel.uiState.value is ExportUiState.Error)
        viewModel.onStorageAnswer(granted = false, canAskAgain = true)
        assertEquals(ExportFormat.GIF, viewModel.options().options.format)
        assertTrue(viewModel.storageRefusal.value!!.canAskAgain)
    }

    /** The system stopped the app under its question or the settings: allowed before the project is open again. */
    @Test
    fun storageAllowed_whileOpening_startsOnceOpen() {
        val allow = listOf<(ExportViewModel) -> Unit>(
            { it.onStorageAnswer(granted = true, canAskAgain = true) },
            { it.onStorageSettingsReturn(granted = true) },
        )
        allow.forEachIndexed { index, answer ->
            repository.openGate = CompletableDeferred()
            val viewModel = viewModel()
            answer(viewModel)
            assertEquals("not before it is open", index, runner.runs.size)
            repository.openGate!!.complete(Unit)
            assertEquals(index + 1, runner.runs.size)
            assertTrue(viewModel.uiState.value is ExportUiState.Exporting)
            // Once: opened again, it does not start by itself.
            viewModel.onCancel()
            viewModel.open()
            assertEquals(index + 1, runner.runs.size)
        }

        // Left again before it was open.
        repository.openGate = CompletableDeferred()
        val left = viewModel()
        left.onStorageSettingsReturn(granted = true)
        left.onLeftApp()
        repository.openGate!!.complete(Unit)
        assertTrue(left.uiState.value is ExportUiState.Options)
        assertEquals(2, runner.runs.size)
    }

    @Test
    fun success_event() {
        fun event(project: Project): AnalyticsEvent {
            repository.project = project
            viewModel().exportMade()
            saver.saves.last().result.complete(GallerySaveResult.Saved(savedExport()))
            return events("export_success").last()
        }
        assertEquals(
            mapOf("format" to "mp4", "frame_count" to "48", "duration_ms" to "4000"),
            event(sampleProject()).params,
        )
        // Held frames last longer and are still one frame each.
        assertEquals(
            mapOf("format" to "mp4", "frame_count" to "3", "duration_ms" to "500"),
            event(sampleProject(holds = listOf(1, 4, 1))).params,
        )
        assertEquals(2, events("export_success").size)
    }

    @Test
    fun logs_saveNeverHoldNamePathOrUri() {
        val viewModel = viewModel()
        viewModel.exportMade()
        saver.saves.last().result.complete(GallerySaveResult.Failed(ExportFailure.Other))
        viewModel.onTryAgain()
        runner.runs.last().result.complete(made)
        saver.saves.last().result.complete(GallerySaveResult.Saved(savedExport()))
        OpenResult.entries.forEach {
            viewModel.onShared(it)
            viewModel.onGalleryOpened(it)
        }
        val messages = logger.entries.map { it.message }
        assertTrue("$messages", "State: Done (1)" in messages)
        assertTrue(messages.containsAll(listOf("Share: OPENED", "Open in gallery: FILE_GONE")))
        for (secret in listOf("Bouncing", "Frameloop/", "content://", "animation.mp4")) {
            assertTrue("$secret in $messages", messages.none { secret in it })
        }
    }

    @Test
    fun opens_discardsLeftovers() {
        assertEquals(0, runner.discards)
        viewModel()
        assertEquals(1, runner.discards)
    }

    @Test
    fun logs_neverHoldProjectNameOrId() {
        val viewModel = viewModel()
        viewModel.onFormatClick(ExportFormat.GIF)
        viewModel.onFormatClick(ExportFormat.PNG_SEQUENCE)
        viewModel.onExtrasGranted(adWatched = true)
        viewModel.onResolutionClick(Resolution.P720)
        viewModel.onExport()
        viewModel.onCancel()
        viewModel.onExport()
        viewModel.onLeftApp()
        viewModel.onExport()
        runner.runs.last().result.complete(ExportRunResult.Failed(ExportFailure.LowStorage(50)))
        repository.project = null
        viewModel.open()
        val entries = logger.entries
        val messages = entries.map { it.message }
        assertEquals(3, messages.count { it == "State: Exporting" })
        assertTrue("Export cancelled by the user" in messages)
        assertTrue("Export stopped: app left" in messages)
        assertTrue(messages.any { it.startsWith("State: Error (LowStorage") })
        // Opening, a choice, the unlock and the failure are each logged, under the feature's tag.
        assertTrue("entries: $entries", entries.size >= 4)
        assertTrue(entries.all { it.tag == "Export" })
        assertTrue(entries.none { "Bouncing" in it.message || SAMPLE_PROJECT_ID.value in it.message })
        assertTrue(analytics.events.none { event -> event.params.values.any { "Bouncing" in it } })
    }
}
