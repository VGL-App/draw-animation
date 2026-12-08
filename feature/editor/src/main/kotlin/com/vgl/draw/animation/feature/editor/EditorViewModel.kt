package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The drawing screen (spec editor, KB-1, KB-2, KB-22). It shows a frame, remembers the frame and the tool chosen, and
 * draws the strokes of the pencil into the open frame. Nothing is written into the project by this version: the
 * strokes live in memory, also those of the frames left behind, and are lost when the screen is left (saving comes
 * with T-020). The first stroke on the device is remembered on the device (spec editor, KB-2).
 *
 * The editor flag is read once each time the project is opened ([open]); turning it off while the screen is open
 * does not close the screen, so nobody loses work in the middle of a drawing (plan T-018, question 2). The Export flag
 * is observed for as long as the screen is collected (ADR-0003).
 *
 * The frame and the tool are kept in the saved state, so they come back after a rotation and after the system
 * stopped the app. The frame is kept by its id: when that frame is gone on the next opening, the first one shows.
 */
@HiltViewModel
class EditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: EditorRepository,
    private val featureFlags: FeatureFlags,
    private val analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    // `exportEnabled` of a Ready state held here is a placeholder: [uiState] fills it from the flag.
    private val state = MutableStateFlow<EditorUiState>(EditorUiState.Loading)

    val uiState: StateFlow<EditorUiState> =
        combine(state, featureFlags.enabled(FeatureFlag.EXPORT)) { current, exportEnabled ->
            if (current is EditorUiState.Ready) current.copy(exportEnabled = exportEnabled) else current
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), EditorUiState.Loading)

    private val effectChannel = Channel<EditorEffect>(Channel.BUFFERED)
    val effects: Flow<EditorEffect> = effectChannel.receiveAsFlow()

    private var openJob: Job? = null
    private var frameJob: Job? = null

    /** PNG of the layers drawn on, for the frames left behind. Only in memory until T-020 saves them. */
    private val editedCells = mutableMapOf<FrameId, Map<LayerId, ByteArray>>()

    /** The frames whose strokes are still being packed. */
    private val packJobs = mutableMapOf<FrameId, Job>()
    private var firstStrokeChecked = false

    init {
        open()
    }

    /** Opens the project of the destination: when the screen opens, and again from "Try again". */
    fun open() {
        openJob?.cancel()
        frameJob?.cancel()
        state.value = EditorUiState.Loading
        openJob = viewModelScope.launch {
            if (!featureFlags.enabled(FeatureFlag.EDITOR).first()) {
                logger.info(LOG_TAG, "State: Disabled (editor off)")
                state.value = EditorUiState.Disabled
                return@launch
            }
            val id = savedState.get<String>(KEY_PROJECT_ID)?.let(ProjectId::parseOrNull)
            val project = id?.let { repository.open(it) }
            if (project == null || project.frames.isEmpty()) {
                logger.warn(LOG_TAG, "State: Failed (project not opened)")
                state.value = EditorUiState.Failed
                return@launch
            }
            logOpenOnce(project)
            val savedFrame = savedState.get<String>(KEY_FRAME)
            val frameIndex = project.frames.indexOfFirst { it.id.value == savedFrame }.coerceAtLeast(0)
            val savedTool = savedState.get<String>(KEY_TOOL)
            val tool = EditorTool.entries.firstOrNull { it.name == savedTool } ?: EditorTool.BRUSH
            state.value = EditorUiState.Ready(
                project = project,
                frameIndex = frameIndex,
                tool = tool,
                frame = null,
                exportEnabled = false,
            )
            logger.info(LOG_TAG, "State: Ready")
            showFrame(project, frameIndex)
        }
    }

    /**
     * Makes frame [index] (from 0) the current one. The frame left behind goes at once, its strokes are kept. A tap on
     * the current frame does nothing, unless that frame could not be read: then it is read again (a project may have
     * that one frame only).
     */
    fun onFrameClick(index: Int) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.project.frames.getOrNull(index) ?: return
        if (index == current.frameIndex && current.frame != null) return
        savedState[KEY_FRAME] = frame.id.value
        keepStrokes(current.frame)
        state.value = current.copy(frameIndex = index, frame = null)
        showFrame(current.project, index)
    }

    /** A stroke done on frame [frameId]; dropped when that frame is no longer the open one. */
    fun onStroke(frameId: FrameId, stroke: Stroke) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        if (current.tool != EditorTool.BRUSH || !frame.commit(current.activeLayerId, stroke)) return
        state.value = current.copy(revision = current.revision + 1)
        // For developers only: at the info level the strokes would push everything else out of a crash report.
        logger.debug(LOG_TAG, "Stroke: points=${stroke.points.size}")
        markFirstStrokeOnce()
    }

    // Skeletons of plan T-020: nothing is saved yet.
    fun onBackground() = Unit

    fun onBackClick() = Unit

    fun onExportClick() = Unit

    fun onToolClick(tool: EditorTool) {
        if (state.value !is EditorUiState.Ready) return
        savedState[KEY_TOOL] = tool.name
        state.update { if (it is EditorUiState.Ready) it.copy(tool = tool) else it }
        logger.info(LOG_TAG, "Tool: ${tool.name}")
    }

    /** One `project_open` per opening from the list or after creating: the mark survives a recreated view model. */
    private fun logOpenOnce(project: Project) {
        if (!project.isUserProject || savedState.get<Boolean>(KEY_OPENED) == true) return
        savedState[KEY_OPENED] = true
        analytics.log(
            AnalyticsEvent(
                EVENT_PROJECT_OPEN,
                mapOf(
                    PARAM_FRAME_COUNT to project.frames.size.toString(),
                    PARAM_LAYER_COUNT to project.layers.size.toString(),
                ),
            ),
        )
    }

    /**
     * Keeps the strokes of a frame left behind, in a job of its own: choosing other frames neither stops it nor waits
     * for it. Only opening the same frame again does.
     */
    private fun keepStrokes(frame: FrameContent?) {
        if (frame == null || frame.layers.none { it.edited }) return
        val id = frame.frameId
        val job = viewModelScope.launch {
            val packed = repository.packEdited(frame)
            editedCells[id] = editedCells[id].orEmpty() + packed
        }
        packJobs[id] = job
        job.invokeOnCompletion { packJobs.remove(id, job) }
    }

    /** At most one try each time the screen is opened, as `DeviceSettingsRepository` asks. */
    private fun markFirstStrokeOnce() {
        if (firstStrokeChecked) return
        firstStrokeChecked = true
        viewModelScope.launch {
            if (repository.firstStrokeDrawn()) return@launch
            if (repository.markFirstStrokeDrawn()) {
                logger.info(LOG_TAG, "First stroke: marked")
            } else {
                logger.warn(LOG_TAG, "First stroke: not marked")
            }
        }
    }

    private fun showFrame(project: Project, index: Int) {
        frameJob?.cancel()
        frameJob = viewModelScope.launch {
            val frame = try {
                val id = project.frames[index].id
                // Only the strokes of the frame about to open are waited for: waiting for another frame's would keep
                // this one closed, and what the user draws meanwhile would be lost.
                packJobs[id]?.join()
                repository.loadFrame(project, index, editedCells[id].orEmpty())
            } catch (e: IOException) {
                ensureActive()
                // The exception is not logged: its message may hold a path with the id of the project.
                logger.warn(LOG_TAG, "Frame not drawn: ${e.javaClass.simpleName}")
                effectChannel.trySend(EditorEffect.FrameFailed)
                return@launch
            }
            // A read that could not be stopped may still come back after another frame was chosen.
            ensureActive()
            state.update {
                if (it is EditorUiState.Ready && it.frameIndex == index) it.copy(frame = frame) else it
            }
        }
    }

    internal companion object {
        const val LOG_TAG = "Editor"

        /** The analytics event written when the drawing screen opens a project (spec editor, section 6). */
        const val EVENT_PROJECT_OPEN = "project_open"
        const val PARAM_FRAME_COUNT = "frame_count"
        const val PARAM_LAYER_COUNT = "layer_count"

        /** The name of the field of `EditorDestination`, as navigation writes it into the saved state. */
        const val KEY_PROJECT_ID = "projectId"
        const val KEY_OPENED = "opened"
        const val KEY_FRAME = "frame"
        const val KEY_TOOL = "tool"

        const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
