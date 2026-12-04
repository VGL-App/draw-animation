package com.vgl.draw.animation.feature.export

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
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
 * [ExportViewModel] over a repository in memory (plan T-042, section 4). The main dispatcher is unconfined and the
 * repository never waits, so the screen is open as soon as the view model is made. Robolectric: the preview is an
 * `ImageBitmap`.
 */
@RunWith(AndroidJUnit4::class)
class ExportViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeExportRepository()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private fun savedState(id: String = SAMPLE_PROJECT_ID.value) = SavedStateHandle(mapOf("projectId" to id))

    private fun viewModel(savedState: SavedStateHandle = savedState()) =
        ExportViewModel(savedState, repository, analytics, logger)

    private fun ExportViewModel.options(): ExportUiState.Options {
        val state = uiState.value
        assertTrue("expected Options, was $state", state is ExportUiState.Options)
        return state as ExportUiState.Options
    }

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
    fun logs_neverHoldProjectNameOrId() {
        val viewModel = viewModel()
        viewModel.onFormatClick(ExportFormat.GIF)
        viewModel.onFormatClick(ExportFormat.PNG_SEQUENCE)
        viewModel.onExtrasGranted(adWatched = true)
        viewModel.onResolutionClick(Resolution.P720)
        repository.project = null
        viewModel.open()
        val entries = logger.entries
        // Opening, a choice, the unlock and the failure are each logged, under the feature's tag.
        assertTrue("entries: $entries", entries.size >= 4)
        assertTrue(entries.all { it.tag == "Export" })
        assertTrue(entries.none { "Bouncing" in it.message || SAMPLE_PROJECT_ID.value in it.message })
        assertTrue(analytics.events.none { event -> event.params.values.any { "Bouncing" in it } })
    }
}
