package com.vgl.draw.animation.feature.export

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.data.ExportRepository
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The options of the Export screen (spec export, KB-1 to KB-3): format, quality and watermark of the project of the
 * destination. PNG sequence, Transparent GIF and turning the watermark off ([ExportExtra]) are locked until the
 * screen reports the rewarded action granted ([onExtrasGranted]); one grant opens the three for this visit of the
 * screen. Nothing is exported yet (T-045).
 *
 * The choices and the unlock are kept in the saved state, so they come back after a rotation and after the system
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
) : ViewModel() {
    private val state = MutableStateFlow<ExportUiState>(ExportUiState.Loading)
    val uiState: StateFlow<ExportUiState> = state.asStateFlow()

    private var openJob: Job? = null

    init {
        open()
    }

    /** Opens the project of the destination: when the screen opens, and again from "Try again". */
    fun open() {
        openJob?.cancel()
        state.value = ExportUiState.Loading
        openJob = viewModelScope.launch {
            val id = savedState.get<String>(KEY_PROJECT_ID)?.let(ProjectId::parseOrNull)
            val project = id?.let { repository.open(it) }
            if (project == null || project.frames.isEmpty()) {
                logger.warn(LOG_TAG, "State: Failed (project not opened)")
                state.value = ExportUiState.Failed
                return@launch
            }
            state.value = ExportUiState.Options(
                project = project,
                preview = null,
                options = savedOptions(project),
                extrasUnlocked = savedState.get<Boolean>(KEY_UNLOCKED) == true,
            )
            logger.info(LOG_TAG, "State: Options")
            try {
                val preview = repository.preview(project)
                state.update {
                    if (it is ExportUiState.Options && it.project === project) it.copy(preview = preview) else it
                }
            } catch (e: IOException) {
                // The screen works without the picture.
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
     * nothing: the dialog of a screen built again may report the same reward.
     */
    fun onExtrasGranted(adWatched: Boolean) {
        val current = state.value as? ExportUiState.Options ?: return
        if (current.extrasUnlocked) return
        val requested = ExportExtra.entries.firstOrNull { it.name == savedState.get<String>(KEY_REQUESTED) }
        val options = requested?.applyTo(current.options) ?: current.options
        savedState[KEY_UNLOCKED] = true
        save(options)
        state.value = current.copy(options = options, extrasUnlocked = true)
        logger.info(LOG_TAG, "Extras unlocked: ${requested?.code ?: "none"}, ad watched: $adWatched")
        if (adWatched && requested != null) {
            analytics.log(AnalyticsEvent(EVENT_EXPORT_OPTION_UNLOCK_REWARDED, mapOf(PARAM_OPTION to requested.code)))
        }
    }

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

        /** The name of the field of `ExportDestination`: navigation fills the saved state under it. */
        const val KEY_PROJECT_ID = "projectId"
        const val KEY_FORMAT = "format"
        const val KEY_RESOLUTION = "resolution"
        const val KEY_WATERMARK = "watermark"
        const val KEY_UNLOCKED = "unlocked"
        const val KEY_REQUESTED = "requested"
    }
}
