package com.vgl.draw.animation.feature.export

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.data.ExportRepository
import com.vgl.draw.animation.feature.export.data.ExportRunResult
import com.vgl.draw.animation.feature.export.data.ExportRunner
import com.vgl.draw.animation.feature.export.data.GallerySaveResult
import com.vgl.draw.animation.feature.export.data.GallerySaver
import com.vgl.draw.animation.feature.export.data.SavedExport
import com.vgl.draw.animation.feature.export.encode.ExportTimeline
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import kotlin.math.ceil
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Milliseconds that only go forward, for the time left of an export. */
fun interface ExportClock {
    fun elapsedRealtimeMillis(): Long
}

/**
 * The Export screen (spec export, KB-1 to KB-7). First the options: format, quality and watermark of the project of the
 * destination. PNG sequence, Transparent GIF and turning the watermark off ([ExportExtra]) are locked until the
 * screen reports the rewarded action granted ([onExtrasGranted]); one grant opens the three for this visit of the
 * screen. Then one export at a time, over an [ExportRunner] and a [GallerySaver]: it ends with the files in the
 * gallery, an error, a cancel, or the user leaving the app ([onLeftApp]). All but the first go back to the same
 * choices and leave nothing in the gallery.
 *
 * The choices, the unlock and a finished export are kept in the saved state, so they come back after the system
 * stopped the app; a screen opened again starts from the defaults, locked (spec export, question 2). The screen does
 * not read the Export flag: a flag going off never interrupts a visit (KB-10); the drawing screen hides its way in.
 * Logs never hold the id or the name of the project (ADR-0019).
 */
@HiltViewModel
class ExportViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: ExportRepository,
    private val analytics: Analytics,
    private val logger: AppLogger,
    private val runner: ExportRunner,
    private val clock: ExportClock,
    private val saver: GallerySaver,
) : ViewModel() {
    private val state = MutableStateFlow<ExportUiState>(ExportUiState.Loading)
    val uiState: StateFlow<ExportUiState> = state.asStateFlow()

    /** A finished lesson opened the screen, not the drawing screen (spec lessons, KB-7). */
    val fromLesson: Boolean = savedState.get<Boolean>(KEY_FROM_LESSON) == true

    /** True when the last export stopped because the user left the app, until the screen has said so. */
    val stoppedNotice: StateFlow<Boolean> = savedState.getStateFlow(KEY_STOPPED, false)

    private val refusals = MutableStateFlow<StorageRefusal?>(null)

    /** The user did not allow saving; said once, on the options. */
    val storageRefusal: StateFlow<StorageRefusal?> = refusals.asStateFlow()

    private var openJob: Job? = null
    private var exportJob: Job? = null

    init {
        // The system stopped the app during an export, whose job went with it.
        if (savedState.get<Boolean>(KEY_EXPORTING) == true) {
            savedState[KEY_EXPORTING] = false
            savedState[KEY_STOPPED] = true
        }
        viewModelScope.launch { discardFiles() }
        open()
    }

    /** Opens the project of the destination: when the screen opens, and again from "Try again". */
    fun open() {
        openJob?.cancel()
        state.value = ExportUiState.Loading
        openJob = viewModelScope.launch {
            val id = savedState.get<String>(KEY_PROJECT_ID)?.let(ProjectId::parseOrNull)
            val project = id?.let { repository.open(it) }
            val allowedMeanwhile = savedState.remove<Boolean>(KEY_ALLOWED) == true
            if (project == null || project.frames.isEmpty()) {
                logger.warn(LOG_TAG, "State: Failed (project not opened)")
                state.value = ExportUiState.Failed
                return@launch
            }
            val choices = ExportUiState.Options(
                project = project,
                preview = null,
                options = savedOptions(project),
                extrasUnlocked = savedState.get<Boolean>(KEY_UNLOCKED) == true,
            )
            val saved = keptExport()
            state.value = if (saved == null) choices else ExportUiState.Done(choices, saved)
            logger.info(LOG_TAG, if (saved == null) "State: Options" else "State: Done (again)")
            if (allowedMeanwhile) onExport()
            try {
                val preview = repository.preview(project)
                state.update {
                    // An export may have started, or ended, before the picture was read.
                    val current = it.choices
                    if (current?.project === project) it.withChoices(current.copy(preview = preview)) else it
                }
            } catch (e: IOException) {
                // The screen works without the picture.
                logger.warn(LOG_TAG, "Preview not read", e)
            } catch (e: OutOfMemoryError) {
                // An export may already be running next to it.
                logger.warn(LOG_TAG, "Preview not read", e)
            }
        }
    }

    /** True when [format] is still locked: nothing changed, and the screen asks for the rewarded ad. */
    fun onFormatClick(format: ExportFormat): Boolean = choose(ExportExtra.of(format)) { it.copy(format = format) }

    /** Never locked. A resolution above the project's is not offered and not taken: nothing is scaled up. */
    fun onResolutionClick(resolution: Resolution) {
        val project = (state.value as? ExportUiState.Options)?.project ?: return
        if (resolution > project.resolution) return
        choose(extra = null) { it.copy(resolution = resolution) }
    }

    /** True when turning the watermark off is still locked: nothing changed, and the screen asks for the ad. */
    fun onWatermarkChange(enabled: Boolean): Boolean =
        choose(if (enabled) null else ExportExtra.NO_WATERMARK) { it.copy(watermark = enabled) }

    /**
     * The rewarded action was granted: the three extras open and the one tapped last is applied, in one new state, so
     * the screen never shows the extras open with the tapped one not chosen. [adWatched]: an ad was really watched
     * for it, which alone is counted as `export_option_unlock_rewarded` (plan T-042, question 2). A second call does
     * nothing: the dialog of a screen built again may report the same reward. An ad that was still loading may be
     * watched after an export started: the extras open, and the options of that export stay as they were.
     */
    fun onExtrasGranted(adWatched: Boolean) {
        val current = state.value.choices ?: return
        if (current.extrasUnlocked) return
        val requested = ExportExtra.entries.firstOrNull { it.name == savedState.get<String>(KEY_REQUESTED) }
        val choosing = state.value is ExportUiState.Options
        val options = if (choosing && requested != null) requested.applyTo(current.options) else current.options
        savedState[KEY_UNLOCKED] = true
        save(options)
        state.update { it.withChoices(current.copy(options = options, extrasUnlocked = true)) }
        logger.info(LOG_TAG, "Extras unlocked: ${requested?.code ?: "none"}, ad watched: $adWatched")
        if (adWatched && requested != null) {
            analytics.log(AnalyticsEvent(EVENT_EXPORT_OPTION_UNLOCK_REWARDED, mapOf(PARAM_OPTION to requested.code)))
        }
    }

    /** Starts an export with the current choices, from the options or again after an error. */
    fun onExport() {
        val base = when (val current = state.value) {
            is ExportUiState.Options -> current
            is ExportUiState.Error -> current.base
            else -> return
        }
        savedState[KEY_STOPPED] = false
        savedState[KEY_EXPORTING] = true
        refusals.value = null
        val options = base.options
        analytics.log(
            AnalyticsEvent(
                EVENT_EXPORT_START,
                mapOf(
                    PARAM_FORMAT to options.format.code,
                    PARAM_QUALITY to if (options.resolution == Resolution.P1080) "1080p" else "720p",
                    PARAM_WATERMARK to options.watermark.toString(),
                ),
            ),
        )
        logger.info(LOG_TAG, "State: Exporting")
        state.value = ExportUiState.Exporting(
            base = base,
            framePreview = null,
            framesDone = 0,
            frameCount = base.project.frames.size,
            secondsLeft = null,
        )
        exportJob = viewModelScope.launch { export(base.project, options) }
    }

    /**
     * The system answered whether files may be saved (Android 8 and 9), asked for by a tap on the export button: the
     * export starts, or [storageRefusal] says why not, on the options: on the error it would cover the buttons.
     */
    fun onStorageAnswer(granted: Boolean, canAskAgain: Boolean) {
        logger.info(LOG_TAG, "Storage permission: granted=$granted, canAskAgain=$canAskAgain")
        if (granted) {
            exportAllowed()
        } else {
            state.update { if (it is ExportUiState.Error) it.base else it }
            refusals.value = StorageRefusal(canAskAgain)
        }
    }

    /** Back from the settings of the app, opened from the message: the export the user wanted starts. */
    fun onStorageSettingsReturn(granted: Boolean) {
        logger.info(LOG_TAG, "Back from the settings: storage granted=$granted")
        if (granted) exportAllowed()
    }

    /** The system may have stopped the app meanwhile: the export then waits until the project is open again. */
    private fun exportAllowed() {
        if (state.value is ExportUiState.Loading) savedState[KEY_ALLOWED] = true else onExport()
    }

    /** The message about [refusal] was answered, or shown to its end. */
    fun onStorageRefusalShown(refusal: StorageRefusal) {
        refusals.compareAndSet(refusal, null)
    }

    /** "Try again" of the error: the same export again, or the options when only another choice can help. */
    fun onTryAgain() {
        val error = state.value as? ExportUiState.Error ?: return
        if (error.reason == ExportFailure.SizeNotSupported) {
            logger.info(LOG_TAG, "State: Options")
            state.value = error.base
        } else {
            onExport()
        }
    }

    fun onCancel() {
        if (stopExport()) logger.info(LOG_TAG, "Export cancelled by the user")
    }

    /** The app went to the background: an export does not go on there (spec export, KB-7). */
    fun onLeftApp() {
        savedState.remove<Boolean>(KEY_ALLOWED)
        if (!stopExport()) return
        savedState[KEY_STOPPED] = true
        logger.info(LOG_TAG, "Export stopped: app left")
    }

    fun onStoppedNoticeShown() {
        savedState[KEY_STOPPED] = false
    }

    /**
     * Back to the options at once; the runner and the saver delete their files behind. False when nothing is being
     * exported.
     */
    private fun stopExport(): Boolean {
        val current = state.value as? ExportUiState.Exporting ?: return false
        exportJob?.cancel()
        endExport(current.base)
        return true
    }

    private fun endExport(next: ExportUiState) {
        savedState[KEY_EXPORTING] = false
        state.value = next
    }

    /**
     * One at a time, from the first frame to the last file deleted: an export started right after a cancel waits until
     * the one before has cleaned the gallery and thrown away its temporary files, else those of the new one would go.
     */
    private suspend fun export(project: Project, options: ExportOptions) = runner.turn.withLock {
        var made = false
        try {
            val result = withProgress(project) { progress ->
                // Noted in here: a cancel while the last picture is still being read would lose the result.
                runner.run(project, options, progress::onFrameDone).also { made = it is ExportRunResult.Done }
            }
            // The runner may come back with a result though the export was cancelled meanwhile.
            currentCoroutineContext().ensureActive()
            when (result) {
                is ExportRunResult.Done -> save(project, options, result.files)
                is ExportRunResult.Failed -> showError(options, result.reason)
            }
        } finally {
            if (made) discardFiles()
        }
    }

    private suspend fun save(project: Project, options: ExportOptions, files: ExportedFiles) {
        // Every frame is made; the copy takes a moment more.
        updateExporting { it.copy(framesDone = it.frameCount, secondsLeft = null) }
        when (val result = saver.save(project, options, files)) {
            // At once, with nothing that waits in between: a cancel now would leave the files in the gallery.
            is GallerySaveResult.Saved -> showDone(project, options, result.export)
            is GallerySaveResult.Failed -> {
                currentCoroutineContext().ensureActive()
                showError(options, result.reason)
            }
        }
    }

    private fun showDone(project: Project, options: ExportOptions, saved: SavedExport) {
        val base = state.value.choices ?: return
        keep(saved)
        endExport(ExportUiState.Done(base, saved))
        logger.info(LOG_TAG, "State: Done (${saved.uris.size})")
        val timeline = ExportTimeline(project.frames.map { it.hold }, project.frameRate.fps)
        analytics.log(
            AnalyticsEvent(
                EVENT_EXPORT_SUCCESS,
                mapOf(
                    PARAM_FORMAT to options.format.code,
                    PARAM_FRAME_COUNT to project.frames.size.toString(),
                    PARAM_DURATION_MS to (timeline.durationMicros / MICROS_PER_MILLI).toString(),
                ),
            ),
        )
    }

    private fun showError(options: ExportOptions, reason: ExportFailure) {
        val base = state.value.choices ?: return
        analytics.log(
            AnalyticsEvent(
                EVENT_EXPORT_FAIL,
                mapOf(
                    PARAM_FORMAT to options.format.code,
                    PARAM_REASON to if (reason is ExportFailure.LowStorage) "low_storage" else "other",
                ),
            ),
        )
        logger.warn(LOG_TAG, "State: Error ($reason)")
        endExport(ExportUiState.Error(base, reason))
    }

    /** "Share" was tapped. */
    fun onShared(result: OpenResult) = logger.info(LOG_TAG, "Share: $result")

    /** "Open in Gallery" was tapped. */
    fun onGalleryOpened(result: OpenResult) = logger.info(LOG_TAG, "Open in gallery: $result")

    /** Shows the progress and the frames being made while [block] runs. */
    private suspend fun <T> withProgress(project: Project, block: suspend (ExportProgress) -> T): T = coroutineScope {
        val progress = ExportProgress(clock)
        val watching = launch {
            launch {
                progress.latest.filter { it.framesDone > 0 }.collect { latest ->
                    updateExporting { it.copy(framesDone = latest.framesDone, secondsLeft = latest.secondsLeft) }
                }
            }
            showFrames(project, progress)
        }
        block(progress).also { watching.cancelAndJoin() }
    }

    /** Reads the newest frame made, at most one every [PREVIEW_PERIOD_MILLIS]: frames made meanwhile are skipped. */
    private suspend fun showFrames(project: Project, progress: ExportProgress) {
        progress.latest.filter { it.framesDone > 0 }.collect { latest ->
            try {
                val preview = repository.preview(project, latest.framesDone - 1)
                updateExporting { it.copy(framePreview = preview) }
            } catch (e: IOException) {
                // Only the type: the message may hold a path.
                logger.warn(LOG_TAG, "Frame being made not read: ${e.javaClass.simpleName}")
            } catch (_: OutOfMemoryError) {
                // Drawn next to the encoder; the picture before stays.
                logger.warn(LOG_TAG, "Frame being made not read: out of memory")
            }
            delay(PREVIEW_PERIOD_MILLIS)
        }
    }

    private fun updateExporting(change: (ExportUiState.Exporting) -> ExportUiState) {
        state.update { if (it is ExportUiState.Exporting) change(it) else it }
    }

    private suspend fun discardFiles() = withContext(NonCancellable) { runner.discard() }

    /** The value of the `format` parameter of the events. */
    private val ExportFormat.code: String get() = name.lowercase(Locale.ROOT)

    /**
     * Every choice goes through here. While [extra] is locked nothing changes: it is remembered as the one to apply
     * once the extras are granted, and true tells the screen to ask. Else [change] is applied, false.
     */
    private fun choose(extra: ExportExtra?, change: (ExportOptions) -> ExportOptions): Boolean {
        val current = state.value as? ExportUiState.Options ?: return false
        if (extra != null && !current.extrasUnlocked) {
            savedState[KEY_REQUESTED] = extra.name
            logger.info(LOG_TAG, "Locked option tapped: ${extra.code}")
            return true
        }
        val options = change(current.options)
        if (options != current.options) {
            save(options)
            state.value = current.copy(options = options)
            logger.info(LOG_TAG, "Options: ${options.format}, ${options.resolution}, watermark ${options.watermark}")
        }
        return false
    }

    private fun save(options: ExportOptions) {
        savedState[KEY_FORMAT] = options.format.name
        savedState[KEY_RESOLUTION] = options.resolution.name
        savedState[KEY_WATERMARK] = options.watermark
    }

    /**
     * Keeps the export for a screen that comes back after the system stopped the app: on a phone with little memory,
     * opening the gallery is enough. The done state is left only with the screen, whose saved state goes with it.
     */
    private fun keep(export: SavedExport) {
        // Above the most one share holds only the first is opened; one more than that still tells there are too many.
        savedState[KEY_DONE_URIS] = ArrayList(export.uris.take(MAX_SHARED_FILES + 1))
        savedState[KEY_DONE_MIME_TYPE] = export.mimeType
        savedState[KEY_DONE_BYTES] = export.totalBytes
        savedState[KEY_DONE_PATH] = export.path
    }

    private fun keptExport(): SavedExport? {
        return SavedExport(
            uris = savedState.get<ArrayList<Uri>>(KEY_DONE_URIS) ?: return null,
            mimeType = savedState.get<String>(KEY_DONE_MIME_TYPE) ?: return null,
            path = savedState.get<String>(KEY_DONE_PATH) ?: return null,
            totalBytes = savedState.get<Long>(KEY_DONE_BYTES) ?: return null,
        )
    }

    /** What was chosen before the system stopped the app; the defaults when the screen opens. */
    private fun savedOptions(project: Project): ExportOptions {
        val format = savedState.get<String>(KEY_FORMAT)
        val resolution = savedState.get<String>(KEY_RESOLUTION)
        return ExportOptions(
            format = ExportFormat.entries.firstOrNull { it.name == format } ?: ExportFormat.MP4,
            resolution = Resolution.entries.firstOrNull { it.name == resolution && it <= project.resolution }
                ?: project.resolution,
            watermark = savedState.get<Boolean>(KEY_WATERMARK) ?: true,
        )
    }

    internal companion object {
        const val LOG_TAG = "Export"

        /** A user opened the extra options by watching `export_rw_extra` (spec export, section 6). */
        const val EVENT_EXPORT_OPTION_UNLOCK_REWARDED = "export_option_unlock_rewarded"
        const val PARAM_OPTION = "option"

        /** An export started, also again after an error (spec export, section 6). */
        const val EVENT_EXPORT_START = "export_start"

        /** An export ended with an error (spec export, section 6). */
        const val EVENT_EXPORT_FAIL = "export_fail"

        /** An export is in the gallery (spec export, section 6). */
        const val EVENT_EXPORT_SUCCESS = "export_success"
        const val PARAM_FRAME_COUNT = "frame_count"
        const val PARAM_DURATION_MS = "duration_ms"
        const val PARAM_FORMAT = "format"
        const val PARAM_QUALITY = "quality"
        const val PARAM_WATERMARK = "watermark"
        const val PARAM_REASON = "reason"

        /** The names of the fields of `ExportDestination`: navigation fills the saved state under them. */
        const val KEY_PROJECT_ID = "projectId"
        const val KEY_FROM_LESSON = "fromLesson"
        const val KEY_FORMAT = "format"
        const val KEY_RESOLUTION = "resolution"
        const val KEY_WATERMARK = "watermark"
        const val KEY_UNLOCKED = "unlocked"
        const val KEY_REQUESTED = "requested"
        const val KEY_EXPORTING = "exporting"
        const val KEY_ALLOWED = "storage_allowed"
        const val KEY_STOPPED = "stopped"
        const val KEY_DONE_URIS = "done_uris"
        const val KEY_DONE_MIME_TYPE = "done_mime_type"
        const val KEY_DONE_BYTES = "done_bytes"
        const val KEY_DONE_PATH = "done_path"
        const val PREVIEW_PERIOD_MILLIS = 500L
        private const val MICROS_PER_MILLI = 1_000L
    }
}

/**
 * The progress of one export. [onFrameDone] is called on the encoding thread; [latest] is read on the main one. Each
 * export has its own, so a late frame of a cancelled export never shows in the next one.
 */
private class ExportProgress(private val clock: ExportClock) {
    data class Value(val framesDone: Int, val secondsLeft: Int?)

    private val values = MutableStateFlow(Value(framesDone = 0, secondsLeft = null))
    val latest: StateFlow<Value> = values.asStateFlow()

    /** When the first frame was done: decoding the sounds comes before it, and only once. */
    @Volatile
    private var firstDoneAt: Long? = null

    fun onFrameDone(done: Int, total: Int) {
        val now = clock.elapsedRealtimeMillis()
        val first = firstDoneAt ?: now.also { firstDoneAt = it }
        val value = Value(done, secondsLeft(done, total, now - first))
        values.update { if (done > it.framesDone) value else it }
    }

    private fun secondsLeft(done: Int, total: Int, elapsedMillis: Long): Int? {
        if (done < 2 || done >= total || elapsedMillis < MIN_ELAPSED_MILLIS) return null
        return ceil(elapsedMillis.toDouble() / (done - 1) * (total - done) / MILLIS_PER_SECOND).toInt()
    }

    private companion object {
        const val MIN_ELAPSED_MILLIS = 1_000L
        const val MILLIS_PER_SECOND = 1_000.0
    }
}
