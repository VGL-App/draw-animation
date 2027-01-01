package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.PointF
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.lessons.content.LessonPack
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.EffectSource
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.feature.editor.data.BASIC_EFFECTS_PACK
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.data.EffectPack
import com.vgl.draw.animation.feature.editor.data.EffectSetResult
import com.vgl.draw.animation.feature.editor.data.FrameThumbnails
import com.vgl.draw.animation.feature.editor.data.MusicFile
import com.vgl.draw.animation.feature.editor.data.ReferenceImport
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.data.SoundPlayer
import com.vgl.draw.animation.feature.editor.data.SoundSource
import com.vgl.draw.animation.feature.editor.data.VoiceRecorder
import com.vgl.draw.animation.feature.editor.drawing.AddLayerStep
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.EditorStep
import com.vgl.draw.animation.feature.editor.drawing.EraseAllStep
import com.vgl.draw.animation.feature.editor.drawing.FillStep
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.FramesStep
import com.vgl.draw.animation.feature.editor.drawing.GroupStep
import com.vgl.draw.animation.feature.editor.drawing.HoldRange
import com.vgl.draw.animation.feature.editor.drawing.PatchStep
import com.vgl.draw.animation.feature.editor.drawing.PlaybackTimeline
import com.vgl.draw.animation.feature.editor.drawing.ReferencePlacement
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.SelectionChange
import com.vgl.draw.animation.feature.editor.drawing.SelectionGrip
import com.vgl.draw.animation.feature.editor.drawing.SelectionMode
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.ShapeKind
import com.vgl.draw.animation.feature.editor.drawing.SoundPlacement
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokeStep
import com.vgl.draw.animation.feature.editor.drawing.TextFont
import com.vgl.draw.animation.feature.editor.drawing.TextRasterizer
import com.vgl.draw.animation.feature.editor.drawing.UndoHistory
import com.vgl.draw.animation.feature.editor.drawing.commitEraseAll
import com.vgl.draw.animation.feature.editor.drawing.commitFill
import com.vgl.draw.animation.feature.editor.drawing.commitPatch
import com.vgl.draw.animation.feature.editor.drawing.commitStep
import com.vgl.draw.animation.feature.editor.drawing.copyOf
import com.vgl.draw.animation.feature.editor.drawing.copySelection
import com.vgl.draw.animation.feature.editor.drawing.deleteSelection
import com.vgl.draw.animation.feature.editor.drawing.dragTransform
import com.vgl.draw.animation.feature.editor.drawing.drawShape
import com.vgl.draw.animation.feature.editor.drawing.indexAfterRemove
import com.vgl.draw.animation.feature.editor.drawing.insertBlank
import com.vgl.draw.animation.feature.editor.drawing.insertCopies
import com.vgl.draw.animation.feature.editor.drawing.liftSelection
import com.vgl.draw.animation.feature.editor.drawing.limited
import com.vgl.draw.animation.feature.editor.drawing.moveSelection
import com.vgl.draw.animation.feature.editor.drawing.onionFrames
import com.vgl.draw.animation.feature.editor.drawing.pro
import com.vgl.draw.animation.feature.editor.drawing.rangeBetween
import com.vgl.draw.animation.feature.editor.drawing.removeFrames
import com.vgl.draw.animation.feature.editor.drawing.shapeBounds
import com.vgl.draw.animation.feature.editor.drawing.withCameraKey
import com.vgl.draw.animation.feature.editor.drawing.withHold
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import kotlin.math.floor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The drawing screen (spec editor, KB-1, KB-2, KB-11, KB-22). It shows a frame, remembers the frame and the tool
 * chosen, and draws the strokes of the pencil into the open frame. The first stroke on the device is remembered on the
 * device (spec editor, KB-2).
 *
 * Every stroke is a step of the history (spec editor, KB-11): [onUndoClick] takes the latest step back, [onRedoClick]
 * does it again, for the latest [MAX_UNDO_STEPS] steps. The history lives as long as this view model: it survives a
 * rotation, and is gone once the screen is left or the system stopped the app. Undos, redos and the strokes done
 * while one of them runs go one after the other; a step of another frame opens that frame first. A step applied
 * marks the drawing as not saved, as a stroke does.
 *
 * The strokes are saved by the screen itself (spec editor, KB-16): the cells drawn on are written into the project
 * [AUTOSAVE_DELAY_MILLIS] after the first stroke not saved yet, at once when the app goes to the background
 * ([onBackground]) and when the screen is cleared, and before the screen is left by Back ([onBackClick]) or for the
 * Export screen ([onExportClick]). Every write goes through [requestSave], one round at a time. A write that fails is
 * reported, the strokes stay in memory and on the screen, and the timer tries again.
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
    private val soundSource: SoundSource,
    private val recorder: VoiceRecorder,
    private val soundPlayer: SoundPlayer,
) : ViewModel() {
    // `exportEnabled` of a Ready state held here is a placeholder: [uiState] fills it from the flag.
    private val state = MutableStateFlow<EditorUiState>(EditorUiState.Loading)

    /**
     * The pressure switches turned in this opening, by brush: they win over what is kept on the device, so a write
     * that failed does not turn the switch back. A brush leaves once its latest write is done.
     */
    private val pressureInSession = MutableStateFlow<Map<BrushKind, Boolean>>(emptyMap())

    /** The latest write of a pressure switch; each one waits for the one before, so they land in order. */
    private var pressureWriteJob: Job? = null

    /** How many pressure switches were turned: the latest write knows it is the latest. */
    private var pressureWrites = 0

    /**
     * When the pack of pro brushes was opened by a reward in this opening: it wins over what is kept on the device, so
     * a write that failed still leaves the pack open until the screen is left (spec editor, KB-3).
     */
    private val proUnlockedInSession = MutableStateFlow<Long?>(null)

    /** The time of the pack read last from the device, while the screen is collected. */
    private var proKeptAt: Long? = null

    /**
     * Whether the pack of pro brushes is open, worked out again when its time changes and once more when its 24 hours
     * end, so the locks come back while the screen is open. The wall clock is read again after each wait: a timer does
     * not follow the wall clock. Nothing waits while nobody collects; collected again, it starts from the clock.
     */
    private val proOpen: Flow<Boolean> =
        openFor24Hours(repository.brushPackUnlockedAt.onEach { proKeptAt = it }, proUnlockedInSession)

    /**
     * When the effect packs were opened by a reward in this opening (plan T-034), as [proUnlockedInSession]: a write
     * that failed still leaves them open until the screen is left.
     */
    private val packsUnlockedInSession = MutableStateFlow<Long?>(null)

    /** The time of the effect packs read last from the device, while the screen is collected. */
    private var packsKeptAt: Long? = null

    /** Whether the effect packs are open, worked out as [proOpen] on their own time (spec editor, KB-14). */
    private val packsOpen: Flow<Boolean> =
        openFor24Hours(repository.soundPacksUnlockedAt.onEach { packsKeptAt = it }, packsUnlockedInSession)

    // `pressureOn`, `proUnlocked` and `packsUnlocked` of a Ready state held here are placeholders too: [uiState]
    // fills them.
    val uiState: StateFlow<EditorUiState> =
        combine(
            state,
            featureFlags.enabled(FeatureFlag.EXPORT),
            repository.stylusPressureDefault,
            repository.brushPressure,
            combine(pressureInSession, proOpen, packsOpen, ::Triple),
        ) { current, exportEnabled, stylusDefault, kept, (inSession, proUnlocked, packsUnlocked) ->
            if (current is EditorUiState.Ready) {
                val kind = current.brush.kind
                current.copy(
                    // A lesson has no "Export" (spec editor, KB-18).
                    exportEnabled = exportEnabled && current.project.isUserProject,
                    pressureOn = inSession[kind] ?: kept[kind] ?: stylusDefault,
                    proUnlocked = proUnlocked,
                    packsUnlocked = packsUnlocked,
                )
            } else {
                current
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), EditorUiState.Loading)

    /**
     * Whether something opened for 24 hours is open: the time [kept] on the device, or the one of a reward
     * [inSession], which wins ([proMark]). Worked out again when the time changes and once more when its 24 hours end;
     * the wall clock is read again after each wait, as a timer does not follow it. Nothing waits while nobody
     * collects; collected again, it starts from the clock. Used by the pro brushes and the effect packs.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun openFor24Hours(kept: Flow<Long?>, inSession: StateFlow<Long?>): Flow<Boolean> =
        combine(kept, inSession) { keptAt, sessionAt -> proMark(keptAt, sessionAt) }
            .distinctUntilChanged()
            .transformLatest { at ->
                while (true) {
                    val now = repository.nowMillis()
                    val open = proBrushesOpen(at, now)
                    emit(open)
                    if (!open || at == null) break
                    delay(at + PRO_UNLOCK_MILLIS - now)
                }
            }.distinctUntilChanged()

    private val effectChannel = Channel<EditorEffect>(Channel.BUFFERED)
    val effects: Flow<EditorEffect> = effectChannel.receiveAsFlow()

    private var openJob: Job? = null
    private var frameJob: Job? = null

    /** The clock of the recording, while one runs (plan T-032). */
    private var clockJob: Job? = null

    /** The name "Record" was last tapped with: the voice recorded once the system allows the microphone. */
    private var pendingVoiceName: String? = null

    /** The music picked while the project was still opening: added once it is open ([onMusicPicked]). */
    private var pendingMusic: String? = null

    /** The same for a photo or video to trace over ([onReferencePicked], plan T-036). */
    private var pendingReference: String? = null

    /** The photo or video being copied; cancelled with the screen, its files are then deleted (plan T-036). */
    private var importJob: Job? = null

    /** Reads the image of the reference layer for the open frame ([loadReference]), and which one is shown. */
    private var referenceJob: Job? = null
    private var referenceIndex: Int? = null

    /** The opacity or the switch of the reference layer changed since `project.json` last got them (plan T-036). */
    private var referenceStale = false

    /** The loading of the basic set of effects, while one runs (plan T-033). */
    private var effectsJob: Job? = null

    /** The animation playing and its job, while it plays (plan T-035). */
    private var playback: EditorPlayback? = null
    private var playJob: Job? = null

    /** The play button tapped while frames were still changing: waits for them, then plays ([onPlayClick]). */
    private var playWaitJob: Job? = null

    /** The check of the effect packs after a tap on a locked one, while one runs (plan T-034). */
    private var packOfferJob: Job? = null

    /** Draws the onion skin of the open frame ([loadOnion]); a new one cancels the one before. */
    private var onionJob: Job? = null

    /** Held while the repository draws an onion skin: at most one drawing in memory at a time (plan T-029). */
    private val onionLock = Mutex()

    /** The images of the thumbnails on the timeline, and what draws them ([drawThumbnail]) (plan T-059). */
    private val thumbnailQueue = EditorThumbnails(viewModelScope, logger) { id -> drawThumbnail(id) }

    /** What the thumbnails of this opening are drawn with; opened by the first drawing. */
    private var thumbnailSource: FrameThumbnails? = null

    /** The images of the frames on the timeline, by frame; a frame not drawn yet is not in the map (plan T-059). */
    val thumbnails: StateFlow<Map<FrameId, Bitmap>> = thumbnailQueue.images

    /**
     * Packing and writing strokes not saved yet: on the main thread like [viewModelScope], but never cancelled, so
     * strokes being packed or written when the screen goes still reach the project. The time of the pro brushes is
     * written here too, so a reward that comes after the screen was left is kept (plan T-067).
     */
    private val workScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /** PNG of the layers drawn on and not saved yet, by frame. A cell leaves once written. */
    private val editedCells = mutableMapOf<FrameId, Map<LayerId, ByteArray>>()

    /** The frames whose strokes are still being packed. */
    private val packJobs = mutableMapOf<FrameId, Job>()
    private var firstStrokeChecked = false

    private var timerJob: Job? = null
    private var saveJob: Job? = null

    /** The strongest trigger asked for while a round was running; that round then runs once more with it. */
    private var pendingTrigger: SaveTrigger? = null

    /** A PNG of the open frame could not be made since the latest round began: the next round fails (plan T-061). */
    private var packFailed = false

    /**
     * Frames left behind whose strokes could not be packed, kept in memory with their marks (8 MB a drawn layer at
     * 1080p): every round packs them again, and opening one of them shows it from here (plan T-061).
     */
    private val unpackedFrames = mutableMapOf<FrameId, FrameContent>()

    /** The latest round failed (not [projectGone]). */
    private var lastSaveFailed = false

    /** A failure was already reported since the latest write that worked: the retries of the timer stay quiet. */
    private var failureReported = false

    /** The project was deleted or became unreadable while open: nothing is written any more. */
    private var projectGone = false

    /** Cells were written since the thumbnail was last drawn. */
    private var thumbnailStale = false

    /** The layers changed (added, moved, shown or hidden) since `project.json` last got them (plan T-027). */
    private var layersStale = false

    /** The onion skin settings changed since `project.json` last got them (plan T-029). */
    private var onionStale = false

    /** The frame rate changed since `project.json` last got it (plan T-031). */
    private var frameRateStale = false

    /** "Camera on" changed since `project.json` last got it; the keys go with the frames (plan T-037). */
    private var cameraStale = false

    /**
     * The lesson being done (plan T-039): its attempt, its steps once loaded, the step shown (from 0) and how many
     * there are; the jobs that wait for the attempt, load the steps, read the guide and play the example.
     */
    private var lessonAttempt: LessonAttempt? = null
    private var lessonPack: LessonPack? = null
    private var lessonStep = 0
    private var lessonStepCount = 0
    private var lessonStepsTaken = 0
    private var lessonJob: Job? = null
    private var lessonPackJob: Job? = null
    private var lessonGuideJob: Job? = null
    private var lessonDemoJob: Job? = null

    /** The latest write of the step into the progress, each one after the one before; Back waits for it. */
    private var lessonWriteJob: Job? = null

    /** The step is not in the progress yet; [lessonStepStale]: nor in `project.json`. */
    private var lessonStepPending = false
    private var lessonStepStale = false

    /** "Next step" waits for an undo; [lessonMovedAt]: when the latest one was done. */
    private var lessonMoving = false
    private var lessonMovedAt: Long? = null

    /** The frames changed (added, copied, pasted, deleted) since `project.json` last got them (plan T-030). */
    private var framesStale = false

    /**
     * What "Copy frames" took, in the order of the timeline (plan T-030): each frame with the PNG of its cells, as
     * they were then. In memory only, as long as this view model.
     */
    private var copiedFrames: List<CopiedFrame> = emptyList()

    /** The latest change of frames that waits for cells to be read; a round of the autosave waits for it. */
    private var framesJob: Job? = null

    /** Back failed to save: the next Back leaves without saving. */
    private var leaveUnsavedArmed = false
    private var leaving = false
    private var exporting = false

    /** What can be undone and redone since the project was opened (spec editor, KB-11). */
    private val history = UndoHistory<EditorStep>(MAX_UNDO_STEPS)

    /** The latest of the undos, redos and waiting strokes, each one after the one before. */
    private var historyJob: Job? = null

    /**
     * Goes up at each opening. Every link of [historyJob] checks it after waiting: cancelling the latest link alone
     * would leave the links before it running.
     */
    private var historyGeneration = 0

    init {
        open()
    }

    /** The timeline shows the thumbnails of the frames [ids], in its order: only these are drawn (plan T-059). */
    fun onFramesShown(ids: List<FrameId>) {
        thumbnailQueue.show(ids)
    }

    /**
     * The image of frame [id] as it is now, strokes not saved yet included (plan T-059); null when no project is open.
     * Every packing of the frame is waited for first, and only then, with no suspension in between, is it looked up where
     * its strokes are: meanwhile it may have been opened, left, or taken out of [unpackedFrames].
     */
    private suspend fun drawThumbnail(id: FrameId): Bitmap? {
        val source = thumbnailSource ?: run {
            val project = (state.value as? EditorUiState.Ready)?.project ?: return null
            val opened = repository.openThumbnails(project)
            // The project may have been opened again meanwhile: what was opened is then not for it.
            currentCoroutineContext().ensureActive()
            opened.also { thumbnailSource = it }
        }
        while (true) {
            val packing = packJobs[id] ?: break
            packing.join()
        }
        val current = state.value as? EditorUiState.Ready ?: return null
        val inMemory = current.frame?.takeIf { it.frameId == id } ?: unpackedFrames[id]
        return source.draw(id, current.project.layers, editedCells[id].orEmpty(), inMemory)
    }

    /** Opens the project of the destination: when the screen opens, and again from "Try again". */
    fun open() {
        openJob?.cancel()
        frameJob?.cancel()
        onionJob?.cancel()
        thumbnailQueue.clear()
        thumbnailSource = null
        // No undo, redo or stroke still waiting applies to the history of the new opening.
        historyGeneration++
        historyJob?.cancel()
        historyJob = null
        history.clear()
        listOf(lessonJob, lessonPackJob, lessonGuideJob, lessonDemoJob).forEach { it?.cancel() }
        lessonDemoJob = null
        lessonAttempt = null
        lessonPack = null
        lessonMoving = false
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
            val unlockedAt = proMark(repository.brushPackUnlockedAt.first(), proUnlockedInSession.value)
            val proOpenNow = proBrushesOpen(unlockedAt, repository.nowMillis())
            var brush = savedBrush(proOpenNow)
            val pending = pendingProBrush()
            if (proOpenNow && pending != null) {
                // A reward came while the screen was not ready: the brush tapped is chosen now.
                brush = brush.copy(kind = pending)
                savedState[KEY_BRUSH] = pending.name
                savedState.remove<String>(KEY_PRO_PENDING)
            }
            val tour = tourAtOpen(project)
            // "Hold frame" needs frames selected, which are not kept: it does not come back (plan T-031).
            val savedSheet = EditorSheet.entries.firstOrNull { it.name == savedState.get<String>(KEY_SHEET) }
                ?.takeIf { it != EditorSheet.HOLD }
                // An import does not survive the app being stopped: its sheet has nothing to show (plan T-036).
                ?.takeIf { it != EditorSheet.REFERENCE || project.reference != null }
            // Nothing is open under the tour.
            val sheet = savedSheet.takeIf { tour == null }
            val invite = savedState.get<Boolean>(KEY_PRO_INVITE) == true
            val savedLayer = savedState.get<String>(KEY_LAYER)
            val activeLayer = project.layers.firstOrNull { it.id.value == savedLayer } ?: project.layers.last()
            state.value = EditorUiState.Ready(
                activeLayerId = activeLayer.id,
                project = project,
                frameIndex = frameIndex,
                tool = tool,
                frame = null,
                exportEnabled = false,
                brush = brush,
                eraser = savedEraser(),
                fill = savedFill(),
                sheet = sheet,
                proInvite = sheet == EditorSheet.BRUSH && !proOpenNow && invite,
                shape = savedShape(),
                text = savedText(),
                // The text being typed comes back with its sheet, also after the system stopped the app.
                draft = if (sheet == EditorSheet.TEXT) savedDraft(project) else null,
                ruler = savedRuler(project),
                symmetry = savedState.get<Boolean>(KEY_SYMMETRY_ON) == true,
                tour = tour,
            )
            logger.info(LOG_TAG, "State: Ready")
            showFrame(project, frameIndex)
            loadOnion()
            pendingMusic?.let { uri ->
                pendingMusic = null
                onMusicPicked(uri)
            }
            loadReference()
            pendingReference?.let { uri ->
                pendingReference = null
                onReferencePicked(uri)
            }
            followLesson(project)
        }
    }

    /**
     * The step the system stopped the app at, else the first one until the tour was seen on this device (spec editor,
     * KB-17). Never by itself in a lesson, which has its own guide.
     */
    private suspend fun tourAtOpen(project: Project): TourStep? {
        val saved = savedState.get<String>(KEY_TOUR)
        TourStep.entries.firstOrNull { it.name == saved }?.let { return it }
        val ended = savedState.get<Boolean>(KEY_TOUR_ENDED) == true
        return if (!project.isUserProject || ended || repository.tourSeen()) null else TourStep.entries.first()
    }

    /**
     * Makes frame [index] (from 0) the current one. The frame left behind goes at once, its strokes are kept. A tap on
     * the current frame does nothing, unless that frame could not be read: then it is read again (a project may have
     * that one frame only). While the animation plays, it stops first (plan T-035).
     */
    fun onFrameClick(index: Int) {
        stopPlayback()
        val current = state.value as? EditorUiState.Ready ?: return
        current.project.frames.getOrNull(index) ?: return
        if (index == current.frameIndex && current.frame != null) return
        goToFrame(current, index)
    }

    /**
     * A stroke done on frame [frameId]; dropped when that frame is no longer the open one. It becomes a step of the
     * history. While an undo or a redo is still running, the stroke waits for it and is checked again then: drawn
     * at once, the pixels the undo puts back could go over it.
     */
    fun onStroke(frameId: FrameId, stroke: Stroke) {
        val running = historyJob?.takeIf { it.isActive }
        if (running == null) {
            commitStroke(frameId, stroke)
            return
        }
        val generation = historyGeneration
        historyJob = viewModelScope.launch {
            running.join()
            if (generation == historyGeneration) commitStroke(frameId, stroke)
        }
    }

    /** Takes back the latest step of the history (spec editor, KB-11); nothing happens when there is none. */
    fun onUndoClick() {
        stopPlayback()
        enqueueHistory(undo = true)
    }

    /** Does the step just taken back again (spec editor, KB-11); nothing happens when there is none. */
    fun onRedoClick() {
        stopPlayback()
        enqueueHistory(undo = false)
    }

    /**
     * "Add frame" of the timeline (spec editor, KB-9): an empty frame right after the open one, opened, in one step of
     * the history (KB-11). No limit. Waits for an undo or a redo still running, as a stroke.
     */
    fun onAddFrame() {
        stopPlayback()
        afterHistory {
            val current = state.value as? EditorUiState.Ready ?: return@afterHistory
            val frames = insertBlank(current.project.frames, current.frameIndex, FrameId.random())
            val added = frames[current.frameIndex + 1].id
            commitFrames(current, frames, added, LABEL_FRAMES_ADD)
            logger.info(LOG_TAG, "Frames: add count=${frames.size}")
        }
    }

    /**
     * "Duplicate frame" of the row of buttons: a copy of the open frame right after it, opened (spec editor, KB-9).
     * The open frame is the one open when the copy is made: tapped twice quickly, the second copies the first copy.
     */
    fun onDuplicateFrame() {
        stopPlayback()
        duplicate(ids = null)
    }

    /**
     * A long press on frame [index] of the timeline: the timeline selects many frames from now on, that one first, and
     * a range begins on it (spec editor, KB-9). While frames are selected already, they stay and the new range adds to
     * them (plan T-030, question 3). The selection of the canvas ends, drawn where it is (plan T-062).
     */
    fun onFrameLongPress(index: Int) {
        stopPlayback()
        val current = state.value as? EditorUiState.Ready ?: return
        val id = current.project.frames.getOrNull(index)?.id ?: return
        endSelection()
        if (current.frameSelection == null) logger.info(LOG_TAG, "Frames: select on")
        val kept = current.frameSelection?.ids.orEmpty()
        state.update {
            if (it is EditorUiState.Ready) it.copy(frameSelection = FrameSelection(kept + id, id, kept)) else it
        }
    }

    /**
     * The finger of a long press dragged to frame [index]: every frame from [anchor] to it is selected, with the ones
     * selected before the long press.
     */
    fun onFrameRangeSelect(anchor: Int, index: Int) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frames = current.project.frames
        if (anchor !in frames.indices || index !in frames.indices) return
        val kept = current.frameSelection?.kept.orEmpty()
        val ids = kept + rangeBetween(anchor, index).map { frames[it].id }
        state.update {
            if (it is EditorUiState.Ready) {
                it.copy(frameSelection = FrameSelection(ids, frames[anchor].id, kept))
            } else {
                it
            }
        }
    }

    /** A tap on frame [index] while frames are selected: its check goes on or off; the last one off ends it all. */
    fun onFrameToggle(index: Int) {
        val current = state.value as? EditorUiState.Ready ?: return
        val selection = current.frameSelection ?: return
        val id = current.project.frames.getOrNull(index)?.id ?: return
        val ids = if (id in selection.ids) selection.ids - id else selection.ids + id
        if (ids.isEmpty()) {
            onFrameSelectionClose()
            return
        }
        state.update {
            if (it is EditorUiState.Ready) it.copy(frameSelection = selection.copy(ids = ids, kept = ids)) else it
        }
    }

    /** The close button of the bar, Back, or the last check off: the timeline selects one frame again. */
    fun onFrameSelectionClose() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.frameSelection == null) return
        state.update { if (it is EditorUiState.Ready) it.copy(frameSelection = null) else it }
        logger.info(LOG_TAG, "Frames: select off")
        closeHoldSheet()
    }

    /** The "Hold frame" sheet lives as long as frames are selected (plan T-031): closed once none is. */
    private fun closeHoldSheet() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.sheet == EditorSheet.HOLD && current.frameSelection == null) setSheet(null)
    }

    /** "Duplicate frames" of the bar: copies of the frames selected right after the last of them (spec editor, KB-9). */
    fun onFramesDuplicate() {
        duplicate(selectedIds() ?: return)
    }

    /**
     * "Copy frames" of the bar (spec editor, KB-9): the PNG of every cell of the frames selected are kept in memory, as
     * they are now, for "Paste frames"; the selection ends. Not a step of the history; nothing is written. Gone when
     * the screen is left (plan T-030, question 2).
     */
    fun onFramesCopy() {
        val ids = selectedIds() ?: return
        runFramesJob { generation ->
            val cells = readFrames(ids) ?: return@runFramesJob
            if (generation != historyGeneration) return@runFramesJob
            val current = state.value as? EditorUiState.Ready ?: return@runFramesJob
            val sources = current.project.frames.filter { it.id in ids }
            if (sources.isEmpty()) return@runFramesJob
            copiedFrames = sources.map { CopiedFrame(it, cells[it.id].orEmpty()) }
            if (current.frameSelection != null) logger.info(LOG_TAG, "Frames: select off")
            state.update {
                if (it is EditorUiState.Ready) it.copy(copiedFrames = copiedFrames.size, frameSelection = null) else it
            }
            closeHoldSheet()
            logger.info(LOG_TAG, "Frames: copy count=${sources.size}")
        }
    }

    /**
     * "Paste frames" (spec editor, KB-9): new frames with the cells copied, in their order, right after the open frame,
     * the first of them opened, in one step. The copy stays for the next paste.
     */
    fun onFramesPaste() {
        stopPlayback()
        afterHistory {
            val current = state.value as? EditorUiState.Ready ?: return@afterHistory
            if (copiedFrames.isEmpty()) return@afterHistory
            val copies = copiedFrames.map { copied -> copyOf(copied.frame, FrameId.random()) to copied.cells }
            copies.forEach { (frame, cells) -> if (cells.isNotEmpty()) editedCells[frame.id] = cells }
            val frames = insertCopies(current.project.frames, current.frameIndex, copies.map { it.first })
            commitFrames(current, frames, copies.first().first.id, LABEL_FRAMES_PASTE)
            logger.info(LOG_TAG, "Frames: paste count=${copies.size}")
        }
    }

    /**
     * "Delete frames" of the bar (spec editor, KB-9): the frames selected leave the project, in one step (KB-11); their
     * cells stay in the folder for an undo. The open frame stays open unless it left: then the frame before the first
     * one taken out opens. Nothing happens while every frame is selected: a project keeps one frame at least. The
     * frames are the ones selected when tapped, also when a duplicate or a copy still running makes it wait.
     */
    fun onFramesDelete() {
        val selected = selectedIds()?.toSet() ?: return
        afterHistory {
            val current = state.value as? EditorUiState.Ready ?: return@afterHistory
            val frames = current.project.frames
            val left = removeFrames(frames, selected)
            if (left.size == frames.size) return@afterHistory
            val index = indexAfterRemove(frames, selected, frames[current.frameIndex].id)
            commitFrames(current, left, left[index].id, LABEL_FRAMES_DELETE)
            logger.info(LOG_TAG, "Frames: delete count=${frames.size - left.size}")
        }
    }

    /** The ids of the frames selected, in the order of the timeline; null when none is. */
    private fun selectedIds(): List<FrameId>? {
        val current = state.value as? EditorUiState.Ready ?: return null
        val selection = current.frameSelection ?: return null
        return current.project.frames.map { it.id }.filter { it in selection.ids }.ifEmpty { null }
    }

    /**
     * Copies of the frames [ids], in their order, right after the last of them, the first copy opened, in one step
     * (spec editor, KB-9); null: the frame open when this runs. The cells are read first ([readFrames]); what the
     * timeline shows is taken once they are.
     */
    private fun duplicate(ids: List<FrameId>?) {
        runFramesJob { generation ->
            val targets = ids ?: listOfNotNull(
                (state.value as? EditorUiState.Ready)?.let { it.project.frames.getOrNull(it.frameIndex)?.id },
            )
            val cells = readFrames(targets) ?: return@runFramesJob
            if (generation != historyGeneration) return@runFramesJob
            val current = state.value as? EditorUiState.Ready ?: return@runFramesJob
            val frames = current.project.frames
            val sources = frames.filter { it.id in targets }
            if (sources.isEmpty()) return@runFramesJob
            val copies = sources.map { copyOf(it, FrameId.random()) }
            copies.zip(sources).forEach { (copy, source) ->
                cells[source.id]?.takeIf { it.isNotEmpty() }?.let { editedCells[copy.id] = it }
            }
            val last = frames.indexOfLast { it.id in targets }
            commitFrames(current, insertCopies(frames, last, copies), copies.first().id, LABEL_FRAMES_DUPLICATE)
            logger.info(LOG_TAG, "Frames: duplicate count=${copies.size}")
        }
    }

    /**
     * Runs [action] after the undo, redo or change of frames still running, as one link of [historyJob]; [framesJob]
     * too, so a round of the autosave waits for it ([saveRound]). [action] gets the opening it began in.
     */
    private fun runFramesJob(action: suspend (generation: Int) -> Unit) {
        val before = historyJob?.takeIf { it.isActive }
        val generation = historyGeneration
        val job = viewModelScope.launch {
            before?.join()
            if (generation == historyGeneration) action(generation)
        }
        historyJob = job
        framesJob = job
    }

    /**
     * The PNG of every cell of the frames [ids], for the layers of the project, by frame (plan T-030): the strokes of
     * a frame in memory (the open one, one kept unpacked) as they are now, without touching their marks, so they are
     * still saved; then what waits to be written; then the cells on the disk. Packings still running for them are
     * waited for first. Null, the user told, when a PNG cannot be made or a cell cannot be read.
     */
    private suspend fun readFrames(ids: List<FrameId>): Map<FrameId, Map<LayerId, ByteArray>>? {
        while (true) {
            val packing = ids.mapNotNull { packJobs[it] }
            if (packing.isEmpty()) break
            packing.joinAll()
        }
        val current = state.value as? EditorUiState.Ready ?: return null
        val layerIds = current.project.layers.mapTo(HashSet()) { it.id }
        return try {
            val inMemory = ids.mapNotNull { id ->
                (current.frame?.takeIf { it.frameId == id } ?: unpackedFrames[id])?.let { id to it }
            }
            val packed = inMemory.associate { (id, frame) -> id to repository.packEdited(frame) }
            val edited = ids.mapNotNull { id -> editedCells[id]?.let { id to it } }.toMap()
            val read = repository.readCells(current.project, ids, edited)
            ids.associateWith { id -> (read[id].orEmpty() + packed[id].orEmpty()).filterKeys { it in layerIds } }
        } catch (e: IOException) {
            copyFailed(e)
        } catch (e: OutOfMemoryError) {
            // Every PNG of the range is in memory at once: a range too large for this device copies nothing.
            copyFailed(e)
        }
    }

    /** Nothing was copied: the user is told, the drawing goes on. Not the message: it may hold a path. */
    private fun copyFailed(e: Throwable): Nothing? {
        logger.warn(LOG_TAG, "Frames: COPY_FAILED ${e.javaClass.simpleName}")
        effectChannel.trySend(EditorEffect.FramesCopyFailed)
        return null
    }

    /** The frames of the project become [frames] in a new step named [label]; frame [target] opens. */
    private fun commitFrames(current: EditorUiState.Ready, frames: List<Frame>, target: FrameId, label: String) {
        val open = current.project.frames[current.frameIndex].id
        history.push(FramesStep(current.project.frames, frames, open, target, label))
        applyFrames(frames, target)
    }

    /**
     * The project's frames become [frames], frame [target] the open one (spec editor, KB-9): from a change of the
     * timeline, and from its undo or redo. The selection of frames ends, and the one of the canvas (plan T-062). The
     * open frame stays in memory when it is [target], at its new place; another one opens. The onion skin is drawn
     * again either way, from the frames around now (plan T-029). The next round writes the frames ([saveRound]).
     */
    private fun applyFrames(frames: List<Frame>, target: FrameId) {
        val current = state.value as? EditorUiState.Ready ?: return
        val index = frames.indexOfFirst { it.id == target }.coerceAtLeast(0)
        if (current.frameSelection != null) logger.info(LOG_TAG, "Frames: select off")
        // A sound whose frame is gone starts at the frame before it, as the repository writes it (plan T-032).
        val sounds = SoundPlacement.reattach(current.project.sounds, current.project.frames, frames)
        // So does the voice being recorded: one rule for both (plan T-032, review, note 11).
        val recording = current.recording?.let {
            it.copy(startFrameId = SoundPlacement.reattachFrame(it.startFrameId, current.project.frames, frames))
        }
        val changed = current.copy(
            recording = recording,
            project = current.project.copy(frames = frames, sounds = sounds),
            frameSelection = null,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            revision = current.revision + 1,
            cameraEdit = null,
        )
        framesStale = true
        val open = current.project.frames.getOrNull(current.frameIndex)?.id
        if (open == frames[index].id) {
            if (current.selection != null) logger.info(LOG_TAG, "Select: ended")
            state.value = changed.copy(frameIndex = index, selection = null, onion = null)
            loadOnion()
            loadReference()
        } else {
            goToFrame(changed, index)
        }
        closeHoldSheet()
        markUnsaved()
    }

    /** Leaves the open frame, its strokes kept, and opens frame [index]: from the timeline, and from an undo. */
    private fun goToFrame(current: EditorUiState.Ready, index: Int) {
        savedState[KEY_FRAME] = current.project.frames[index].id.value
        // The selection belongs to the frame left: it ends there, drawn where it is (plan T-062).
        if (current.selection != null) logger.info(LOG_TAG, "Select: ended")
        keepStrokes(current.frame)
        // The onion skin of the frame left does not show under the new one while that one's is drawn.
        state.value = current.copy(
            frameIndex = index,
            frame = null,
            selection = null,
            onion = null,
            cameraEdit = null,
        )
        showFrame(current.project, index)
        loadOnion()
        loadReference()
    }

    /**
     * Draws a stroke of the brush, or of the eraser, into the selected layer: only when the tool chosen is the one
     * the stroke was drawn with, and not while the eyedropper is on. With "Erase on all layers" the eraser clears
     * every visible layer in one step. Only a stroke of the brush counts as the first stroke of the device.
     */
    private fun commitStroke(frameId: FrameId, stroke: Stroke) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        if (current.eyedropper) return
        val erasing = when (current.tool) {
            EditorTool.BRUSH -> false
            EditorTool.ERASER -> true
            else -> return
        }
        if (stroke.brush.erase != erasing) return
        val eraseAll = erasing && current.eraser.allLayers
        // Nothing is drawn into a hidden layer, nor its mirror: the check comes before the stroke is split in two.
        // Erasing on all layers clears the visible ones only, as before.
        if (!eraseAll && !current.activeLayerVisible) {
            logger.debug(LOG_TAG, "${if (erasing) "Erase" else "Stroke"}: layer hidden")
            return
        }
        // On the ruler's edge, and with its mirror, as the canvas showed it under the finger (spec editor, KB-5).
        val steps = current.guide(stroke, frame.width).mapNotNull { guided ->
            if (eraseAll) {
                frame.commitEraseAll(guided)
            } else {
                frame.commitStep(current.activeLayerId, guided)
            }
        }
        val first = steps.firstOrNull() ?: return
        // A stroke and its mirror are one step: one undo takes both back.
        val step = if (steps.size == 1) first else GroupStep(frame.frameId, steps)
        pushStep(current, step)
        // For developers only: at the info level the strokes would push everything else out of a crash report.
        val points = stroke.points.size
        val mirrored = if (step is GroupStep) " mirrored" else ""
        logger.debug(
            LOG_TAG,
            when {
                first is EraseAllStep -> "Erase all: points=$points layers=${first.steps.size}$mirrored"
                erasing -> "Erase: points=$points$mirrored"
                else -> "Stroke: points=$points$mirrored"
            },
        )
        if (!erasing) markFirstStrokeOnce()
        markUnsaved()
        packLater(step)
    }

    /** [step], just applied to the open frame of [current], goes into the history; the canvas draws again. */
    private fun pushStep(current: EditorUiState.Ready, step: EditorStep) {
        if (step.patchLost()) {
            // No memory to keep what the step covered: undoing the steps before it would put their pixels back over
            // it, so none of them can be undone any more (plan T-061).
            history.clear()
            logger.warn(LOG_TAG, "Undo: history cleared (no memory)")
        } else {
            history.push(step)
        }
        state.value = current.copy(
            revision = current.revision + 1,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
        )
        // Not the frame of the step, which may have none: a step pushed here changed the open frame (plan T-059).
        current.frame?.let { thumbnailQueue.changed(it.frameId) }
    }

    /**
     * A tap of the fill tool on frame [frameId], at ([x], [y]) in pixels of its canvas (spec editor, KB-4): the area
     * there is filled with the color of the brush, in one step of the history. Waits for an undo or a redo still
     * running, as [onStroke]; dropped when the frame is no longer the open one, the tool is not the fill tool, or the
     * tap is outside the canvas.
     */
    fun onFill(frameId: FrameId, x: Float, y: Float) {
        val running = historyJob?.takeIf { it.isActive }
        if (running == null) {
            commitFill(frameId, x, y)
            return
        }
        val generation = historyGeneration
        historyJob = viewModelScope.launch {
            running.join()
            if (generation == historyGeneration) commitFill(frameId, x, y)
        }
    }

    private fun commitFill(frameId: FrameId, x: Float, y: Float) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        if (current.tool != EditorTool.FILL || current.eyedropper) return
        if (!current.activeLayerVisible) {
            logger.debug(LOG_TAG, "Fill: layer hidden")
            return
        }
        // floor, not toInt: -0.5 is outside the canvas, not on its first pixel.
        val step = try {
            frame.commitFill(
                current.activeLayerId,
                floor(x).toInt(),
                floor(y).toInt(),
                current.fill.spec(),
                current.fillColor(),
            )
        } catch (e: OutOfMemoryError) {
            // The area needs a few bytes a pixel of the canvas: nothing is filled, the drawing stays as it was.
            logger.warn(LOG_TAG, "Fill: no memory")
            return
        } ?: return
        pushStep(current, step)
        logger.debug(LOG_TAG, "Fill: gaps=${current.fill.gaps.px}")
        markUnsaved()
        packLater(step)
    }

    private fun enqueueHistory(undo: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        val before = historyJob?.takeIf { it.isActive }
        // Nothing to do and nothing running that could change that: nothing happens, nothing is logged.
        if (before == null && !(if (undo) history.canUndo else history.canRedo)) return
        // The pixels a step puts back may lie under the selection: it ends first, drawn where it is (plan T-062).
        endSelection()
        val generation = historyGeneration
        historyJob = viewModelScope.launch {
            before?.join()
            if (generation == historyGeneration) applyStep(undo, generation)
        }
    }

    /**
     * Undoes or redoes the step on top of its side: the only place a step is applied. The step is applied only when,
     * right before, its frame is the open one and fully read ([frameFor]), the project was not opened again
     * ([generation]), and the open frame is still the one just taken. Otherwise the history stays as it is. A step
     * that cannot be applied at all leaves the history.
     */
    private suspend fun applyStep(undo: Boolean, generation: Int) {
        val step = (if (undo) history.peekUndo() else history.peekRedo()) ?: return
        if (step.frameId == null) {
            applyProjectStep(step, undo)
            return
        }
        val frame = frameFor(step) ?: return
        if (undo && !step.prepare(repository)) {
            // The packed pixels cannot be read: the step can never be undone.
            history.dropUndo()
            logger.warn(LOG_TAG, "Undo: ${step.label} dropped")
            updateHistoryState(bumpRevision = false)
            return
        }
        if (!undo && !step.prepareRedo(repository)) {
            // A shape or a text puts back the pixels it kept, packed: they cannot be read, it can never be redone.
            history.dropRedo()
            logger.warn(LOG_TAG, "Redo: ${step.label} dropped")
            updateHistoryState(bumpRevision = false)
            return
        }
        // Unpacking may not be stoppable: a new opening, or another frame chosen meanwhile, wins.
        val current = state.value as? EditorUiState.Ready
        if (generation != historyGeneration || current == null || current.frame !== frame) {
            packLater(step)
            return
        }
        val applied = if (undo) step.undo(frame) else step.redo(frame)
        when {
            applied && undo -> history.undone()
            applied -> history.redone()
            undo -> history.dropUndo()
            else -> history.dropRedo()
        }
        updateHistoryState(bumpRevision = applied)
        val name = if (undo) "Undo" else "Redo"
        if (!applied) {
            logger.warn(LOG_TAG, "$name: ${step.label} dropped")
            return
        }
        thumbnailQueue.changed(frame.frameId)
        // For developers only, as strokes: 50 undos at the info level would push the rest out of a crash report.
        logger.debug(LOG_TAG, "$name: ${step.label}")
        // An undo back to a cell that never had an image leaves nothing to write (plan T-061).
        if (frame.cells.any { it.edited }) markUnsaved() else updateSaveStatus()
        // Packed again what the step unpacked: the pixels a shape or a text put back on redo, too.
        packLater(step)
    }

    /**
     * Undoes or redoes a step of the whole project (a layer added): it changes the project, whatever frame is open,
     * even none (reading it failed) or one still being read, which gets the new layers when it comes ([showFrame]).
     * Nothing is waited for, so the project was not opened again meanwhile ([applyStep]).
     */
    private fun applyProjectStep(step: EditorStep, undo: Boolean) {
        val current = state.value as? EditorUiState.Ready ?: return
        val applied = if (undo) step.undo(current.frame) else step.redo(current.frame)
        if (!applied) {
            if (undo) history.dropUndo() else history.dropRedo()
            updateHistoryState(bumpRevision = false)
            logger.warn(LOG_TAG, "${if (undo) "Undo" else "Redo"}: ${step.label} dropped")
            return
        }
        if (undo) history.undone() else history.redone()
        val project = step.projectAfter(current.project, undo)
        if (step is FramesStep) {
            if (project.camera != current.project.camera) {
                state.value = current.copy(project = current.project.copy(camera = project.camera))
                cameraStale = true
            }
            // The frame open before the step, or after it: whatever frame is open now (plan T-030).
            applyFrames(project.frames, step.current(undo))
            logger.debug(LOG_TAG, "${if (undo) "Undo" else "Redo"}: ${step.label}")
            return
        }
        val ids = project.layers.map { it.id }
        val active = when {
            step is AddLayerStep && !undo -> step.layer.id
            current.activeLayerId in ids -> current.activeLayerId
            step is AddLayerStep && step.previousActive in ids -> step.previousActive
            else -> ids.last()
        }
        applyLayers(project.layers, active)
        logger.debug(LOG_TAG, "${if (undo) "Undo" else "Redo"}: ${step.label}")
    }

    /**
     * The open frame once it is the frame of [step], read: opens that frame when another one is open, or when reading
     * it failed; only waits when it is being read already. Null when it could not be read, or when the user chose
     * another frame meanwhile.
     */
    private suspend fun frameFor(step: EditorStep): FrameContent? {
        val start = state.value as? EditorUiState.Ready ?: return null
        val frameId = step.frameId ?: return start.frame
        val index = start.project.frames.indexOfFirst { it.id == frameId }
        if (index < 0) return null
        val reading = start.frameIndex == index && start.frame == null && frameJob?.isActive == true
        if (start.frameIndex != index || (start.frame == null && !reading)) goToFrame(start, index)
        frameJob?.join()
        val current = state.value as? EditorUiState.Ready ?: return null
        return current.frame?.takeIf { current.frameIndex == index && it.frameId == frameId }
    }

    private fun updateHistoryState(bumpRevision: Boolean) {
        state.update {
            if (it is EditorUiState.Ready) {
                it.copy(
                    revision = if (bumpRevision) it.revision + 1 else it.revision,
                    canUndo = history.canUndo,
                    canRedo = history.canRedo,
                )
            } else {
                it
            }
        }
    }

    /** Packs what [step] keeps raw, so 50 steps fit in memory. */
    private fun packLater(step: EditorStep) {
        viewModelScope.launch {
            try {
                step.pack(repository)
            } catch (e: IOException) {
                // The raw pixels stay: the step can still be undone, it only takes more memory.
                logger.warn(LOG_TAG, "Undo: patch not packed")
            }
        }
    }

    /**
     * The app went to the background, or the activity is being built again ([changingConfigurations]: a rotation, a
     * fold, the dark theme): saves at once. No recording in the background: the voice so far is kept (plan T-032, no
     * foreground service); while the activity is only built again, this view model and the recorder live on, so the
     * recording goes on (plan T-032, review, point 4).
     */
    fun onBackground(changingConfigurations: Boolean = false) {
        // Playback stops at every stop of the activity, a rotation too: it never plays sound behind the app (T-035).
        stopPlayback()
        if (!changingConfigurations) onStopRecording()
        requestSave(SaveTrigger.BACKGROUND)
    }

    /**
     * Back, from the top bar or the device: what is not saved is written first, then the screen is left. When that
     * write fails the screen stays and says so; the next Back leaves without saving.
     */
    fun onBackClick() {
        stopPlayback()
        // While Export waits for its write, Back does nothing: Leave would close the Export screen it opens.
        if (leaving || exporting) return
        if (state.value !is EditorUiState.Ready || projectGone || leaveUnsavedArmed) {
            effectChannel.trySend(EditorEffect.Leave)
            return
        }
        leaving = true
        viewModelScope.launch {
            requestSave(SaveTrigger.BACK).join()
            leaving = false
            if (lastSaveFailed) {
                leaveUnsavedArmed = true
            } else {
                logger.info(LOG_TAG, "Leave")
                effectChannel.trySend(EditorEffect.Leave)
            }
        }
    }

    /** "Export": what is not saved is written first, then the Export screen opens; not when that write fails. */
    fun onExportClick() {
        stopPlayback()
        val current = state.value as? EditorUiState.Ready ?: return
        // Only the first of Back and Export waiting for the same write has its effect.
        if (exporting || leaving) return
        exporting = true
        viewModelScope.launch {
            requestSave(SaveTrigger.EXPORT).join()
            exporting = false
            if (!lastSaveFailed && !projectGone) effectChannel.trySend(EditorEffect.Export(current.project.id))
        }
    }

    /**
     * The play button (spec editor, KB-10; plan T-035): plays the animation from the open frame (from the first when
     * the open one is the last), or stops it when it plays. A copy, paste, undo or redo still running is waited for, so
     * the frames played are the ones it leaves; what stops playback, and a second tap, ends that wait too.
     */
    fun onPlayClick() {
        stopDemo()
        val current = state.value as? EditorUiState.Ready ?: return
        // A tap while it plays stops it: never two playbacks at once.
        if (current.playback != null) {
            stopPlayback()
            return
        }
        if (playWaitJob?.isActive == true) {
            stopPlayback()
            return
        }
        if (historyJob?.isActive != true) {
            startPlayback()
            return
        }
        playWaitJob = viewModelScope.launch {
            while (true) {
                val running = historyJob?.takeIf { it.isActive } ?: break
                running.join()
            }
            startPlayback()
        }
    }

    /** Stops the animation playing: Back of the device, or the screen paused. The frame shown becomes the open one. */
    fun onPlayStop() {
        stopPlayback()
    }

    /** The "Loop" chip: turns looping on or off, also while it plays. */
    fun onLoopToggle() {
        val on = !loopOn
        savedState[KEY_LOOP] = on
        playback?.loopChanged(on)
        state.update { current ->
            val playing = (current as? EditorUiState.Ready)?.playback ?: return@update current
            current.copy(playback = playing.copy(loop = on))
        }
        logger.info(LOG_TAG, "Play: loop=$on")
    }

    /** Whether "Loop" is on: on until the user turns it off, kept as long as the screen (plan T-035, question 2). */
    private val loopOn: Boolean get() = savedState.get<Boolean>(KEY_LOOP) ?: true

    /**
     * Plays the animation from the open frame (spec editor, KB-10): what the screen held ends first (the menu of "more",
     * the eyedropper, a selection, drawn where it is). The strokes not saved yet play too: every frame being packed is
     * waited for, then the cells packed and the frames in memory (the open one, those not packed) are given to the
     * repository as they are now.
     */
    private fun startPlayback() {
        endSelection()
        onEyedropperCancel()
        setSheet(null)
        val current = state.value as? EditorUiState.Ready ?: return
        val project = current.project
        val start = PlaybackTimeline.startIndex(current.frameIndex, project.frames.size)
        analytics.log(
            AnalyticsEvent(
                EVENT_PLAYBACK_START,
                mapOf(
                    PARAM_FRAME_COUNT to project.frames.size.toString(),
                    PARAM_FPS to project.frameRate.fps.toString(),
                ),
            ),
        )
        logger.info(LOG_TAG, "Play: start frames=${project.frames.size} fps=${project.frameRate.fps}")
        state.value = current.copy(
            playback = PlaybackUi(frameIndex = start, image = null, loop = loopOn),
            cameraEdit = null,
        )
        lateinit var run: EditorPlayback
        run = EditorPlayback(
            project = project,
            start = start,
            player = soundPlayer,
            logger = logger,
            loop = loopOn,
            onFrame = { index, image -> if (playback === run) showPlaybackFrame(index, image) },
            onEnd = { index -> if (playback === run) endPlayback(index, failed = false) },
            onFailed = { if (playback === run) endPlayback(shownPlaybackFrame() ?: start, failed = true) },
        )
        playback = run
        // Drawing thumbnails would take time from the frames played (KB-10; plan T-059).
        thumbnailQueue.pause(true)
        playJob = viewModelScope.launch {
            run.run {
                while (true) {
                    val packing = packJobs.values.toList()
                    if (packing.isEmpty()) break
                    packing.joinAll()
                }
                val now = state.value as? EditorUiState.Ready
                val open = now?.frame?.let { mapOf(it.frameId to it) }.orEmpty()
                repository.openPlayback(project, editedCells.toMap(), unpackedFrames.toMap() + open)
            }
        }
    }

    private fun shownPlaybackFrame(): Int? = (state.value as? EditorUiState.Ready)?.playback?.frameIndex

    private fun showPlaybackFrame(index: Int, image: Bitmap) {
        state.update { current ->
            val playing = (current as? EditorUiState.Ready)?.playback ?: return@update current
            current.copy(playback = playing.copy(frameIndex = index, image = image))
        }
    }

    /**
     * Stops the animation if it plays; the frame shown becomes the open one. False when it did not play. A playback
     * waiting for the frames to change never starts. The example of a lesson stops too: whatever stops one stops both.
     */
    private fun stopPlayback(): Boolean {
        stopDemo()
        playWaitJob?.cancel()
        playWaitJob = null
        if (playback == null) return false
        endPlayback(shownPlaybackFrame() ?: return false, failed = false)
        return true
    }

    /**
     * Ends playback on frame [index], which opens for drawing with its onion skin; the sounds stop and are let go. The
     * log gives the frames due and those shown on their beat (KB-10, question 10).
     */
    private fun endPlayback(index: Int, failed: Boolean) {
        val run = playback ?: return
        playback = null
        thumbnailQueue.pause(false)
        playJob?.cancel()
        playJob = null
        soundPlayer.stopAll()
        soundPlayer.release()
        logger.info(LOG_TAG, "Play: stopped frames=${run.due} onTime=${run.onTime}")
        val current = state.value as? EditorUiState.Ready ?: return
        val stopped = current.copy(playback = null)
        state.value = stopped
        if (index != stopped.frameIndex && index in stopped.project.frames.indices) goToFrame(stopped, index)
        if (failed) effectChannel.trySend(EditorEffect.PlaybackFailed)
    }

    /** The screen is gone for good, maybe without Back (the shell went elsewhere): what is left is written. */
    override fun onCleared() {
        // Nothing plays behind the screen left (plan T-035).
        playJob?.cancel()
        soundPlayer.release()
        // A recording still running has nowhere to go: dropped (plan T-032).
        if ((state.value as? EditorUiState.Ready)?.recording != null) {
            logger.info(LOG_TAG, "Sound: recording dropped")
            recorder.cancel()
        }
        requestSave(SaveTrigger.BACKGROUND)
    }

    /**
     * Chooses another tool; the sheet open closes, the eyedropper goes off. The text tool opens the "Text" sheet at
     * once, with a new text to type (spec editor, KB-5).
     */
    fun onToolClick(tool: EditorTool) {
        if (state.value !is EditorUiState.Ready) return
        stopDemo()
        savedState[KEY_TOOL] = tool.name
        endSelection()
        state.update { if (it is EditorUiState.Ready) it.copy(tool = tool, cameraEdit = null) else it }
        logger.info(LOG_TAG, "Tool: ${tool.name}")
        setSheet(if (tool == EditorTool.TEXT) EditorSheet.TEXT else null)
        onEyedropperCancel()
    }

    /**
     * The tool already chosen, tapped again: the brush, the eraser, the fill, the shape and the text tool open their
     * sheet, and so does the camera tool (plan T-037); the selection tool ends the selection lifted, if any (plan
     * T-062).
     */
    fun onToolAgain(tool: EditorTool) {
        if (state.value !is EditorUiState.Ready) return
        stopDemo()
        when (tool) {
            EditorTool.SELECT -> endSelection()
            EditorTool.BRUSH -> onSheetOpen(EditorSheet.BRUSH)
            EditorTool.ERASER -> onSheetOpen(EditorSheet.ERASER)
            EditorTool.FILL -> onSheetOpen(EditorSheet.FILL)
            EditorTool.SHAPE -> onSheetOpen(EditorSheet.SHAPE)
            EditorTool.TEXT -> onSheetOpen(EditorSheet.TEXT)
            EditorTool.CAMERA -> onSheetOpen(EditorSheet.CAMERA)
        }
    }

    /**
     * The camera tool or the "Camera" sheet moves the scene of the open frame to [key] (spec editor, KB-15): shown at
     * once, brought into [CameraLimits]; [onCameraEditEnd] makes it a step. Dropped for another frame than the open
     * one, another tool, the eyedropper, or while the animation plays.
     */
    fun onCameraEdit(frameId: FrameId, key: CameraKey) {
        state.update { current ->
            val editable = current is EditorUiState.Ready &&
                current.project.frames[current.frameIndex].id == frameId &&
                current.tool == EditorTool.CAMERA &&
                !current.eyedropper &&
                current.playback == null
            if (!editable) return@update current
            val project = (current as EditorUiState.Ready).project
            val canvas = canvasSize(project.aspectRatio, project.resolution)
            current.copy(cameraEdit = key.limited(canvas.width, canvas.height))
        }
    }

    /**
     * The finger left the canvas or the slider: the camera of the open frame is what [onCameraEdit] showed, as one step
     * of the history (KB-11), and the camera is on: what the user sees while changing it stays (plan T-037, question 1).
     */
    fun onCameraEditEnd() {
        val current = state.value as? EditorUiState.Ready ?: return
        val key = current.cameraEdit ?: return
        setCameraKey(current.project.frames[current.frameIndex].id, key, turnOn = true)
    }

    /** The finger was taken away: the camera of the frame stays what it was. */
    fun onCameraEditCancel() {
        state.update { if (it is EditorUiState.Ready) it.copy(cameraEdit = null) else it }
    }

    /**
     * "Reset camera": a key at the origin on this frame, also when no frame has one, so the scene can start from there
     * and move to the key of a later frame; the keys of the other frames stay.
     */
    fun onCameraReset() {
        val current = state.value as? EditorUiState.Ready ?: return
        val id = current.project.frames[current.frameIndex].id
        setCameraKey(id, CAMERA_ORIGIN, turnOn = false)
    }

    /**
     * Sets [key] on frame [id] as one step, after an undo, a redo or a change of frames still running; nothing when the
     * frame is gone by then. The open frame, its onion skin and a selection of frames stay as they are.
     */
    private fun setCameraKey(id: FrameId, key: CameraKey, turnOn: Boolean) = afterHistory {
        val current = state.value as? EditorUiState.Ready ?: return@afterHistory
        val before = current.project.frames
        if (before.none { it.id == id }) return@afterHistory
        val after = withCameraKey(before, id, key)
        val camera = if (turnOn) CameraSettings(enabled = true) else current.project.camera
        val moved = after != before
        if (moved) {
            history.push(FramesStep(before, after, id, id, LABEL_CAMERA, camera != current.project.camera))
            framesStale = true
        }
        if (camera != current.project.camera) cameraStale = true
        state.value = current.copy(
            project = current.project.copy(frames = after, camera = camera),
            canUndo = history.canUndo,
            canRedo = history.canRedo,
            // An edit begun while this one waited stays.
            cameraEdit = current.cameraEdit.takeIf { it != key },
        )
        if (!moved && camera == current.project.camera) return@afterHistory
        markUnsaved()
        logger.debug(LOG_TAG, "Camera: zoom=${key.zoom} rotate=${key.rotationDegrees} pan=${key.panX},${key.panY}")
    }

    /**
     * "Camera on" (spec editor, KB-15): off, the scene is where it was drawn in every frame, the keys kept. A setting of
     * the project as the onion skin, not a step of the history; the next round writes it.
     */
    fun onCameraToggle(on: Boolean) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.project.camera.enabled == on) return
        state.value = current.copy(
            project = current.project.copy(camera = CameraSettings(enabled = on)),
            cameraEdit = null,
        )
        cameraStale = true
        markUnsaved()
        logger.info(LOG_TAG, "Camera: on=$on")
    }

    /**
     * A drag of the shape tool on frame [frameId], in pixels of its canvas (spec editor, KB-5): the shape of the
     * "Shape" sheet is drawn into the selected layer, in one step of the history. Waits for an undo or a redo still
     * running, as [onStroke]; dropped when the frame is no longer the open one, the tool is not the shape tool, the
     * eyedropper is on, or the drag is too short.
     */
    fun onShape(frameId: FrameId, drag: ShapeDrag) {
        afterHistory { commitShape(frameId, drag) }
    }

    private fun commitShape(frameId: FrameId, drag: ShapeDrag) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        if (current.tool != EditorTool.SHAPE || current.eyedropper || drag.tooShort) return
        if (!current.activeLayerVisible) {
            logger.debug(LOG_TAG, "Shape: layer hidden")
            return
        }
        val spec = current.shapeSpec()
        val box = shapeBounds(spec, drag, frame.width, frame.height)
        val step = frame.commitPatch(current.activeLayerId, box, LABEL_SHAPE) { it.drawShape(spec, drag) } ?: return
        pushStep(current, step)
        // Never where it was drawn or in which color: only what kind of shape.
        logger.debug(LOG_TAG, "Shape: ${spec.kind.name}")
        // A shape is drawn with the finger as a stroke is: it counts as the first stroke; a fill does not (plan T-024).
        markFirstStrokeOnce()
        markUnsaved()
        packLater(step)
    }

    /** "Done" of the "Text" sheet: the text typed goes into the selected layer, in one step; the sheet closes. */
    fun onTextDone(rasterizer: TextRasterizer) {
        afterHistory { commitText(rasterizer) }
    }

    private fun commitText(rasterizer: TextRasterizer) {
        val current = state.value as? EditorUiState.Ready ?: return
        val draft = current.draft ?: return
        val spec = current.textSpec()
        if (spec == null) {
            // Nothing visible typed: nothing to draw, the sheet only closes.
            setSheet(null)
            return
        }
        // The frame is still being read: nothing can be drawn yet; the sheet and the text stay for the next "Done".
        val frame = current.frame ?: return
        if (!current.activeLayerVisible) {
            // As a stroke: nothing goes into a hidden layer; the sheet closes as after any "Done" (question 5).
            logger.debug(LOG_TAG, "Text: layer hidden")
            setSheet(null)
            return
        }
        val center = PointF(draft.x, draft.y)
        val step = frame.commitPatch(current.activeLayerId, rasterizer.bounds(spec, center), LABEL_TEXT) {
            rasterizer.draw(it, spec, center)
        }
        if (step == null) {
            setSheet(null)
            return
        }
        pushStep(current, step)
        // Never the text typed (ADR-0019): only the font.
        logger.debug(LOG_TAG, "Text: placed, font=${spec.font.name}")
        markFirstStrokeOnce()
        markUnsaved()
        packLater(step)
        setSheet(null)
    }

    /** Runs [action] now, or after the undo or redo still running, as [onStroke] does. */
    private fun afterHistory(action: () -> Unit) {
        val running = historyJob?.takeIf { it.isActive }
        if (running == null) {
            action()
            return
        }
        val generation = historyGeneration
        historyJob = viewModelScope.launch {
            running.join()
            if (generation == historyGeneration) action()
        }
    }

    /** A shape of the "Shape" sheet. */
    fun onShapeKindChange(kind: ShapeKind) {
        if (state.value !is EditorUiState.Ready) return
        updateShape { it.copy(kind = kind) }
        logger.info(LOG_TAG, "Shape kind: ${kind.name}")
    }

    /** "Stroke" of the "Shape" sheet, brought into its range; not logged, as the other sliders. */
    fun onShapeStrokeChange(px: Int) {
        updateShape { it.copy(strokePx = px.coerceIn(ToolLimits.strokes)) }
    }

    /** "Fill shape" of the "Shape" sheet. */
    fun onShapeFilledChange(on: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        updateShape { it.copy(filled = on) }
        logger.info(LOG_TAG, "Fill shape: ${if (on) "on" else "off"}")
    }

    /** The text typed changes: never logged (ADR-0019). */
    fun onTextChange(value: String) {
        // A pasted page would not fit on the canvas, and the saved state has to stay small.
        updateDraft { it.copy(text = value.take(MAX_TEXT_CHARS)) }
    }

    /** The text being typed moves by ([dx], [dy]) pixels of the canvas, its middle kept on the canvas. */
    fun onTextMove(dx: Float, dy: Float) {
        val current = state.value as? EditorUiState.Ready ?: return
        val size = canvasSize(current.project.aspectRatio, current.project.resolution)
        updateDraft {
            it.copy(
                x = (it.x + dx).coerceIn(0f, size.width.toFloat()),
                y = (it.y + dy).coerceIn(0f, size.height.toFloat()),
            )
        }
    }

    /** A font of the "Text" sheet. */
    fun onTextFontChange(font: TextFont) {
        if (state.value !is EditorUiState.Ready) return
        updateText { it.copy(font = font) }
        logger.info(LOG_TAG, "Text font: ${font.name}")
    }

    fun onTextSizeChange(pt: Int) {
        updateText { it.copy(sizePt = pt.coerceIn(ToolLimits.textSizes)) }
    }

    fun onTextColorChange(index: Int) {
        if (index !in TextPalette.colors.indices) return
        updateText { it.copy(colorIndex = index) }
    }

    /**
     * A lasso of the selection tool on frame [frameId], points in pixels of its canvas (spec editor, KB-5): what the
     * selected layer shows inside it is lifted, and the selection bar shows. A selection already lifted ends first.
     * Lifting changes no pixel and is no step of the history (plan T-062, section 3.1). Waits for an undo or a redo
     * still running, as [onStroke].
     */
    fun onLasso(frameId: FrameId, lasso: List<PointF>) {
        afterHistory { commitLasso(frameId, lasso) }
    }

    private fun commitLasso(frameId: FrameId, lasso: List<PointF>) {
        val current = state.value as? EditorUiState.Ready ?: return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        if (current.tool != EditorTool.SELECT || current.eyedropper) return
        // Nothing is lifted from a hidden layer, as nothing is drawn into it (plan T-027, section 6).
        if (!current.activeLayerVisible) {
            logger.debug(LOG_TAG, "Select: layer hidden")
            return
        }
        endSelection()
        val lifted = try {
            frame.liftSelection(current.activeLayerId, lasso)
        } catch (e: OutOfMemoryError) {
            // Up to 3 copies of the lasso's box: nothing is lifted, the drawing stays as it was.
            logger.warn(LOG_TAG, "Select: no memory")
            return
        }
        if (lifted == null) {
            // Nothing drawn inside, or a lasso too small: no selection.
            logger.info(LOG_TAG, "Select: nothing lifted")
            return
        }
        state.update { if (it is EditorUiState.Ready) it.copy(selection = SelectionUi(lifted)) else it }
        logger.info(LOG_TAG, "Select: lifted")
    }

    /**
     * A drag of the selection from [from] to [to], pixels of the canvas of frame [frameId], that began on [grip]: a
     * corner resizes, the box does what the mode chosen does. One step of the history.
     */
    fun onSelectionDrag(frameId: FrameId, grip: SelectionGrip, from: PointF, to: PointF) {
        afterHistory {
            val selection = (state.value as? EditorUiState.Ready)?.selection ?: return@afterHistory
            if (selection.floating.frameId != frameId) return@afterHistory
            val mode = if (grip == SelectionGrip.CORNER) SelectionMode.RESIZE else selection.mode
            val floating = selection.floating
            val target = dragTransform(floating.transform, floating.center(), mode, from, to)
            changeSelection("select_" + mode.name.lowercase(Locale.ROOT), mode.name) {
                moveSelection(floating, target, it)
            }
        }
    }

    /** What a drag of the selection does from now on: move, resize or turn it. */
    fun onSelectionModeChange(mode: SelectionMode) {
        state.update {
            val ready = it as? EditorUiState.Ready
            val selection = ready?.selection
            if (ready != null && selection != null) ready.copy(selection = selection.copy(mode = mode)) else it
        }
        logger.info(LOG_TAG, "Select mode: ${mode.name}")
    }

    /** "Flip": the selection mirrored left to right, in one step. */
    fun onSelectionFlip() {
        afterHistory {
            val floating = (state.value as? EditorUiState.Ready)?.selection?.floating ?: return@afterHistory
            val target = floating.transform.copy(flipped = !floating.transform.flipped)
            changeSelection(LABEL_SELECT_FLIP, "FLIP") { moveSelection(floating, target, it) }
        }
    }

    /** "Duplicate": the selection stays drawn where it is, and a copy of it is lifted a little lower right. */
    fun onSelectionCopy() {
        afterHistory {
            val floating = (state.value as? EditorUiState.Ready)?.selection?.floating ?: return@afterHistory
            changeSelection(LABEL_SELECT_COPY, "COPY") { copySelection(floating, it) }
        }
    }

    /** "Delete": the selection is taken out of the drawing, in one step, and ends. */
    fun onSelectionDelete() {
        afterHistory {
            val floating = (state.value as? EditorUiState.Ready)?.selection?.floating ?: return@afterHistory
            changeSelection(LABEL_SELECT_DELETE, "DELETE", ends = true) { deleteSelection(floating, it) }
        }
    }

    /** The selection ends where it is: a tap beside it, Back. No pixel changes, nothing goes into the history. */
    fun onSelectionEnd() {
        endSelection()
    }

    /**
     * Applies [change] to the open frame, named [label] in the history and [op] in the logs (never where or how
     * much, ADR-0019). Nothing happens when the frame of the selection is not the open one, or memory is too short.
     */
    private fun changeSelection(
        label: String,
        op: String,
        ends: Boolean = false,
        change: FrameContent.(String) -> SelectionChange,
    ) {
        val current = state.value as? EditorUiState.Ready ?: return
        val selection = current.selection ?: return
        val frame = current.frame?.takeIf { it.frameId == selection.floating.frameId } ?: return
        val step = when (val change = frame.change(label)) {
            is SelectionChange.Changed -> change.step
            SelectionChange.NoMemory -> {
                logger.warn(LOG_TAG, "Select: no memory")
                return
            }
            SelectionChange.Unchanged -> {
                // Wholly beside the canvas: no pixel to change, no step. "Delete" still ends the selection.
                if (ends) endSelection()
                return
            }
        }
        pushStep(if (ends) current.copy(selection = null) else current, step)
        logger.debug(LOG_TAG, "Select: $op")
        markUnsaved()
        packLater(step)
    }

    /** The selection ends, its pixels left where they are drawn: the cell already shows them (plan T-062, 3.1). */
    private fun endSelection() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.selection == null) return
        state.update { if (it is EditorUiState.Ready) it.copy(selection = null) else it }
        logger.info(LOG_TAG, "Select: ended")
    }

    /**
     * Opens [sheet], in place of the one open: from the cells of the options column ("Color", size, opacity) and from
     * "more". The eyedropper goes off. "Hold frame" opens only while frames are selected (plan T-031).
     */
    fun onSheetOpen(sheet: EditorSheet) {
        stopPlayback()
        val current = state.value as? EditorUiState.Ready ?: return
        if (sheet == EditorSheet.HOLD && current.frameSelection == null) return
        onEyedropperCancel()
        setSheet(sheet)
    }

    /**
     * The "Onion skin" sheet changed a setting (spec editor, KB-8): the numbers brought into the ranges of the sheet,
     * kept in the project and written by the next round; not a step of the history (plan T-029, question 6). The
     * onion skin is drawn again when what it shows changes; the opacity and the colors only change how it is drawn.
     */
    fun onOnionChange(settings: OnionSkinSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val before = current.project.onionSkin
        val limited = settings.copy(
            framesBefore = settings.framesBefore.coerceIn(ToolLimits.onionFrameCounts),
            framesAfter = settings.framesAfter.coerceIn(ToolLimits.onionFrameCounts),
            opacityPercent = settings.opacityPercent.coerceIn(ToolLimits.onionOpacities),
        )
        if (limited == before) return
        state.value = current.copy(project = current.project.copy(onionSkin = limited))
        onionStale = true
        markUnsaved()
        logger.info(
            LOG_TAG,
            "Onion: enabled=${limited.enabled} before=${limited.framesBefore} after=${limited.framesAfter} " +
                "opacity=${limited.opacityPercent} loop=${limited.loop}",
        )
        // What it shows, without the opacity and the colors, which only change how it is drawn.
        val shape = { it: OnionSkinSettings ->
            it.copy(opacityPercent = 0, beforeColorArgb = null, afterColorArgb = null)
        }
        val drawnAgain = shape(limited) != shape(before)
        if (drawnAgain) loadOnion()
    }

    /**
     * The "Frame rate" sheet chose [rate] (spec editor, KB-9): the project plays at it at once, and the next round
     * writes it; a setting of the project as the onion skin, not a step of the history (plan T-031, question 1).
     */
    fun onFrameRateChange(rate: FrameRate) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.project.frameRate == rate) return
        state.value = current.copy(project = current.project.copy(frameRate = rate))
        frameRateStale = true
        markUnsaved()
        logger.info(LOG_TAG, "FrameRate: fps=${rate.fps}")
    }

    /**
     * The "Hold frame" sheet chose [hold] for the frames selected (spec editor, KB-9): one step of the history
     * (KB-11), as every change of frames ([commitFrames]), which ends the selection and so closes the sheet; the open
     * frame stays open. Nothing happens when no frame is selected or every one already has that hold (plan T-031).
     * The frames are the ones selected when chosen, as for "Delete frames", also when a duplicate or a copy still
     * running makes it wait.
     */
    fun onHoldChange(hold: Int) {
        val selected = selectedIds()?.toSet() ?: return
        afterHistory {
            val current = state.value as? EditorUiState.Ready ?: return@afterHistory
            val frames = withHold(current.project.frames, selected, hold)
            if (frames == current.project.frames) return@afterHistory
            commitFrames(current, frames, current.project.frames[current.frameIndex].id, LABEL_FRAMES_HOLD)
            logger.info(LOG_TAG, "Frames: hold=${hold.coerceIn(HoldRange)} count=${selected.size}")
        }
    }

    /** The open sheet closes: its close button, Back, or another tool. */
    fun onSheetDismiss() {
        setSheet(null)
    }

    /** A row of the "Layers" sheet: its layer is the one drawn into from now on (spec editor, KB-6). */
    fun onLayerSelect(id: LayerId) {
        val current = state.value as? EditorUiState.Ready ?: return
        val index = current.project.layers.indexOfFirst { it.id == id }
        if (index < 0 || id == current.activeLayerId) return
        // The selection belongs to the layer it was lifted from: it ends, drawn where it is (plan T-062, 3.1 b).
        endSelection()
        savedState[KEY_LAYER] = id.value
        state.update { if (it is EditorUiState.Ready) it.copy(activeLayerId = id) else it }
        logger.info(LOG_TAG, "Layer: select index=$index")
    }

    /**
     * "Add layer" of the "Layers" sheet (spec editor, KB-6): an empty, visible layer named [name] goes right above the
     * layer chosen and is chosen, in one step of the history (KB-11). At the limit nothing is added and the screen says
     * "Coming soon"; at the five free layers the screen asks for the ad instead ([onExtraLayersGranted]). Waits for an
     * undo or a redo still running, as a stroke.
     */
    fun onLayerAdd(name: String) {
        afterHistory { addLayer(name) }
    }

    /**
     * The rewarded ad of layers 6 to 10 granted (spec editor, KB-7); [adWatched] when an ad was watched for it, the
     * only case counted. The project may have 10 layers from now on, for good: the mark is part of the project, not of
     * the history, so an undo does not lock it again. A layer named [name] is added as by "Add layer", and the project
     * is written at once, so the ad watched is not lost when the app is closed before the autosave. A grant while the
     * project is open already counts nothing and adds nothing: one opening, one ad. Waits for an undo or a redo still
     * running, as a stroke.
     */
    fun onExtraLayersGranted(name: String, adWatched: Boolean) {
        afterHistory { grantExtraLayers(name, adWatched) }
    }

    private fun grantExtraLayers(name: String, adWatched: Boolean) {
        val current = state.value as? EditorUiState.Ready
        if (current == null) {
            logger.info(LOG_TAG, "Layers unlock: not ready")
            return
        }
        if (current.project.extraLayersUnlocked) {
            logger.info(LOG_TAG, "Layers already unlocked")
            return
        }
        state.value = current.copy(project = current.project.copy(extraLayersUnlocked = true))
        if (adWatched) analytics.log(AnalyticsEvent(EVENT_LAYER_UNLOCK_REWARDED))
        logger.info(LOG_TAG, "Layers unlocked, ad watched: $adWatched")
        layersStale = true
        addLayer(name)
        requestSave(SaveTrigger.TIMER)
    }

    private fun addLayer(name: String) {
        val current = state.value as? EditorUiState.Ready ?: return
        val layers = current.project.layers
        if (layers.size >= current.layerLimit) {
            logger.info(LOG_TAG, "Layer add: limit")
            effectChannel.trySend(EditorEffect.ComingSoon)
            return
        }
        endSelection()
        val layer = Layer(LayerId.random(), name, visible = true)
        val index = layers.indexOfFirst { it.id == current.activeLayerId } + 1
        history.push(AddLayerStep(layer, index, current.activeLayerId))
        applyLayers(layers.take(index) + layer + layers.drop(index), layer.id)
        logger.info(LOG_TAG, "Layer add: count=${layers.size + 1}")
    }

    /** A row dragged to [toIndex] of the project's layers, bottom to top (KB-6); not a step of the history. */
    fun onLayerMove(id: LayerId, toIndex: Int) {
        val current = state.value as? EditorUiState.Ready ?: return
        val layers = current.project.layers
        val from = layers.indexOfFirst { it.id == id }
        if (from < 0 || toIndex !in layers.indices || toIndex == from) return
        endSelection()
        val moved = layers.toMutableList().apply { add(toIndex, removeAt(from)) }
        applyLayers(moved, current.activeLayerId)
        logger.info(LOG_TAG, "Layer move: from=$from to=$toIndex")
    }

    /** The eye of a row: its layer shows or hides, on the canvas and once saved everywhere (KB-6); not in the history. */
    fun onLayerVisibilityToggle(id: LayerId) {
        val current = state.value as? EditorUiState.Ready ?: return
        val index = current.project.layers.indexOfFirst { it.id == id }
        if (index < 0) return
        endSelection()
        val layers = current.project.layers.toMutableList()
        layers[index] = layers[index].let { it.copy(visible = !it.visible) }
        applyLayers(layers, current.activeLayerId)
        logger.info(LOG_TAG, "Layer visibility: index=$index visible=${layers[index].visible}")
    }

    /**
     * The project's layers become [layers], [active] the one chosen: the open frame follows at once, the canvas draws
     * again, and the next round writes them into `project.json` ([saveRound]).
     */
    private fun applyLayers(layers: List<Layer>, active: LayerId) {
        val current = state.value as? EditorUiState.Ready ?: return
        current.frame?.arrange(layers)
        savedState[KEY_LAYER] = active.value
        state.value = current.copy(
            project = current.project.copy(layers = layers),
            activeLayerId = active,
            revision = current.revision + 1,
            canUndo = history.canUndo,
            canRedo = history.canRedo,
        )
        layersStale = true
        markUnsaved()
        // The onion skin shows the visible layers of the frames around: drawn again when they are others (plan
        // T-029). Their order does not change it: only where something is drawn shows.
        if (shownLayers(layers) != shownLayers(current.project.layers)) loadOnion()
        // The thumbnails show their order too (plan T-059).
        if (shownInOrder(layers) != shownInOrder(current.project.layers)) thumbnailQueue.changedAll()
    }

    private fun shownInOrder(layers: List<Layer>): List<LayerId> = layers.filter { it.visible }.map { it.id }

    private fun shownLayers(layers: List<Layer>): Set<LayerId> = layers.filter { it.visible }.mapTo(HashSet()) { it.id }

    /**
     * Draws the onion skin of the open frame again (spec editor, KB-8), after the one being drawn is cancelled. Off,
     * or with no frame around, there is none. The strokes of a frame left behind reach [editedCells] only once packed
     * on [workScope]: every packing of the frames shown is waited for first, also one started meanwhile. What the
     * repository reads is taken here on the main thread. An onion skin that cannot be drawn (unreadable files, no
     * memory) is just not shown: the drawing goes on (plan T-029, section 3.1). One drawing at a time ([onionLock]): a
     * cancelled one still ends the cell it decodes, so a new one waits for it rather than doubling the memory.
     */
    private fun loadOnion() {
        onionJob?.cancel()
        onionJob = null
        val current = state.value as? EditorUiState.Ready ?: return
        val project = current.project
        val index = current.frameIndex
        val frames = onionFrames(project.onionSkin, index, project.frames.size)
        if (frames.isEmpty) {
            state.update { if (it is EditorUiState.Ready) it.copy(onion = null) else it }
            return
        }
        val ids = (frames.before + frames.after).map { project.frames[it].id }
        onionJob = viewModelScope.launch {
            val images = try {
                onionLock.withLock {
                    while (true) {
                        val packing = ids.mapNotNull { packJobs[it] }
                        if (packing.isEmpty()) break
                        packing.joinAll()
                    }
                    val edited = ids.mapNotNull { id -> editedCells[id]?.let { id to it } }.toMap()
                    val inMemory = ids.mapNotNull { id -> unpackedFrames[id]?.let { id to it } }.toMap()
                    repository.loadOnionSkin(project, frames, edited, inMemory)
                }
            } catch (e: IOException) {
                ensureActive()
                logger.warn(LOG_TAG, "Onion: not drawn ${e.javaClass.simpleName}")
                return@launch
            } catch (e: OutOfMemoryError) {
                ensureActive()
                logger.warn(LOG_TAG, "Onion: not drawn ${e.javaClass.simpleName}")
                return@launch
            }
            // A read that could not be stopped may still come back after another frame or setting.
            ensureActive()
            // The same frames as when it began, too: frames added or taken out move the ones around (plan T-030).
            state.update {
                if (it is EditorUiState.Ready && it.frameIndex == index && it.project.frames == project.frames) {
                    it.copy(onion = images)
                } else {
                    it
                }
            }
        }
    }

    /**
     * A tap on a locked pro brush (spec editor, KB-3): the invite shows on the "Brush" sheet, the brush in use stays,
     * and the brush tapped waits for the reward, also across a recreated screen.
     */
    fun onLockedBrushClick(kind: BrushKind) {
        if (!kind.pro || state.value !is EditorUiState.Ready) return
        savedState[KEY_PRO_PENDING] = kind.name
        savedState[KEY_PRO_INVITE] = true
        state.update { if (it is EditorUiState.Ready) it.copy(proInvite = true) else it }
        logger.info(LOG_TAG, "Pro brush locked: ${kind.name}")
    }

    /**
     * The rewarded ad of the pro brushes granted (spec editor, KB-3); [adWatched] when an ad was watched for it, the
     * only case counted. The four pro brushes open for 24 hours from now, and the brush tapped is chosen. A grant while
     * the pack is open writes no new time and counts nothing: one opening, one ad. Taken also before the screen is
     * ready (a reward after the screen was recreated): the brush waiting is then chosen by [open]. The time is written
     * on [workScope]: the reward may come after the screen was left (the dialog closed while the ad was on its way),
     * and the user who watched the ad still gets the pack on the next opening (plan T-067).
     */
    fun onProBrushesGranted(adWatched: Boolean) {
        val now = repository.nowMillis()
        val alreadyOpen = proBrushesOpen(proMark(proKeptAt, proUnlockedInSession.value), now)
        if (!alreadyOpen) proUnlockedInSession.value = now
        val pending = pendingProBrush()
        if (state.value is EditorUiState.Ready) {
            if (pending != null) updateBrush { it.copy(kind = pending) }
            savedState.remove<String>(KEY_PRO_PENDING)
            savedState.remove<Boolean>(KEY_PRO_INVITE)
            state.update { if (it is EditorUiState.Ready) it.copy(proInvite = false) else it }
        }
        if (alreadyOpen) {
            logger.info(LOG_TAG, "Pro brushes already unlocked")
            return
        }
        if (adWatched) analytics.log(AnalyticsEvent(EVENT_BRUSH_PACK_UNLOCK_REWARDED))
        logger.info(LOG_TAG, "Pro brushes unlocked, ad watched: $adWatched")
        workScope.launch {
            try {
                repository.setBrushPackUnlockedAt(now)
            } catch (e: IOException) {
                // Not the message: it may hold a path.
                logger.warn(LOG_TAG, "Pro brushes: not saved: ${e.javaClass.simpleName}")
                effectChannel.trySend(EditorEffect.SettingNotSaved)
            }
        }
    }

    /** The pro brush tapped while locked, waiting for the reward; null when none. */
    private fun pendingProBrush(): BrushKind? {
        val name = savedState.get<String>(KEY_PRO_PENDING) ?: return null
        return BrushKind.entries.firstOrNull { it.name == name && it.pro }
    }

    fun onBrushClick(kind: BrushKind) {
        if (state.value !is EditorUiState.Ready) return
        updateBrush { it.copy(kind = kind) }
        logger.info(LOG_TAG, "Brush: ${kind.name}")
    }

    /** Sliders are not logged: one drag is dozens of values. */
    fun onBrushSizeChange(sizePx: Int) {
        updateBrush { it.copy(sizePx = sizePx.coerceIn(ToolLimits.sizes)) }
    }

    fun onOpacityChange(percent: Int) {
        updateBrush { it.copy(opacityPercent = percent.coerceIn(ToolLimits.opacities)) }
    }

    fun onStabilizerChange(percent: Int) {
        updateBrush { it.copy(stabilizerPercent = percent.coerceIn(ToolLimits.percents)) }
    }

    /**
     * The pressure switch of the brush chosen: shown at once, then kept on the device. A write that fails keeps the
     * switch as set for this opening and says so.
     */
    fun onPressureChange(on: Boolean) {
        val kind = (state.value as? EditorUiState.Ready)?.brush?.kind ?: return
        pressureInSession.update { it + (kind to on) }
        val before = pressureWriteJob
        val ticket = ++pressureWrites
        pressureWriteJob = viewModelScope.launch {
            before?.join()
            try {
                repository.setBrushPressure(kind, on)
                logger.info(LOG_TAG, "Pressure: saved")
            } catch (e: IOException) {
                logger.warn(LOG_TAG, "Pressure: not saved")
                effectChannel.trySend(EditorEffect.SettingNotSaved)
                return@launch
            }
            // The value kept on the device now says the same, unless a newer switch waits behind this write.
            if (ticket == pressureWrites) pressureInSession.update { it - kind }
        }
    }

    fun onEraserSizeChange(sizePx: Int) {
        updateEraser { it.copy(sizePx = sizePx.coerceIn(ToolLimits.sizes)) }
    }

    fun onSoftnessChange(percent: Int) {
        updateEraser { it.copy(softnessPercent = percent.coerceIn(ToolLimits.percents)) }
    }

    /** "Erase on all layers": on, the eraser clears every visible layer of the frame; off, the selected one only. */
    fun onEraseAllChange(on: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        updateEraser { it.copy(allLayers = on) }
        logger.info(LOG_TAG, "Erase all layers: ${if (on) "on" else "off"}")
    }

    /** A color of the "Color" sheet becomes the color of the brush; the sheet stays open. The color is not logged. */
    fun onColorClick(argb: Int) {
        if (state.value !is EditorUiState.Ready) return
        updateBrush { it.copy(argb = argb or OPAQUE) }
        logger.info(LOG_TAG, "Color: chosen")
    }

    /** "Eyedropper" of the menu of "more": the menu closes, and the next finger on the canvas picks a color. */
    fun onEyedropperClick() {
        if (state.value !is EditorUiState.Ready) return
        setSheet(null)
        state.update { if (it is EditorUiState.Ready) it.copy(eyedropper = true, cameraEdit = null) else it }
        logger.info(LOG_TAG, "Eyedropper: on")
    }

    /**
     * "Ruler" of the menu of "more" (spec editor, KB-5, criterion 5): on, the ruler shows where the design puts it and
     * strokes follow its edge; off, it goes. The menu closes either way, so the ruler is seen at once.
     */
    fun onRulerToggle(on: Boolean) {
        val current = state.value as? EditorUiState.Ready ?: return
        val ruler = if (on) defaultRuler(current) else null
        keepRuler(ruler)
        setSheet(null)
        state.update { if (it is EditorUiState.Ready) it.copy(ruler = ruler) else it }
        logger.info(LOG_TAG, "Ruler: ${if (on) "on" else "off"}")
    }

    /** "Symmetry" of the menu of "more" (spec editor, KB-5, criterion 6); the menu closes. */
    fun onSymmetryToggle(on: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        savedState[KEY_SYMMETRY_ON] = on
        setSheet(null)
        state.update { if (it is EditorUiState.Ready) it.copy(symmetry = on) else it }
        logger.info(LOG_TAG, "Symmetry: ${if (on) "on" else "off"}")
    }

    /** The ruler after a finger moved or turned it; dropped while the ruler is off. Not logged, as the sliders. */
    fun onRulerChange(ruler: Ruler) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.ruler == null) return
        keepRuler(ruler)
        state.update { if (it is EditorUiState.Ready && it.ruler != null) it.copy(ruler = ruler) else it }
    }

    /**
     * "Import photo or video" of the menu (spec editor, KB-12; plan T-036): the system photo picker opens; the
     * "Reference" sheet instead while the project has a reference layer or one is being copied.
     */
    fun onImportClick() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.project.reference != null || current.referenceImport != null) {
            onSheetOpen(EditorSheet.REFERENCE)
            return
        }
        setSheet(null)
        effectChannel.trySend(EditorEffect.PickReference)
    }

    /**
     * The picker gave [uri], null when it was closed: the photo or video is copied into the project, at once, not as
     * a step of the history (plan T-036, question 5), while the "Reference" sheet shows how far it is. One at a time:
     * another answer meanwhile is dropped. Leaving the screen or [onReferenceCancel] stops it, and nothing of it
     * stays. The system may have stopped the app behind the picker: the answer then waits for the project.
     */
    fun onReferencePicked(uri: String?) {
        if (uri == null) return
        if (state.value == EditorUiState.Loading) {
            pendingReference = uri
            return
        }
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.project.reference != null || current.referenceImport != null) return
        state.value = current.copy(referenceImport = ReferenceProgress())
        onSheetOpen(EditorSheet.REFERENCE)
        val id = current.project.id
        val fps = current.project.frameRate.fps
        logger.info(LOG_TAG, "Reference: import fps=$fps")
        importJob = viewModelScope.launch {
            val job = currentCoroutineContext().job
            val result = repository.importReference(id, uri, fps) { done, total ->
                // From the thread that reads; an import given up no longer tells anything.
                state.update {
                    if (it is EditorUiState.Ready && it.referenceImport != null && job.isActive) {
                        it.copy(referenceImport = ReferenceProgress(done, total))
                    } else {
                        it
                    }
                }
            }
            ensureActive()
            when (result) {
                is ReferenceImport.Added -> {
                    logger.info(
                        LOG_TAG,
                        "Reference: added type=${result.reference.type} images=${result.reference.frameCount}",
                    )
                    updateReference(result.reference)
                }
                is ReferenceImport.Failed -> {
                    logger.warn(LOG_TAG, "Reference: ${result.reason}")
                    endReferenceImport()
                    effectChannel.trySend(EditorEffect.ReferenceFailed(result.reason))
                }
            }
        }
    }

    /** "Cancel import": the copy stops, its files go, the sheet closes. */
    fun onReferenceCancel() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.referenceImport == null) return
        importJob?.cancel()
        logger.info(LOG_TAG, "Reference: import cancelled")
        endReferenceImport()
    }

    private fun endReferenceImport() {
        state.update { if (it is EditorUiState.Ready) it.copy(referenceImport = null) else it }
        if ((state.value as? EditorUiState.Ready)?.sheet == EditorSheet.REFERENCE) setSheet(null)
    }

    /** "Opacity" or "Show reference": shown at once, written by the next round, not a step of the history. */
    fun onReferenceChange(opacityPercent: Int, visible: Boolean) {
        val current = state.value as? EditorUiState.Ready ?: return
        val before = current.project.reference ?: return
        val reference = before.copy(opacityPercent = opacityPercent.coerceIn(ToolLimits.percents), visible = visible)
        if (reference == before) return
        referenceStale = true
        updateReference(reference)
        markUnsaved()
        logger.info(LOG_TAG, "Reference: opacity=${reference.opacityPercent} visible=${reference.visible}")
    }

    /**
     * "Remove reference": gone from the screen at once, then from the project, also when the screen is left meanwhile;
     * not a step of the history. When the project cannot be written, the layer comes back and the screen says so.
     */
    fun onReferenceRemove() {
        val current = state.value as? EditorUiState.Ready ?: return
        val removed = current.project.reference ?: return
        val changeNotSaved = referenceStale
        referenceStale = false
        updateReference(null)
        setSheet(null)
        logger.info(LOG_TAG, "Reference: removed")
        workScope.launch {
            val outcome = repository.removeReference(current.project.id)
            if (outcome == SaveOutcome.SAVED || outcome == SaveOutcome.GONE) return@launch
            logger.warn(LOG_TAG, "Reference: not removed $outcome")
            // Not over an import begun meanwhile: it finds the layer still there and fails by itself.
            updateReference(removed)
            if (changeNotSaved) {
                referenceStale = true
                markUnsaved()
            }
            effectChannel.trySend(EditorEffect.ReferenceNotRemoved)
        }
    }

    private fun updateReference(reference: ReferenceLayer?) {
        state.update {
            if (it is EditorUiState.Ready) {
                it.copy(project = it.project.copy(reference = reference), referenceImport = null)
            } else {
                it
            }
        }
        loadReference()
    }

    /**
     * Reads the image of the reference layer for the open frame; the one shown stays when it is the same (a photo is
     * under every frame). One image is in memory: a layer hidden, or a video that is over, has none.
     */
    private fun loadReference() {
        referenceJob?.cancel()
        referenceJob = null
        val current = state.value as? EditorUiState.Ready ?: return
        val project = current.project
        val reference = project.reference
        val index = reference?.takeIf { it.visible }
            ?.let { ReferencePlacement.imageIndex(it, project.frames, current.frameIndex) }
        if (reference != null && index != null && index == referenceIndex && current.referenceImage != null) return
        referenceIndex = null
        state.update { if (it is EditorUiState.Ready) it.copy(referenceImage = null) else it }
        if (reference == null || index == null) return
        referenceJob = viewModelScope.launch {
            val image = try {
                repository.referenceImage(project.id, reference, index)
            } catch (e: IOException) {
                ensureActive()
                logger.warn(LOG_TAG, "Reference: not read ${e.javaClass.simpleName}")
                null
            } catch (e: OutOfMemoryError) {
                ensureActive()
                logger.warn(LOG_TAG, "Reference: not read ${e.javaClass.simpleName}")
                null
            }
            // A read that could not be stopped may come back after another frame.
            ensureActive()
            referenceIndex = index
            state.update { if (it is EditorUiState.Ready) it.copy(referenceImage = image) else it }
        }
    }

    /**
     * The guidance of the lesson of [project] (spec editor, KB-18; plan T-039): waits for its attempt, as progress
     * that cannot be read yet reads as none, then loads the steps. The canvas waits for neither.
     */
    private fun followLesson(project: Project) {
        if (project.isUserProject) return
        lessonJob = viewModelScope.launch {
            val attempt = repository.lessonAttempt(project).firstOrNull { it != null } ?: return@launch
            lessonAttempt = attempt
            lessonStep = attempt.step.coerceIn(0, (attempt.stepCount - 1).coerceAtLeast(0))
            logger.info(LOG_TAG, "Lesson: step ${lessonStep + 1} of ${attempt.stepCount}")
            state.update {
                if (it is EditorUiState.Ready) it.copy(lesson = LessonUi(lessonStep, attempt.stepCount)) else it
            }
            loadLesson()
        }
    }

    /** Loads the steps; the screen then goes to the frame and the layer of the step, unless the user did something. */
    private fun loadLesson() {
        val attempt = lessonAttempt ?: return
        val kind = (state.value as? EditorUiState.Ready)?.project?.kind as? ProjectKind.Lesson ?: return
        lessonPackJob?.cancel()
        // The card with "Try again" stays until there is an answer.
        val retrying = (state.value as? EditorUiState.Ready)?.lesson?.failed == true
        if (retrying) updateLesson { it.copy(retrying = true) }
        lessonPackJob = viewModelScope.launch {
            val pack = repository.loadLesson(kind.lessonId, attempt.contentVersion)
            // A load that could not be stopped may come back after another opening.
            ensureActive()
            if (pack == null || pack.steps.isEmpty()) {
                updateLesson { it.copy(failed = true, retrying = false) }
                return@launch
            }
            lessonPack = pack
            // The progress refuses a step past the count it started with.
            lessonStepCount = minOf(attempt.stepCount, pack.steps.size)
            lessonStep = lessonStep.coerceIn(0, lessonStepCount - 1)
            val untouched = lessonUntouched()
            // "Next step" shows where "Try again" was: the second of two taps is not for it.
            if (retrying) lessonMovedAt = soundPlayer.elapsedMillis()
            showLessonStep()
            if (untouched) goToLessonTarget()
        }
    }

    /**
     * The user did nothing yet: no finger on the canvas, no change, no choice, no sheet open, also before the system
     * stopped the app. Going to the frame of the step then takes nothing away from them (plan T-039, question 6).
     */
    private fun lessonUntouched(): Boolean {
        val current = state.value as? EditorUiState.Ready ?: return false
        return savedState.get<String>(KEY_FRAME) == null &&
            savedState.get<String>(KEY_LAYER) == null &&
            savedState.get<Boolean>(KEY_LESSON_TOUCHED) != true &&
            current.revision == 0 &&
            !current.canUndo &&
            current.sheet == null &&
            current.draft?.text.isNullOrEmpty() &&
            current.playback == null &&
            current.frameSelection == null &&
            historyJob?.isActive != true
    }

    /**
     * A finger landed on the canvas, with any tool: what it draws, moves or lassoes is not taken away when the steps
     * come. Kept when the system stops the app (plan T-039, question 6).
     */
    fun onCanvasTouch() {
        if (lessonPack != null || savedState.get<Boolean>(KEY_LESSON_TOUCHED) == true) return
        val project = (state.value as? EditorUiState.Ready)?.project ?: return
        if (!project.isUserProject) savedState[KEY_LESSON_TOUCHED] = true
    }

    private fun updateLesson(change: (LessonUi) -> LessonUi) {
        state.update {
            val lesson = (it as? EditorUiState.Ready)?.lesson ?: return@update it
            it.copy(lesson = change(lesson))
        }
    }

    /** The card shows step [lessonStep], then its red guide once read. */
    private fun showLessonStep() {
        val pack = lessonPack ?: return
        val index = lessonStep
        val step = pack.steps[index]
        updateLesson {
            LessonUi(
                step = index,
                stepCount = lessonStepCount,
                title = step.title,
                instruction = step.instruction,
                frameIndex = step.frame,
                loaded = true,
                hasDemo = step.demoFrameCount > 0,
                stepsTaken = lessonStepsTaken,
            )
        }
        lessonGuideJob?.cancel()
        if (!step.hasGuide) return
        lessonGuideJob = viewModelScope.launch {
            val guide = repository.guideImage(pack, index)
            // A read that could not be stopped may come back after the step was left.
            ensureActive()
            updateLesson { it.copy(guide = guide) }
        }
    }

    /**
     * Opens the frame of the step and chooses its layer, by their places, the last one when there are fewer now. A
     * hidden layer shows again: nothing can be drawn into one (plan T-039, question 5).
     */
    private fun goToLessonTarget() {
        val step = lessonPack?.steps?.get(lessonStep) ?: return
        val current = state.value as? EditorUiState.Ready ?: return
        val layers = current.project.layers
        val layer = layers[step.layer.coerceIn(layers.indices)]
        if (layer.visible) {
            onLayerSelect(layer.id)
        } else {
            applyLayers(layers.map { if (it.id == layer.id) it.copy(visible = true) else it }, layer.id)
        }
        val index = step.frame.coerceIn(current.project.frames.indices)
        val now = state.value as? EditorUiState.Ready ?: return
        // The same frame stays as it is, also while it is still being read.
        if (index != now.frameIndex || (now.frame == null && frameJob?.isActive != true)) goToFrame(now, index)
    }

    /**
     * "Next step", or "Finish" on the last one (spec editor, KB-18). Waits for an undo or a redo still running, as a
     * stroke. A second tap does nothing while the first waits, nor right after it, so a double tap is one step.
     */
    fun onLessonNext() {
        val now = soundPlayer.elapsedMillis()
        if (lessonPack == null || lessonMoving || exporting || leaving) return
        if (lessonMovedAt?.let { now - it < LESSON_TAP_GUARD_MILLIS } == true) return
        stopPlayback()
        lessonMoving = true
        afterHistory {
            lessonMoving = false
            nextLessonStep()
        }
    }

    private fun nextLessonStep() {
        val current = state.value as? EditorUiState.Ready ?: return
        val kind = current.project.kind as? ProjectKind.Lesson ?: return
        // Back, tapped while this waited, wins.
        if (exporting || leaving) return
        stopPlayback()
        endSelection()
        onFrameSelectionClose()
        onEyedropperCancel()
        setSheet(null)
        lessonMovedAt = soundPlayer.elapsedMillis()
        if (lessonStep >= lessonStepCount - 1) {
            finishLesson(kind.lessonId, current.project.id)
            return
        }
        lessonStep++
        lessonStepsTaken++
        logger.info(LOG_TAG, "Lesson: step ${lessonStep + 1} of $lessonStepCount")
        showLessonStep()
        goToLessonTarget()
        lessonStepPending = true
        lessonStepStale = true
        val before = lessonWriteJob
        // At once, not with the autosave: the app stopped right after comes back at this step (spec lessons, KB-4).
        lessonWriteJob = workScope.launch {
            before?.join()
            writeLessonStep(kind.lessonId)
        }
        markUnsaved()
    }

    /** What is not saved is written first, as [onExportClick]; marking the lesson done is for the screen after. */
    private fun finishLesson(lessonId: String, projectId: ProjectId) {
        exporting = true
        viewModelScope.launch {
            requestSave(SaveTrigger.EXPORT).join()
            exporting = false
            if (lastSaveFailed || projectGone) return@launch
            logger.info(LOG_TAG, "Lesson: done")
            effectChannel.trySend(EditorEffect.LessonDone(lessonId, projectId))
        }
    }

    /** Writes [lessonStep] into the progress unless it is there; false when it failed, the next round tries again. */
    private suspend fun writeLessonStep(lessonId: String): Boolean {
        if (!lessonStepPending) return true
        lessonStepPending = false
        try {
            // False: the lesson is not in progress any more, there is nothing to keep the step for.
            if (!repository.setLessonStep(lessonId, lessonStep)) logger.warn(LOG_TAG, "Lesson: not in progress")
        } catch (e: IOException) {
            lessonStepPending = true
            logger.warn(LOG_TAG, "Lesson: step not saved ${e.javaClass.simpleName}")
            return false
        }
        return true
    }

    /** "Try again" of the card: loads the steps again. */
    fun onLessonRetry() {
        val lesson = (state.value as? EditorUiState.Ready)?.lesson ?: return
        if (!lesson.failed || lesson.retrying) return
        loadLesson()
    }

    /** "Show me": plays the example of the step once over the canvas, or stops it when it plays (KB-18). */
    fun onLessonDemo() {
        val pack = lessonPack ?: return
        val lesson = (state.value as? EditorUiState.Ready)?.lesson ?: return
        if (lesson.demoRunning) {
            stopDemo()
            return
        }
        val index = lessonStep
        if (!lesson.hasDemo) return
        stopPlayback()
        endSelection()
        onFrameSelectionClose()
        onEyedropperCancel()
        setSheet(null)
        logger.info(LOG_TAG, "Lesson: demo")
        updateLesson { it.copy(demoRunning = true) }
        lessonDemoJob = viewModelScope.launch {
            val shown = playLessonDemo(
                count = pack.steps[index].demoFrameCount,
                frameRate = pack.frameRate,
                clock = soundPlayer::elapsedMillis,
                read = { image, reuse -> repository.demoImage(pack, index, image, reuse) },
                show = { image -> updateLesson { it.copy(demo = image) } },
            )
            stopDemo()
            if (!shown) effectChannel.trySend(EditorEffect.LessonDemoFailed)
        }
    }

    private fun stopDemo() {
        lessonDemoJob?.cancel()
        lessonDemoJob = null
        updateLesson { if (it.demoRunning) it.copy(demoRunning = false, demo = null) else it }
    }

    /** "Replay tour" of the menu: the menu closes, the tour shows from its first step (spec editor, KB-17). */
    fun onReplayTour() {
        if (state.value !is EditorUiState.Ready) return
        stopPlayback()
        endSelection()
        onFrameSelectionClose()
        setSheet(null)
        showTour(TourStep.entries.first())
        logger.info(LOG_TAG, "Tour: replay")
    }

    /** "Next": the next step; after the last one the tour ends. */
    fun onTourNext() {
        val step = (state.value as? EditorUiState.Ready)?.tour ?: return
        val next = step.next
        if (next != null) showTour(next) else endTour("finished")
    }

    /** "Skip tour", or Back of the device. */
    fun onTourSkip() {
        val step = (state.value as? EditorUiState.Ready)?.tour ?: return
        endTour("skipped at ${step.ordinal + 1}")
    }

    private fun showTour(step: TourStep?) {
        savedState[KEY_TOUR] = step?.name
        state.update { if (it is EditorUiState.Ready) it.copy(tour = step) else it }
    }

    /** The tour closes and does not show by itself again; not cancelled with the screen, as the user may leave now. */
    private fun endTour(how: String) {
        showTour(null)
        // Also when the write below fails: "Try again", or the app stopped by the system, does not show it again.
        savedState[KEY_TOUR_ENDED] = true
        logger.info(LOG_TAG, "Tour: $how")
        workScope.launch {
            try {
                repository.markTourSeen()
            } catch (e: IOException) {
                // Not the message: it may hold a path. The tour shows once more at the next opening.
                logger.warn(LOG_TAG, "Tour: not saved: ${e.javaClass.simpleName}")
            }
        }
    }

    /** "Sound" of the menu: the menu closes, the "Sound" sheet opens (spec editor, KB-13; plan T-032). */
    fun onSoundOpen() {
        onSheetOpen(EditorSheet.SOUND)
    }

    /** "Music": the system picker opens; not while recording or while a sound is being added. */
    fun onMusicClick() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.recording != null || current.soundBusy) return
        effectChannel.trySend(EditorEffect.PickMusic)
    }

    /**
     * The picker gave [uri], null when it was closed: the music is copied into the project from its start, at once,
     * not as a step of the history (plan T-032, questions 2 and 5). Neither its name nor its address is logged. The
     * system may have stopped the app behind the picker: its answer then comes while the project still opens, and
     * waits for it.
     */
    fun onMusicPicked(uri: String?) {
        if (uri == null) return
        if (state.value == EditorUiState.Loading) {
            pendingMusic = uri
            return
        }
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.recording != null || current.soundBusy) return
        setSoundBusy(true)
        // Not cancelled with the screen: a copy cut half way would leave a file no line of project.json names.
        workScope.launch {
            when (val music = soundSource.readMusic(uri)) {
                is MusicFile.Ok -> {
                    val clip = SoundClip(
                        id = SoundClipId.random(),
                        type = SoundType.MUSIC,
                        title = music.title,
                        fileExtension = music.extension,
                        startFrameId = null,
                        durationMillis = music.durationMillis,
                        effectSource = null,
                    )
                    // The list of effects or its error would hide the new sound: the sounds show again.
                    if (addSound(clip, music.bytes)) onEffectsBack()
                }
                MusicFile.TooLarge -> soundFailed(SoundFailure.TOO_LARGE, "Sound: music TOO_LARGE")
                MusicFile.NotAudio -> soundFailed(SoundFailure.NOT_AUDIO, "Sound: music NOT_AUDIO")
                MusicFile.Unreadable -> soundFailed(SoundFailure.UNREADABLE, "Sound: music UNREADABLE")
            }
            setSoundBusy(false)
        }
    }

    /**
     * "Record", [name] being what the voice will be called (the screen counts the voices, as it names layers). The
     * permission is checked right before each recording, never remembered ([hasPermission] is read by the screen
     * at the tap): with it the recording starts; without, the system asks, unless it was refused for good, when the
     * card that leads to the settings shows (spec editor, KB-13, question 13).
     */
    fun onRecordClick(hasPermission: Boolean, name: String) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.recording != null || current.soundBusy) return
        pendingVoiceName = name
        when {
            hasPermission -> startRecording()
            current.micAccess == MicAccess.BLOCKED -> {
                state.update { if (it is EditorUiState.Ready) it.copy(showMicSettings = true) else it }
                logger.info(LOG_TAG, "Sound: mic settings card")
            }
            else -> effectChannel.trySend(EditorEffect.RequestMicPermission)
        }
    }

    /**
     * The answer of the system to the question of the microphone: allowed, the recording starts (while the sheet is
     * still open); refused, the screen says recording needs it, and "Record" shows the card next time when the
     * system will not ask again ([canAskAgain] false).
     */
    fun onMicPermissionResult(granted: Boolean, canAskAgain: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        if (granted) {
            logger.info(LOG_TAG, "Sound: mic allowed")
            state.update {
                if (it is EditorUiState.Ready) it.copy(micAccess = MicAccess.UNKNOWN, showMicSettings = false) else it
            }
            startRecording()
            return
        }
        val access = if (canAskAgain) MicAccess.DENIED else MicAccess.BLOCKED
        logger.info(LOG_TAG, "Sound: mic ${access.name}")
        state.update { if (it is EditorUiState.Ready) it.copy(micAccess = access) else it }
        effectChannel.trySend(EditorEffect.MicNeeded)
    }

    /** "Stop", the 5 minutes reached: the voice is kept from the frame open when "Record" was tapped. */
    fun onStopRecording() {
        val current = state.value as? EditorUiState.Ready ?: return
        val recording = current.recording ?: return
        clockJob?.cancel()
        clockJob = null
        // The frames when "Stop" is tapped: once the recording leaves the state, applyFrames no longer moves it.
        val framesAtStop = current.project.frames
        state.update { if (it is EditorUiState.Ready) it.copy(recording = null, soundBusy = true) else it }
        // Not cancelled with the screen: a voice stopped as the screen goes still reaches the project.
        workScope.launch {
            val voice = recorder.stop()
            if (voice == null) {
                soundFailed(SoundFailure.RECORD_FAILED, "Sound: voice too short")
            } else {
                // A frame added since the last saving is written first: a sound may only start at a saved frame.
                if (framesStale) requestSave(SaveTrigger.TIMER).join()
                val frames = (state.value as? EditorUiState.Ready)?.project?.frames ?: framesAtStop
                // Its frame deleted while the file was read or the frames saved: the frame before it, by the rule of
                // every sound (plan T-032, review), not the frame open.
                val start = SoundPlacement.reattachFrame(recording.startFrameId, framesAtStop, frames)
                val clip = SoundClip(
                    id = SoundClipId.random(),
                    type = SoundType.VOICE,
                    title = recording.name,
                    fileExtension = VOICE_EXTENSION,
                    startFrameId = start,
                    durationMillis = voice.durationMillis,
                    effectSource = null,
                )
                // As for music: the new voice shows, not the list of effects.
                if (addSound(clip, voice.bytes)) onEffectsBack()
            }
            setSoundBusy(false)
        }
    }

    /** "Open settings" of the card: the settings of the app open. */
    fun onOpenMicSettings() {
        if (state.value !is EditorUiState.Ready) return
        logger.info(LOG_TAG, "Sound: open settings")
        effectChannel.trySend(EditorEffect.OpenAppSettings)
    }

    /** Back from the settings of the app: allowed there, the card goes and "Record" records again. */
    fun onMicSettingsReturn(hasPermission: Boolean) {
        if (!hasPermission) return
        logger.info(LOG_TAG, "Sound: mic allowed in settings")
        state.update {
            if (it is EditorUiState.Ready) it.copy(micAccess = MicAccess.UNKNOWN, showMicSettings = false) else it
        }
    }

    /**
     * "Effects": the basic set loads in the sheet in place of the project's sounds (spec editor, KB-13; plan T-033).
     * Tapped again while the set failed to load, it tries again; while loading or shown, nothing happens.
     */
    fun onEffectsClick() {
        val current = state.value as? EditorUiState.Ready ?: return
        // On the list of a pack, "Effects" shows the basic set (plan T-034).
        val basicShown = current.openPack == null
        if (basicShown && (current.effects == EffectsPanel.Loading || current.effects is EffectsPanel.Ready)) return
        packOfferJob?.cancel()
        packOfferJob = null
        state.update { if (it is EditorUiState.Ready) it.copy(packOffer = null) else it }
        loadEffects()
    }

    /** "Try again" of the panel of effects: the set shown, the basic one or a pack (plan T-034). */
    fun onEffectsRetry() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.effects != EffectsPanel.Failed) return
        loadEffects(current.openPack)
    }

    /** The back button of the panel: the project's sounds show again; a set still loading is dropped. */
    fun onEffectsBack() {
        effectsJob?.cancel()
        effectsJob = null
        state.update { if (it is EditorUiState.Ready) it.copy(effects = null, openPack = null) else it }
    }

    /**
     * A tap on effect [id] of the set: its file is copied into the project, starting at the frame open at the tap, at
     * once and not as a step of the history, as music and voices (plan T-033, section 3.1). Once written, the sheet
     * shows the project's sounds again, the new one last.
     */
    fun onEffectPicked(id: String) {
        val current = state.value as? EditorUiState.Ready ?: return
        val panel = current.effects as? EffectsPanel.Ready ?: return
        val effect = panel.effects.firstOrNull { it.id == id } ?: return
        if (current.soundBusy || current.recording != null) return
        val start = current.project.frames.getOrNull(current.frameIndex)?.id ?: return
        val framesAtTap = current.project.frames
        setSoundBusy(true)
        // Not cancelled with the screen, as music and voices (T-032): a copy cut half way would leave a file no line
        // of project.json names.
        workScope.launch {
            val bytes = soundSource.bytesOf(effect)
            if (bytes == null) {
                logger.warn(LOG_TAG, "Sound: effect file not read")
                state.update {
                    // Not when the sheet closed or the list went back while the file was read.
                    val shown = it is EditorUiState.Ready &&
                        it.sheet == EditorSheet.SOUND &&
                        it.effects is EffectsPanel.Ready
                    if (shown) (it as EditorUiState.Ready).copy(effects = EffectsPanel.Failed) else it
                }
            } else {
                // A frame added since the last saving is written first: a sound may only start at a saved frame.
                if (framesStale) requestSave(SaveTrigger.TIMER).join()
                // Its frame deleted while the file was read: the frame before it, by the rule of every sound (T-032).
                val frames = (state.value as? EditorUiState.Ready)?.project?.frames ?: framesAtTap
                val clip = SoundClip(
                    id = SoundClipId.random(),
                    type = SoundType.EFFECT,
                    title = effect.title,
                    fileExtension = effect.fileExtension,
                    startFrameId = SoundPlacement.reattachFrame(start, framesAtTap, frames),
                    durationMillis = effect.durationMillis,
                    effectSource = EffectSource(packId = effect.packId, soundId = effect.id),
                )
                if (addSound(clip, bytes)) {
                    state.update { if (it is EditorUiState.Ready) it.copy(effects = null, openPack = null) else it }
                }
            }
            setSoundBusy(false)
        }
    }

    /**
     * A tap on [pack] while a tap asks for the ad (spec editor, KB-14; plan T-034, section 3.1), also "Try again" of
     * the line of the error and a tap in the list of a pack whose 24 hours ended. The index of every pack is checked
     * first (from the device, or from R2): the invite shows only when every pack can be used, the line of the error
     * otherwise. A list open closes. Nothing while recording or while a sound is copied: an ad over the screen would
     * stop the recording. A later tap drops the check of the one before.
     */
    fun onLockedPackClick(pack: EffectPack) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.sheet != EditorSheet.SOUND || current.recording != null || current.soundBusy) return
        effectsJob?.cancel()
        effectsJob = null
        packOfferJob?.cancel()
        val checking = PackOffer(pack, PackOfferStep.CHECKING)
        state.update {
            if (it is EditorUiState.Ready) it.copy(effects = null, openPack = null, packOffer = checking) else it
        }
        logger.info(LOG_TAG, "Sound: pack ${pack.id} locked")
        packOfferJob = viewModelScope.launch {
            val failure = soundSource.packsFailure()
            if (failure != null) logger.warn(LOG_TAG, "Sound: effect packs $failure")
            val step = if (failure == null) PackOfferStep.INVITE else PackOfferStep.UNAVAILABLE
            state.update {
                // Only the latest check, while its sheet is still open.
                val latest = it is EditorUiState.Ready && it.packOffer == checking
                if (latest) (it as EditorUiState.Ready).copy(packOffer = PackOffer(pack, step)) else it
            }
        }
    }

    /** A tap on [pack] once the packs are open, or with the placement off (MC-05): its list loads in the sheet. */
    fun onPackClick(pack: EffectPack) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.sheet != EditorSheet.SOUND || current.recording != null || current.soundBusy) return
        packOfferJob?.cancel()
        packOfferJob = null
        state.update { if (it is EditorUiState.Ready) it.copy(packOffer = null) else it }
        loadEffects(pack)
    }

    /**
     * The rewarded ad of the effect packs granted (spec editor, KB-14); [adWatched] when an ad was watched for it, the
     * only case counted. Every pack opens for 24 hours from now, and the list of the pack tapped shows while its sheet
     * is open. A grant while the packs are open writes no new time and counts nothing. The time is written on
     * [workScope]: the reward may reach a view model whose screen was left while the ad loaded (plan T-034).
     */
    fun onSoundPacksGranted(adWatched: Boolean) {
        val now = repository.nowMillis()
        val alreadyOpen = proBrushesOpen(proMark(packsKeptAt, packsUnlockedInSession.value), now)
        if (!alreadyOpen) packsUnlockedInSession.value = now
        val offer = (state.value as? EditorUiState.Ready)?.packOffer
        if (offer != null) {
            packOfferJob?.cancel()
            packOfferJob = null
            state.update { if (it is EditorUiState.Ready) it.copy(packOffer = null) else it }
            loadEffects(offer.pack)
        }
        if (alreadyOpen) {
            logger.info(LOG_TAG, "Effect packs already unlocked")
            return
        }
        if (adWatched) analytics.log(AnalyticsEvent(EVENT_SOUND_PACK_UNLOCK_REWARDED))
        logger.info(LOG_TAG, "Effect packs unlocked, ad watched: $adWatched")
        workScope.launch {
            try {
                repository.setSoundPacksUnlockedAt(now)
            } catch (e: IOException) {
                // Not the message: it may hold a path.
                logger.warn(LOG_TAG, "Effect packs: not saved: ${e.javaClass.simpleName}")
                effectChannel.trySend(EditorEffect.SettingNotSaved)
            }
        }
    }

    /**
     * Loads [pack], the basic set when null; the result is dropped when the sheet closed, the panel went back or
     * another set was asked for meanwhile.
     */
    private fun loadEffects(pack: EffectPack? = null) {
        effectsJob?.cancel()
        state.update {
            if (it is EditorUiState.Ready) it.copy(effects = EffectsPanel.Loading, openPack = pack) else it
        }
        effectsJob = viewModelScope.launch {
            val result = if (pack == null) soundSource.basicSet() else soundSource.packSet(pack)
            val panel = when (result) {
                is EffectSetResult.Ready -> EffectsPanel.Ready(result.effects)
                is EffectSetResult.Unavailable -> {
                    logger.warn(LOG_TAG, "Sound: effects ${pack?.id ?: BASIC_EFFECTS_PACK} ${result.reason}")
                    EffectsPanel.Failed
                }
            }
            state.update {
                val loading = it is EditorUiState.Ready &&
                    it.sheet == EditorSheet.SOUND &&
                    it.effects == EffectsPanel.Loading &&
                    it.openPack == pack
                if (loading) (it as EditorUiState.Ready).copy(effects = panel) else it
            }
        }
    }

    /** Starts recording from the open frame, with the name "Record" was tapped with; only while the sheet is open. */
    private fun startRecording() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (current.sheet != EditorSheet.SOUND || current.recording != null || current.soundBusy) return
        val start = current.project.frames.getOrNull(current.frameIndex)?.id ?: return
        val name = pendingVoiceName ?: return
        if (!recorder.start(onLimit = ::onStopRecording)) {
            soundFailed(SoundFailure.RECORD_FAILED, "Sound: RECORD_FAILED")
            return
        }
        logger.info(LOG_TAG, "Sound: recording")
        state.update {
            if (it is EditorUiState.Ready) {
                it.copy(
                    recording = VoiceRecording(start, name),
                    showMicSettings = false,
                )
            } else {
                it
            }
        }
        clockJob = viewModelScope.launch {
            var elapsed = 0L
            // No further than the longest recording: the recorder stops there and calls onStopRecording.
            while (elapsed < VoiceRecorder.MAX_MILLIS) {
                delay(RECORDING_TICK_MILLIS)
                elapsed += RECORDING_TICK_MILLIS
                state.update { ready ->
                    val running = (ready as? EditorUiState.Ready)?.recording ?: return@update ready
                    ready.copy(recording = running.copy(elapsedMillis = elapsed))
                }
            }
        }
    }

    /**
     * Adds [clip] to the project, the file [bytes] copied next to it; the screen shows it once written. True when it
     * was written (plan T-033: the panel of effects closes then).
     */
    private suspend fun addSound(clip: SoundClip, bytes: ByteArray): Boolean {
        val id = (state.value as? EditorUiState.Ready)?.project?.id ?: return false
        return when (val outcome = repository.addSound(id, clip, bytes)) {
            SaveOutcome.SAVED -> {
                state.update {
                    if (it is EditorUiState.Ready) {
                        it.copy(
                            project = it.project.copy(sounds = it.project.sounds + clip),
                        )
                    } else {
                        it
                    }
                }
                logger.info(LOG_TAG, "Sound: ${clip.type.name.lowercase(Locale.ROOT)} added ms=${clip.durationMillis}")
                true
            }
            SaveOutcome.NO_SPACE -> {
                soundFailed(SoundFailure.NO_SPACE, "Sound: ${outcome.name}")
                false
            }
            SaveOutcome.FAILED, SaveOutcome.GONE -> {
                soundFailed(SoundFailure.SAVE_FAILED, "Sound: ${outcome.name}")
                false
            }
        }
    }

    private fun soundFailed(reason: SoundFailure, line: String) {
        logger.warn(LOG_TAG, line)
        effectChannel.trySend(EditorEffect.SoundFailed(reason))
    }

    private fun setSoundBusy(busy: Boolean) {
        state.update { if (it is EditorUiState.Ready) it.copy(soundBusy = busy) else it }
    }

    /** Where the ruler starts on the canvas of the open frame, or of the project while the frame is being read. */
    private fun defaultRuler(current: EditorUiState.Ready): Ruler {
        val frame = current.frame
        if (frame != null) return Ruler.default(frame.width, frame.height)
        val size = canvasSize(current.project.aspectRatio, current.project.resolution)
        return Ruler.default(size.width, size.height)
    }

    private fun keepRuler(ruler: Ruler?) {
        savedState[KEY_RULER_ON] = ruler != null
        savedState[KEY_RULER_X] = ruler?.cx
        savedState[KEY_RULER_Y] = ruler?.cy
        savedState[KEY_RULER_ANGLE] = ruler?.angleDegrees
    }

    /** The ruler kept in the saved state: null when off; where it starts when a value is missing or not a number. */
    private fun savedRuler(project: Project): Ruler? {
        if (savedState.get<Boolean>(KEY_RULER_ON) != true) return null
        val x = savedState.get<Float>(KEY_RULER_X)
        val y = savedState.get<Float>(KEY_RULER_Y)
        val angle = savedState.get<Float>(KEY_RULER_ANGLE)
        if (x == null || y == null || angle == null || !x.isFinite() || !y.isFinite() || !angle.isFinite()) {
            val size = canvasSize(project.aspectRatio, project.resolution)
            return Ruler.default(size.width, size.height)
        }
        return Ruler(x, y, angle)
    }

    /** "Close gaps" of the "Fill" sheet (spec editor, KB-4). */
    fun onGapsChange(level: GapLevel) {
        if (state.value !is EditorUiState.Ready) return
        updateFill { it.copy(gaps = level) }
        logger.info(LOG_TAG, "Fill gaps: ${level.name}")
    }

    /** "Tolerance" of the "Fill" sheet; not logged, as the other sliders. */
    fun onToleranceChange(percent: Int) {
        updateFill { it.copy(tolerancePercent = percent.coerceIn(ToolLimits.percents)) }
    }

    /** "Fill under lines" of the "Fill" sheet. */
    fun onUnderLinesChange(on: Boolean) {
        if (state.value !is EditorUiState.Ready) return
        updateFill { it.copy(underLines = on) }
        logger.info(LOG_TAG, "Fill under lines: ${if (on) "on" else "off"}")
    }

    /** The eyedropper goes off without picking: "more" again, Back, another tool or sheet. */
    fun onEyedropperCancel() {
        val current = state.value as? EditorUiState.Ready ?: return
        if (!current.eyedropper) return
        state.update { if (it is EditorUiState.Ready) it.copy(eyedropper = false) else it }
        logger.info(LOG_TAG, "Eyedropper: off")
    }

    /**
     * The finger of the eyedropper left the canvas at ([x], [y]), in pixels of the canvas of frame [frameId]: the color
     * seen there becomes the color of the brush, and the eyedropper goes off. Outside the canvas the eyedropper stays
     * on; a frame no longer open, or the eyedropper off, does nothing.
     */
    fun onColorPick(frameId: FrameId, x: Float, y: Float) {
        val current = state.value as? EditorUiState.Ready ?: return
        if (!current.eyedropper) return
        val frame = current.frame?.takeIf { it.frameId == frameId } ?: return
        // floor, not toInt: -0.5 is outside the canvas, not on its first pixel.
        val color = frame.colorAt(floor(x).toInt(), floor(y).toInt()) ?: return
        val brush = current.brush.copy(argb = color)
        savedState[KEY_COLOR] = color
        state.update { if (it is EditorUiState.Ready) it.copy(brush = brush, eyedropper = false) else it }
        logger.info(LOG_TAG, "Color: picked")
    }

    private fun updateBrush(change: (BrushSettings) -> BrushSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val brush = change(current.brush)
        savedState[KEY_BRUSH] = brush.kind.name
        savedState[KEY_SIZE] = brush.sizePx
        savedState[KEY_OPACITY] = brush.opacityPercent
        savedState[KEY_STABILIZER] = brush.stabilizerPercent
        savedState[KEY_COLOR] = brush.argb
        state.update { if (it is EditorUiState.Ready) it.copy(brush = brush) else it }
    }

    /** Sliders are not logged, as for the brush. */
    private fun updateEraser(change: (EraserSettings) -> EraserSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val eraser = change(current.eraser)
        savedState[KEY_ERASER_SIZE] = eraser.sizePx
        savedState[KEY_SOFTNESS] = eraser.softnessPercent
        savedState[KEY_ERASE_ALL] = eraser.allLayers
        state.update { if (it is EditorUiState.Ready) it.copy(eraser = eraser) else it }
    }

    private fun updateFill(change: (FillSettings) -> FillSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val fill = change(current.fill)
        savedState[KEY_GAPS] = fill.gaps.name
        savedState[KEY_TOLERANCE] = fill.tolerancePercent
        savedState[KEY_UNDER_LINES] = fill.underLines
        state.update { if (it is EditorUiState.Ready) it.copy(fill = fill) else it }
    }

    /** The fill settings kept in the saved state; a value missing or out of range is the default one. */
    private fun savedFill(): FillSettings {
        val defaults = FillSettings()
        val gaps = savedState.get<String>(KEY_GAPS)
        return FillSettings(
            gaps = GapLevel.entries.firstOrNull { it.name == gaps } ?: defaults.gaps,
            tolerancePercent = savedState.get<Int>(KEY_TOLERANCE)?.takeIf { it in ToolLimits.percents }
                ?: defaults.tolerancePercent,
            underLines = savedState.get<Boolean>(KEY_UNDER_LINES) ?: defaults.underLines,
        )
    }

    private fun updateShape(change: (ShapeSettings) -> ShapeSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val shape = change(current.shape)
        savedState[KEY_SHAPE_KIND] = shape.kind.name
        savedState[KEY_SHAPE_STROKE] = shape.strokePx
        savedState[KEY_SHAPE_FILLED] = shape.filled
        state.update { if (it is EditorUiState.Ready) it.copy(shape = shape) else it }
    }

    private fun updateText(change: (TextSettings) -> TextSettings) {
        val current = state.value as? EditorUiState.Ready ?: return
        val text = change(current.text)
        savedState[KEY_TEXT_FONT] = text.font.name
        savedState[KEY_TEXT_SIZE] = text.sizePt
        savedState[KEY_TEXT_COLOR] = text.colorIndex
        state.update { if (it is EditorUiState.Ready) it.copy(text = text) else it }
    }

    /** Changes the text being typed; nothing when none is (the "Text" sheet is closed). */
    private fun updateDraft(change: (TextDraft) -> TextDraft) {
        val current = state.value as? EditorUiState.Ready ?: return
        val draft = change(current.draft ?: return)
        keepDraft(draft)
        state.update { if (it is EditorUiState.Ready) it.copy(draft = draft) else it }
    }

    private fun keepDraft(draft: TextDraft?) {
        savedState[KEY_DRAFT_TEXT] = draft?.text
        savedState[KEY_DRAFT_X] = draft?.x
        savedState[KEY_DRAFT_Y] = draft?.y
    }

    /** The shape settings kept in the saved state; a value missing or out of range is the default one. */
    private fun savedShape(): ShapeSettings {
        val defaults = ShapeSettings()
        val kind = savedState.get<String>(KEY_SHAPE_KIND)
        return ShapeSettings(
            kind = ShapeKind.entries.firstOrNull { it.name == kind } ?: defaults.kind,
            strokePx = savedState.get<Int>(KEY_SHAPE_STROKE)?.takeIf { it in ToolLimits.strokes } ?: defaults.strokePx,
            filled = savedState.get<Boolean>(KEY_SHAPE_FILLED) ?: defaults.filled,
        )
    }

    /** The text settings kept in the saved state; a value missing or out of range is the default one. */
    private fun savedText(): TextSettings {
        val defaults = TextSettings()
        val font = savedState.get<String>(KEY_TEXT_FONT)
        return TextSettings(
            font = TextFont.entries.firstOrNull { it.name == font } ?: defaults.font,
            sizePt = savedState.get<Int>(KEY_TEXT_SIZE)?.takeIf { it in ToolLimits.textSizes } ?: defaults.sizePt,
            colorIndex = savedState.get<Int>(KEY_TEXT_COLOR)?.takeIf { it in TextPalette.colors.indices }
                ?: defaults.colorIndex,
        )
    }

    /** The text being typed as the saved state keeps it; a new, empty one where nothing is kept. */
    private fun savedDraft(project: Project): TextDraft {
        val fresh = newDraft(project)
        return TextDraft(
            text = savedState.get<String>(KEY_DRAFT_TEXT) ?: fresh.text,
            x = savedState.get<Float>(KEY_DRAFT_X) ?: fresh.x,
            y = savedState.get<Float>(KEY_DRAFT_Y) ?: fresh.y,
        )
    }

    /** A new text, empty, in the middle of the canvas across and a fifth of it down: above where the sheet lies. */
    private fun newDraft(project: Project): TextDraft {
        val size = canvasSize(project.aspectRatio, project.resolution)
        return TextDraft("", size.width / 2f, size.height * DRAFT_TOP_SHARE)
    }

    /**
     * Opens [sheet], or closes the one open when null. The text being typed lives as long as the "Text" sheet: a new
     * one comes with the sheet, and the sheet closing (Back, another tool, another sheet) drops what was not "Done".
     */
    private fun setSheet(sheet: EditorSheet?) {
        val before = state.value as? EditorUiState.Ready ?: return
        if (before.sheet == sheet) return
        // Closed under the finger, a slider does not tell it left: what it showed is kept (plan T-037).
        if (before.sheet == EditorSheet.CAMERA) onCameraEditEnd()
        // The voice being recorded is kept when its sheet closes (plan T-032); the card of the settings goes with it,
        // and so does the panel of effects, a set still loading dropped (plan T-033).
        // The effect packs too: the list of a pack, the invite and a check still running (plan T-034).
        if (before.sheet == EditorSheet.SOUND) {
            onStopRecording()
            effectsJob?.cancel()
            effectsJob = null
            packOfferJob?.cancel()
            packOfferJob = null
            state.update {
                if (it is EditorUiState.Ready) {
                    it.copy(showMicSettings = false, effects = null, openPack = null, packOffer = null)
                } else {
                    it
                }
            }
        }
        val current = state.value as? EditorUiState.Ready ?: return
        savedState[KEY_SHEET] = sheet?.name
        // The invite lives on the "Brush" sheet only; the brush waiting stays, for a reward that comes late.
        savedState.remove<Boolean>(KEY_PRO_INVITE)
        val draft = if (sheet == EditorSheet.TEXT) newDraft(current.project) else null
        keepDraft(draft)
        state.update {
            if (it is EditorUiState.Ready) it.copy(sheet = sheet, proInvite = false, draft = draft) else it
        }
        logger.info(LOG_TAG, "Sheet: ${sheet?.name ?: "closed"}")
    }

    /**
     * The brush kept in the saved state; a value missing or out of range is the default one. A pro brush while the
     * pack is not [proOpen] is "Pencil" again, kept so (spec editor, KB-3, question 6).
     */
    private fun savedBrush(proOpen: Boolean): BrushSettings {
        val defaults = BrushSettings()
        val savedKind = savedState.get<String>(KEY_BRUSH)
        var kind = BrushKind.entries.firstOrNull { it.name == savedKind } ?: defaults.kind
        if (kind.pro && !proOpen) {
            kind = BrushKind.PENCIL
            savedState[KEY_BRUSH] = kind.name
        }
        return BrushSettings(
            kind = kind,
            sizePx = savedState.get<Int>(KEY_SIZE)?.takeIf { it in ToolLimits.sizes } ?: defaults.sizePx,
            opacityPercent = savedState.get<Int>(KEY_OPACITY)?.takeIf { it in ToolLimits.opacities }
                ?: defaults.opacityPercent,
            stabilizerPercent = savedState.get<Int>(KEY_STABILIZER)?.takeIf { it in ToolLimits.percents }
                ?: defaults.stabilizerPercent,
            // Only an opaque color: whatever else is there was not put there by this screen.
            argb = savedState.get<Int>(KEY_COLOR)?.takeIf { it ushr ALPHA_SHIFT == FULL_ALPHA },
        )
    }

    /** The eraser kept in the saved state; a value missing or out of range is the default one. */
    private fun savedEraser(): EraserSettings {
        val defaults = EraserSettings()
        return EraserSettings(
            sizePx = savedState.get<Int>(KEY_ERASER_SIZE)?.takeIf { it in ToolLimits.sizes } ?: defaults.sizePx,
            softnessPercent = savedState.get<Int>(KEY_SOFTNESS)?.takeIf { it in ToolLimits.percents }
                ?: defaults.softnessPercent,
            allLayers = savedState.get<Boolean>(KEY_ERASE_ALL) ?: defaults.allLayers,
        )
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
        if (frame == null || frame.cells.none { it.edited }) return
        // Their PNG will wait in memory to be written: an undo back to empty has to write over it.
        frame.cells.filter { it.edited }.forEach { it.stored = true }
        // A PNG that cannot be made keeps the frame in memory: nothing of it is lost, the next round tries again.
        startPacking(
            frame.frameId,
            onFailure = { keepUnpacked(frame) },
            pack = { repository.packEdited(frame) },
        )
    }

    /** Keeps [frame], left behind with strokes that could not be packed, in memory until a round packs them. */
    private fun keepUnpacked(frame: FrameContent) {
        unpackedFrames[frame.frameId] = frame
        // No cap: the strokes are never dropped. The count tells a crash report how much memory they hold.
        logger.warn(LOG_TAG, "Frames kept unpacked: ${unpackedFrames.size}")
    }

    /**
     * Packs on [workScope] and adds the PNG to [editedCells]; after the packing of [frameId] already running. When a
     * PNG cannot be made, nothing is added and [onFailure] runs.
     */
    private fun startPacking(
        frameId: FrameId,
        onFailure: () -> Unit = {},
        pack: suspend () -> Map<LayerId, ByteArray>,
    ) {
        val before = packJobs[frameId]
        val job = workScope.launch {
            before?.join()
            val packed = try {
                pack()
            } catch (e: IOException) {
                logger.warn(LOG_TAG, "Pack failed: ${e.javaClass.simpleName}")
                onFailure()
                return@launch
            }
            editedCells[frameId] = editedCells[frameId].orEmpty() + packed
        }
        packJobs[frameId] = job
        job.invokeOnCompletion { packJobs.remove(frameId, job) }
    }

    /** A stroke changed the open frame: the status line says so, and the timer starts unless it runs already. */
    private fun markUnsaved() {
        state.update {
            if (it is EditorUiState.Ready && it.saveStatus == SaveStatus.SAVED) {
                it.copy(saveStatus = SaveStatus.UNSAVED)
            } else {
                it
            }
        }
        armTimer()
    }

    private fun armTimer() {
        if (projectGone || timerJob?.isActive == true) return
        timerJob = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MILLIS)
            timerJob = null
            requestSave(SaveTrigger.TIMER)
        }
    }

    /**
     * The only way to a write. While a round runs, no second one starts: the running one runs once more, with the
     * strongest trigger asked for meanwhile, and its job is returned, so whoever joins it waits for that last round.
     */
    private fun requestSave(trigger: SaveTrigger): Job {
        saveJob?.takeIf { it.isActive }?.let { running ->
            pendingTrigger = maxOf(pendingTrigger ?: trigger, trigger)
            return running
        }
        val job = workScope.launch {
            var next: SaveTrigger? = trigger
            while (next != null) {
                saveRound(next)
                next = pendingTrigger
                pendingTrigger = null
            }
        }
        saveJob = job
        return job
    }

    /**
     * One round: takes the strokes of the open frame, waits for every packing, writes every cell not saved yet, then
     * the thumbnail when leaving or going to the background. On the main thread between suspensions.
     */
    private suspend fun saveRound(trigger: SaveTrigger) {
        timerJob?.cancel()
        timerJob = null
        // A duplicate or a copy reading cells ends first (plan T-030): its copies are in this round, Back and Export
        // wait for them, and no cell is taken for saving while it reads the marks of the open frame.
        framesJob?.takeIf { it.isActive }?.join()
        val current = state.value as? EditorUiState.Ready ?: return
        if (projectGone) return
        // The frames left behind whose packing failed are packed again; one that fails again comes back.
        val retried = unpackedFrames.values.toList()
        unpackedFrames.clear()
        retried.forEach { keepStrokes(it) }
        var copyFailed = false
        current.frame?.let { frame ->
            val images = frame.takeEdited()
            // A cell that could not be copied (no memory) is still marked: the round failed, the timer tries again.
            copyFailed = frame.cells.any { it.edited && it.bitmap != null }
            if (images.isNotEmpty()) {
                // A PNG that cannot be made leaves its cell marked again, so the next round tries it again.
                val marked = images.keys
                startPacking(
                    frame.frameId,
                    onFailure = {
                        packFailed = true
                        frame.cells.filter { it.layerId in marked }.forEach { it.edited = true }
                        // Left meanwhile, the frame had no mark then, so leaving it kept nothing: it is kept now.
                        if ((state.value as? EditorUiState.Ready)?.frame !== frame) keepUnpacked(frame)
                    },
                    pack = { repository.pack(images) },
                )
            }
        }
        packJobs.values.toList().joinAll()
        val notPacked = packFailed || unpackedFrames.isNotEmpty()
        packFailed = false
        val cells = editedCells.toMap()
        // The frames as they are with these cells, taken with them: a copy pasted while the cells are written has its
        // cells in the next round, so it goes into `project.json` with that round, not this one (plan T-030).
        val framesTaken = if (framesStale) (state.value as? EditorUiState.Ready)?.project?.frames else null
        val outcome = if (cells.isEmpty()) null else repository.saveCells(current.project.id, cells)
        if (outcome != null) onSaveOutcome(outcome, cells, trigger)
        // The layers go after the cells: each write of the cells rewrites `project.json` from the copy on the disk.
        val cellsOk = outcome == null || outcome == SaveOutcome.SAVED
        val layersOutcome = saveLayersOf(current.project.id, trigger, cellsFailed = !cellsOk)
        val layersWritten = layersOutcome == null || layersOutcome == SaveOutcome.SAVED
        // The frames after the layers (plan T-030); only once their cells are written, so `project.json` never names
        // a copy whose cells are not on the disk, even when the app stops right after.
        val framesOutcome = if (cellsOk) {
            saveFramesOf(current.project.id, framesTaken, trigger, roundFailed = !layersWritten)
        } else {
            null
        }
        val framesWritten = framesOutcome == null || framesOutcome == SaveOutcome.SAVED
        // The onion skin settings last (plan T-029), the same way as the layers.
        val onionOutcome = saveOnionOf(
            current.project.id,
            trigger,
            roundFailed = !cellsOk || !layersWritten || !framesWritten,
        )
        val onionOk = onionOutcome == null || onionOutcome == SaveOutcome.SAVED
        // The frame rate after them (plan T-031), the same way.
        val settingsFailed = !cellsOk || !layersWritten || !framesWritten || !onionOk
        val rateOutcome = saveFrameRateOf(current.project.id, trigger, roundFailed = settingsFailed)
        val rateOk = rateOutcome == null || rateOutcome == SaveOutcome.SAVED
        // The opacity and the switch of the reference layer (plan T-036), the same way.
        val referenceOutcome = saveReferenceOf(current.project.id, trigger, roundFailed = settingsFailed || !rateOk)
        val referenceOk = referenceOutcome == null || referenceOutcome == SaveOutcome.SAVED
        // "Camera on" (plan T-037), the same way; its keys went with the frames.
        val cameraOutcome = saveCameraOf(
            current.project.id,
            trigger,
            roundFailed = settingsFailed || !rateOk || !referenceOk,
        )
        val cameraOk = cameraOutcome == null || cameraOutcome == SaveOutcome.SAVED
        val settingsOk = layersWritten && framesWritten && onionOk && rateOk && referenceOk && cameraOk
        // The step of a lesson (plan T-039), the same way.
        val lessonOk = saveLessonOf(current.project, trigger, roundFailed = !cellsOk || !settingsOk)
        val layersOk = settingsOk && lessonOk
        // Strokes left out of the write are a failed save too, unless the write already failed (plan T-061).
        if ((copyFailed || notPacked) && cellsOk && layersOk) {
            onFailed(SaveOutcome.FAILED, if (copyFailed) "NO_MEMORY" else "NOT_PACKED", trigger)
        } else if (outcome == null && layersOk && !projectGone) {
            // Nothing was waiting to be written, and nothing failed: no failure is left (an undo may have taken back
            // the only strokes that could not be saved). Back and Export work again, the status says saved.
            lastSaveFailed = false
            failureReported = false
            leaveUnsavedArmed = false
        }
        updateSaveStatus()
        if (thumbnailStale && !lastSaveFailed && !projectGone && trigger.drawsThumbnail) {
            thumbnailStale = false
            repository.updateThumbnail(current.project.id)
        }
    }

    /**
     * Writes the layers of the project when they changed since their latest write; null when nothing was written. A
     * failure leaves them to write again, as a cell, and fails the round.
     */
    private suspend fun saveLayersOf(id: ProjectId, trigger: SaveTrigger, cellsFailed: Boolean): SaveOutcome? {
        if (!layersStale || projectGone) return null
        layersStale = false
        val project = (state.value as? EditorUiState.Ready)?.project ?: return null
        val outcome = repository.saveLayers(id, project.layers, project.extraLayersUnlocked)
        when (outcome) {
            SaveOutcome.SAVED -> {
                thumbnailStale = true
                logger.info(LOG_TAG, "Save: layers ok trigger=${trigger.name}")
            }
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> {
                layersStale = true
                if (cellsFailed) {
                    // The round failed already and said so: one message a round.
                    logger.warn(LOG_TAG, "Save: LAYERS_${outcome.name} trigger=${trigger.name}")
                } else {
                    onFailed(outcome, "LAYERS_${outcome.name}", trigger)
                }
            }
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
        return outcome
    }

    /**
     * Writes [frames], the frames taken with the cells of the round, when they changed since their latest write; null
     * when nothing was written (plan T-030). Frames changed again meanwhile stay to write in the next round. A failure
     * leaves them to write again and fails the round, said once when [roundFailed] already was.
     */
    private suspend fun saveFramesOf(
        id: ProjectId,
        frames: List<Frame>?,
        trigger: SaveTrigger,
        roundFailed: Boolean,
    ): SaveOutcome? {
        if (frames == null || projectGone) return null
        framesStale = false
        val outcome = repository.saveFrames(id, frames)
        when (outcome) {
            SaveOutcome.SAVED -> {
                // The first frame may be another one: the thumbnail is drawn again.
                thumbnailStale = true
                if ((state.value as? EditorUiState.Ready)?.project?.frames != frames) framesStale = true
                logger.info(LOG_TAG, "Save: frames ok trigger=${trigger.name}")
            }
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> {
                framesStale = true
                if (roundFailed) {
                    logger.warn(LOG_TAG, "Save: FRAMES_${outcome.name} trigger=${trigger.name}")
                } else {
                    onFailed(outcome, "FRAMES_${outcome.name}", trigger)
                }
            }
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
        return outcome
    }

    /**
     * Writes the onion skin settings when they changed since their latest write; null when nothing was written. A
     * failure leaves them to write again and fails the round, said once when [roundFailed] already was (plan T-029).
     */
    private suspend fun saveOnionOf(id: ProjectId, trigger: SaveTrigger, roundFailed: Boolean): SaveOutcome? {
        if (!onionStale || projectGone) return null
        onionStale = false
        val settings = (state.value as? EditorUiState.Ready)?.project?.onionSkin ?: return null
        val outcome = repository.saveOnionSkin(id, settings)
        when (outcome) {
            SaveOutcome.SAVED -> logger.info(LOG_TAG, "Save: onion ok trigger=${trigger.name}")
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> {
                onionStale = true
                if (roundFailed) {
                    logger.warn(LOG_TAG, "Save: ONION_${outcome.name} trigger=${trigger.name}")
                } else {
                    onFailed(outcome, "ONION_${outcome.name}", trigger)
                }
            }
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
        return outcome
    }

    /**
     * Writes the frame rate when it changed since its latest write; null when nothing was written. A failure leaves
     * it to write again and fails the round, said once when [roundFailed] already was (plan T-031).
     */
    private suspend fun saveFrameRateOf(id: ProjectId, trigger: SaveTrigger, roundFailed: Boolean): SaveOutcome? {
        if (!frameRateStale || projectGone) return null
        frameRateStale = false
        val rate = (state.value as? EditorUiState.Ready)?.project?.frameRate ?: return null
        val outcome = repository.saveFrameRate(id, rate)
        when (outcome) {
            SaveOutcome.SAVED -> logger.info(LOG_TAG, "Save: frame rate ok trigger=${trigger.name}")
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> {
                frameRateStale = true
                if (roundFailed) {
                    logger.warn(LOG_TAG, "Save: FRAME_RATE_${outcome.name} trigger=${trigger.name}")
                } else {
                    onFailed(outcome, "FRAME_RATE_${outcome.name}", trigger)
                }
            }
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
        return outcome
    }

    /** Writes the opacity and the switch of the reference layer, as [saveFrameRateOf] the frame rate (plan T-036). */
    private suspend fun saveReferenceOf(id: ProjectId, trigger: SaveTrigger, roundFailed: Boolean): SaveOutcome? {
        if (!referenceStale || projectGone) return null
        referenceStale = false
        val reference = (state.value as? EditorUiState.Ready)?.project?.reference ?: return null
        val outcome = repository.saveReference(id, reference)
        when (outcome) {
            SaveOutcome.SAVED -> logger.info(LOG_TAG, "Save: reference ok trigger=${trigger.name}")
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> {
                referenceStale = true
                if (roundFailed) {
                    logger.warn(LOG_TAG, "Save: REFERENCE_${outcome.name} trigger=${trigger.name}")
                } else {
                    onFailed(outcome, "REFERENCE_${outcome.name}", trigger)
                }
            }
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
        return outcome
    }

    /** Writes "Camera on", as [saveFrameRateOf] the frame rate; the thumbnail may look different then (plan T-037). */
    private suspend fun saveCameraOf(id: ProjectId, trigger: SaveTrigger, roundFailed: Boolean): SaveOutcome? {
        if (!cameraStale || projectGone) return null
        cameraStale = false
        val camera = (state.value as? EditorUiState.Ready)?.project?.camera ?: return null
        val outcome = repository.saveCamera(id, camera)
        when (outcome) {
            SaveOutcome.SAVED -> {
                thumbnailStale = true
                logger.info(LOG_TAG, "Save: camera ok trigger=${trigger.name}")
            }
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> {
                cameraStale = true
                if (roundFailed) {
                    logger.warn(LOG_TAG, "Save: CAMERA_${outcome.name} trigger=${trigger.name}")
                } else {
                    onFailed(outcome, "CAMERA_${outcome.name}", trigger)
                }
            }
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
        return outcome
    }

    /**
     * Writes the step of a lesson into the progress when that failed before, after the write still running, then into
     * `project.json`, as [saveCameraOf]. True when nothing is left to write.
     */
    private suspend fun saveLessonOf(project: Project, trigger: SaveTrigger, roundFailed: Boolean): Boolean {
        val kind = project.kind as? ProjectKind.Lesson ?: return true
        if (projectGone) return true
        lessonWriteJob?.join()
        val kept = writeLessonStep(kind.lessonId)
        val outcome = if (lessonStepStale) {
            lessonStepStale = false
            repository.saveLessonStep(project.id, lessonStep)
        } else {
            SaveOutcome.SAVED
        }
        if (outcome == SaveOutcome.GONE) {
            projectGone = true
            logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
            effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            return false
        }
        if (outcome != SaveOutcome.SAVED) lessonStepStale = true
        if (kept && outcome == SaveOutcome.SAVED) return true
        val failure = if (outcome == SaveOutcome.SAVED) SaveOutcome.FAILED else outcome
        if (roundFailed) {
            logger.warn(LOG_TAG, "Save: LESSON_${failure.name} trigger=${trigger.name}")
        } else {
            onFailed(failure, "LESSON_${failure.name}", trigger)
        }
        return false
    }

    private fun onSaveOutcome(
        outcome: SaveOutcome,
        cells: Map<FrameId, Map<LayerId, ByteArray>>,
        trigger: SaveTrigger,
    ) {
        when (outcome) {
            SaveOutcome.SAVED -> {
                // Only the PNG written leave: a cell packed again meanwhile holds newer strokes.
                cells.forEach { (frameId, written) ->
                    val left = editedCells[frameId].orEmpty().filter { (layerId, bytes) -> written[layerId] !== bytes }
                    if (left.isEmpty()) editedCells.remove(frameId) else editedCells[frameId] = left
                }
                lastSaveFailed = false
                failureReported = false
                leaveUnsavedArmed = false
                thumbnailStale = true
                logger.info(LOG_TAG, "Save: ok cells=${cells.values.sumOf { it.size }} trigger=${trigger.name}")
            }
            SaveOutcome.NO_SPACE, SaveOutcome.FAILED -> onFailed(outcome, outcome.name, trigger)
            SaveOutcome.GONE -> {
                projectGone = true
                logger.warn(LOG_TAG, "Save: GONE trigger=${trigger.name}")
                effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
            }
        }
    }

    /**
     * A failed round: [reason] is the outcome, or `NO_MEMORY` (a cell not copied) or `NOT_PACKED` (a PNG not made),
     * reported as [SaveOutcome.FAILED] (plan T-061). The status says so, the user is told as [trigger] asks, and the
     * timer tries again.
     */
    private fun onFailed(outcome: SaveOutcome, reason: String, trigger: SaveTrigger) {
        lastSaveFailed = true
        logger.warn(LOG_TAG, "Save: $reason trigger=${trigger.name}")
        if (trigger.reportsEveryFailure || !failureReported) {
            failureReported = true
            effectChannel.trySend(EditorEffect.SaveFailed(outcome, leaving = trigger == SaveTrigger.BACK))
        }
        armTimer()
    }

    private fun updateSaveStatus() {
        val frame = (state.value as? EditorUiState.Ready)?.frame
        val inMemory = editedCells.isNotEmpty() || packJobs.isNotEmpty() || unpackedFrames.isNotEmpty()
        val settingsStale = layersStale ||
            onionStale ||
            framesStale ||
            frameRateStale ||
            referenceStale ||
            cameraStale ||
            lessonStepPending ||
            lessonStepStale
        val unsaved = inMemory || settingsStale || frame?.cells?.any { it.edited } == true
        val status = when {
            projectGone || lastSaveFailed -> SaveStatus.FAILED
            unsaved -> SaveStatus.UNSAVED
            else -> SaveStatus.SAVED
        }
        state.update { if (it is EditorUiState.Ready) it.copy(saveStatus = status) else it }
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
        val id = project.frames[index].id
        frameJob = viewModelScope.launch {
            val frame = try {
                // Only the strokes of the frame about to open are waited for: waiting for another frame's would keep
                // this one closed, and what the user draws meanwhile would be lost.
                packJobs[id]?.join()
                // Strokes that could not be packed are only in the frame kept in memory: it is shown again as it is.
                unpackedFrames[id] ?: repository.loadFrame(project, index, editedCells[id].orEmpty())
            } catch (e: IOException) {
                ensureActive()
                // The exception is not logged: its message may hold a path with the id of the project.
                logger.warn(LOG_TAG, "Frame not drawn: ${e.javaClass.simpleName}")
                effectChannel.trySend(EditorEffect.FrameFailed)
                return@launch
            }
            // A read that could not be stopped may still come back after another frame was chosen.
            ensureActive()
            // Open again, the frame is packed when it is left or saved, as any open frame; its strokes are still not
            // saved, so the timer has to run even when the round that failed is over.
            if (unpackedFrames[frame.frameId] === frame) {
                unpackedFrames.remove(frame.frameId)
                armTimer()
            }
            val current = state.value as? EditorUiState.Ready
            // By its id: frames added or taken out meanwhile move it to another index (plan T-030).
            if (current != null && current.project.frames.getOrNull(current.frameIndex)?.id == id) {
                // The layers of now, not of when the read began: one may have been added, moved or hidden since.
                frame.arrange(current.project.layers)
                state.value = current.copy(frame = frame)
            }
        }
    }

    /** Why a round runs, weakest first: a round asked for twice runs with the stronger one. */
    private enum class SaveTrigger(val drawsThumbnail: Boolean, val reportsEveryFailure: Boolean) {
        TIMER(drawsThumbnail = false, reportsEveryFailure = false),
        BACKGROUND(drawsThumbnail = true, reportsEveryFailure = false),
        EXPORT(drawsThumbnail = false, reportsEveryFailure = true),
        BACK(drawsThumbnail = true, reportsEveryFailure = true),
    }

    internal companion object {
        const val LOG_TAG = "Editor"

        /**
         * From the first stroke not saved yet to the start of its write: 25 seconds, so that packing and writing end
         * within the 30 seconds of work the spec allows to lose (spec editor, KB-16; plan T-020, question 4).
         */
        const val AUTOSAVE_DELAY_MILLIS = 25_000L

        /** How many steps can be undone in one opening of a project; step 51 pushes the oldest out (KB-11). */
        const val MAX_UNDO_STEPS = 50

        /** The analytics event written when the drawing screen opens a project (spec editor, section 6). */
        const val EVENT_PROJECT_OPEN = "project_open"
        const val PARAM_FRAME_COUNT = "frame_count"
        const val PARAM_LAYER_COUNT = "layer_count"

        /** Written at each tap on play that starts the animation (spec editor, section 6), with frame_count. */
        const val EVENT_PLAYBACK_START = "playback_start"
        const val PARAM_FPS = "fps"

        /** Whether "Loop" is on; on until the user turns it off (plan T-035, question 2). */
        const val KEY_LOOP = "loop"
        const val KEY_LESSON_TOUCHED = "lesson_touched"

        /** A tap on "Next step" this soon after the latest step does nothing (plan T-039). */
        const val LESSON_TAP_GUARD_MILLIS = 500L

        /** The name of the field of `EditorDestination`, as navigation writes it into the saved state. */
        const val KEY_PROJECT_ID = "projectId"
        const val KEY_OPENED = "opened"
        const val KEY_FRAME = "frame"
        const val KEY_TOOL = "tool"
        const val KEY_LAYER = "layer"
        const val KEY_BRUSH = "brush"
        const val KEY_SIZE = "size"
        const val KEY_OPACITY = "opacity"
        const val KEY_STABILIZER = "stabilizer"
        const val KEY_SHEET = "sheet"
        const val KEY_COLOR = "color"
        const val KEY_ERASER_SIZE = "eraserSize"
        const val KEY_SOFTNESS = "softness"
        const val KEY_ERASE_ALL = "eraseAll"
        const val KEY_GAPS = "fillGaps"
        const val KEY_TOLERANCE = "tolerance"
        const val KEY_UNDER_LINES = "underLines"
        const val KEY_SHAPE_KIND = "shapeKind"
        const val KEY_SHAPE_STROKE = "shapeStroke"
        const val KEY_SHAPE_FILLED = "shapeFilled"
        const val KEY_TEXT_FONT = "textFont"
        const val KEY_TEXT_SIZE = "textSize"
        const val KEY_TEXT_COLOR = "textColor"
        const val KEY_DRAFT_TEXT = "draftText"
        const val KEY_DRAFT_X = "draftX"
        const val KEY_DRAFT_Y = "draftY"
        const val KEY_RULER_ON = "rulerOn"
        const val KEY_RULER_X = "rulerX"
        const val KEY_RULER_Y = "rulerY"
        const val KEY_RULER_ANGLE = "rulerAngle"
        const val KEY_TOUR = "tour"
        const val KEY_TOUR_ENDED = "tourEnded"
        const val KEY_SYMMETRY_ON = "symmetryOn"

        /** The names of the steps of a shape and of a text, for the logs. */
        const val LABEL_SHAPE = "shape"
        const val LABEL_TEXT = "text"

        /** The names of the steps of the selection; a drag is `select_move`, `select_resize` or `select_rotate`. */
        const val LABEL_SELECT_FLIP = "select_flip"
        const val LABEL_SELECT_COPY = "select_copy"
        const val LABEL_SELECT_DELETE = "select_delete"

        /** The names of the steps of the timeline (plan T-030). */
        const val LABEL_FRAMES_ADD = "frames_add"
        const val LABEL_FRAMES_DUPLICATE = "frames_duplicate"
        const val LABEL_FRAMES_PASTE = "frames_paste"
        const val LABEL_FRAMES_DELETE = "frames_delete"
        const val LABEL_FRAMES_HOLD = "frames_hold"
        const val LABEL_CAMERA = "camera"

        /** A new text starts this share of the canvas's height from its top, above the "Text" sheet. */
        const val DRAFT_TOP_SHARE = 0.2f

        /** The most characters a text may have (plan T-025, question 5). */
        const val MAX_TEXT_CHARS = 200

        private const val OPAQUE = 0xFF000000.toInt()
        private const val ALPHA_SHIFT = 24
        private const val FULL_ALPHA = 0xFF

        const val STOP_TIMEOUT_MILLIS = 5_000L

        /** How often the clock of a recording moves (plan T-032). */
        const val RECORDING_TICK_MILLIS = 250L

        /** The file of a recorded voice: MPEG-4 with AAC. */
        const val VOICE_EXTENSION = "m4a"

        /** How long one rewarded ad opens the pro brushes (spec editor, KB-3). */
        const val PRO_UNLOCK_MILLIS = 24 * 60 * 60 * 1000L

        /** Written when an ad was watched and opened the pro brushes (spec editor, section 6). */
        const val EVENT_BRUSH_PACK_UNLOCK_REWARDED = "brush_pack_unlock_rewarded"

        /** Written when an ad was watched and opened layers 6 to 10 of a project (spec editor, section 6). */
        const val EVENT_LAYER_UNLOCK_REWARDED = "layer_unlock_rewarded"

        /** Written when an ad was watched and opened the effect packs (spec editor, section 6; plan T-034). */
        const val EVENT_SOUND_PACK_UNLOCK_REWARDED = "sound_pack_unlock_rewarded"
        const val KEY_PRO_PENDING = "proPending"
        const val KEY_PRO_INVITE = "proInvite"

        /** Whether a pack opened at [unlockedAt] is open at [now]: from that moment, for 24 hours. */
        internal fun proBrushesOpen(unlockedAt: Long?, now: Long): Boolean =
            unlockedAt != null && now - unlockedAt in 0 until PRO_UNLOCK_MILLIS

        /**
         * The time the pack counts from: the reward of this opening ([session]) when there was one, as it is always the
         * latest, also when the wall clock went back before the time [kept] on the device; that time otherwise. Only
         * this view model writes the time of the pack.
         */
        private fun proMark(kept: Long?, session: Long?): Long? = session ?: kept
    }
}

/** A frame "Copy frames" took, with the PNG of its cells by layer (plan T-030). */
private class CopiedFrame(val frame: Frame, val cells: Map<LayerId, ByteArray>)

/** True when memory was too short to keep what the step covered, on its one layer or on any of all the layers. */
private fun EditorStep.patchLost(): Boolean = when (this) {
    is StrokeStep -> before.lost
    is EraseAllStep -> steps.any { it.before.lost }
    is FillStep -> before.lost
    is PatchStep -> before.lost || after.lost
    is GroupStep -> steps.any { it.patchLost() }
    else -> false
}
