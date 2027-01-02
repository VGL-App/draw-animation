package com.vgl.draw.animation.feature.lessons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.BackgroundPalette
import com.vgl.draw.animation.feature.lessons.data.LessonOpener
import com.vgl.draw.animation.feature.lessons.data.LessonResults
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val TAG = "Lessons"

// The names of the fields of LessonDoneDestination.
private const val KEY_LESSON_ID = "lessonId"
private const val KEY_PROJECT_ID = "projectId"

/** The list is on the device: the lesson was opened from it. After this long, the screen does without. */
private const val LIBRARY_TIMEOUT_MILLIS = 2_000L

/** How long a frame can be held, in frame units, as `:feature:export` counts it. */
private val HoldRange = 1..4

/**
 * The "Lesson complete" screen (spec lessons, KB-5 to KB-7; plan T-053). It marks the lesson done as it opens, also
 * when the user closes it at once, and logs `lesson_complete` only for the call that did mark it: built again after a
 * rotation or after the system stopped the app, it logs nothing more. A lesson that could not be saved stays in
 * progress at its last step until [onSaveRetry] or the next "Finish".
 *
 * "Next lesson" opens the lesson after this one through [LessonOpening], as a card of the Lessons screen does. The
 * lesson list is read once and kept while the screen is open, so the next lesson never changes under the finger.
 * Logs never hold a title or an id (ADR-0019).
 */
@HiltViewModel
class LessonDoneViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repository: LessonsRepository,
    private val results: LessonResults,
    opener: LessonOpener,
    featureFlags: FeatureFlags,
    private val analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    private val lessonId: String = checkNotNull(savedState.get<String>(KEY_LESSON_ID)) { "No lesson to show" }

    /**
     * The project made in the lesson, to export. Always the one of the destination: the one kept with the lessons done
     * may be deleted (plan T-052).
     */
    val projectId: ProjectId? = savedState.get<String>(KEY_PROJECT_ID)?.let(ProjectId::parseOrNull)

    /** Null until they were read. */
    private val library = MutableStateFlow<Loaded<LessonLibraryState.Ready>?>(null)
    private val project = MutableStateFlow<Loaded<Project>?>(null)
    private val preview = MutableStateFlow<ImageBitmap?>(null)

    private val notSaved = MutableStateFlow(false)
    private var marking = false

    private val lessonOpening =
        LessonOpening(savedState, opener, featureFlags, analytics, logger, viewModelScope)

    /** The dialog of the next lesson being opened; null without one. */
    val opening: StateFlow<LessonOpeningUi?> = lessonOpening.opening

    /** The next lesson, ready to show in the drawing screen; the screen calls [onLessonOpened] once it did. */
    val ready: StateFlow<LessonToOpen?> = lessonOpening.ready

    /** "Next lesson" was tapped while the drawing screen is off (spec lessons, KB-10). */
    val comingSoon: Flow<Unit> = lessonOpening.comingSoon

    val uiState: StateFlow<LessonDoneUiState> = combine(
        library,
        combine(project, preview) { project, preview -> project to preview },
        // Does not wait for it: only the claim that every lesson is done needs it.
        repository.progress.onStart { emit(LessonProgress()) },
        featureFlags.enabled(FeatureFlag.EXPORT),
        notSaved,
    ) { library, (project, preview), progress, exportOn, notSaved ->
        if (library == null || project == null) {
            LessonDoneUiState.Loading
        } else {
            ready(library.value, project.value, preview, progress, exportOn, notSaved)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LessonDoneUiState.Loading)

    init {
        viewModelScope.launch {
            // Goes on after the screen is closed: the event needs the lesson's group.
            withContext(NonCancellable) { library.value = Loaded(loadLibrary()) }
        }
        markDone()
        viewModelScope.launch { loadProject() }
    }

    /** "Next lesson". Does nothing while it is opening already, and without a next lesson. */
    fun onNext() {
        val list = library.value?.value ?: return
        val next = list.index.next(lessonId) ?: return
        lessonOpening.open(list.version, list.index, next.id)
    }

    /** "Try again" on the error dialog of the next lesson. */
    fun onOpenRetry() {
        val list = library.value?.value ?: return
        lessonOpening.retry(list.version, list.index)
    }

    /** "Start over" on the dialog of a broken drawing: the next lesson was in progress. */
    fun onOpenStartOver() {
        val list = library.value?.value ?: return
        lessonOpening.startOver(list.version, list.index)
    }

    /** Back or "Cancel" on the dialog. Does nothing once the lesson is ready. */
    fun onOpenCancel() = lessonOpening.cancel()

    /** The drawing screen took over. Only the first call for a lesson has an effect. */
    fun onLessonOpened() = lessonOpening.onOpened()

    /** The user left the screen meanwhile. */
    fun onLessonNotOpened() = lessonOpening.onNotOpened()

    /** "Try again" on the message that the progress was not saved. Does nothing while it is being saved. */
    fun onSaveRetry() {
        if (notSaved.value) markDone()
    }

    private fun markDone() {
        if (marking) return
        marking = true
        viewModelScope.launch {
            withContext(NonCancellable) {
                try {
                    val durationMillis = results.complete(lessonId)
                    notSaved.value = false
                    logger.info(TAG, if (durationMillis == null) "done: already marked" else "done: marked")
                    if (durationMillis != null) logComplete(durationMillis)
                } catch (e: IOException) {
                    logger.warn(TAG, "done: not saved ${e::class.java.simpleName}")
                    notSaved.value = true
                } finally {
                    marking = false
                }
            }
        }
    }

    private suspend fun logComplete(durationMillis: Long) {
        val list = library.filterNotNull().first().value
        analytics.log(
            AnalyticsEvent(
                EVENT_LESSON_COMPLETE,
                mapOf(
                    LessonsViewModel.PARAM_LESSON_ID to lessonId,
                    LessonsViewModel.PARAM_GROUP to (list?.index?.entry(lessonId)?.groupId ?: GROUP_UNKNOWN),
                    PARAM_DURATION_MS to durationMillis.toString(),
                ),
            ),
        )
    }

    private suspend fun loadLibrary(): LessonLibraryState.Ready? {
        val state = withTimeoutOrNull(LIBRARY_TIMEOUT_MILLIS) {
            repository.library().firstOrNull { it != LessonLibraryState.Loading }
        }
        return state as? LessonLibraryState.Ready
    }

    private suspend fun loadProject() {
        val read = projectId?.let { results.project(it) }?.takeIf { it.frames.isNotEmpty() }
        if (read == null) logger.warn(TAG, "done: project not read")
        project.value = Loaded(read)
        if (read == null) return
        val image = results.preview(read)
        if (image == null) logger.warn(TAG, "done: preview not read")
        preview.value = image
    }

    private fun ready(
        library: LessonLibraryState.Ready?,
        project: Project?,
        preview: ImageBitmap?,
        progress: LessonProgress,
        exportOn: Boolean,
        notSaved: Boolean,
    ): LessonDoneUiState.Ready {
        val index = library?.index
        val entry = index?.entry(lessonId)
        return LessonDoneUiState.Ready(
            number = index?.libraryNumber(lessonId),
            name = entry?.title ?: project?.name,
            animation = project?.toUi(preview),
            next = index?.next(lessonId)?.title,
            allDone = entry != null && index.lessons.all { it.id in progress.completed },
            canExport = exportOn && project != null,
            notSaved = notSaved,
        )
    }

    private fun Project.toUi(preview: ImageBitmap?): AnimationUi {
        val canvas = canvasSize(aspectRatio, resolution)
        return AnimationUi(
            preview = preview,
            frameCount = frames.size,
            seconds = frames.sumOf { it.hold.coerceIn(HoldRange) }.toDouble() / frameRate.fps,
            aspectRatio = canvas.width.toFloat() / canvas.height,
            background = when (val background = background) {
                is Background.Solid -> Color(BackgroundPalette.Default.colorOf(background.color))
                // Under a photo, which the picture then covers.
                is Background.Photo -> Color(ProjectBackgroundColors.WHITE)
            },
        )
    }

    /** What was read; [value] is null when there was nothing to read. */
    private class Loaded<T : Any>(val value: T?)

    internal companion object {
        /** The analytics event written once each time a lesson is done (spec lessons, section 6). */
        const val EVENT_LESSON_COMPLETE = "lesson_complete"
        const val PARAM_DURATION_MS = "duration_ms"

        /** The group of a lesson that the list does not have, or without a list. */
        const val GROUP_UNKNOWN = "unknown"
    }
}
