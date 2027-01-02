package com.vgl.draw.animation.feature.lessons

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.feature.lessons.data.LessonOpener
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val TAG = "Lessons"
private const val KEY_GROUP = "group"

/**
 * The Lessons screen (spec lessons, KB-1, KB-2; plan T-050): the lesson list of `:core:lessons` by group, with the
 * progress of each lesson, the group chosen with the filter buttons and the card images. The group is kept in the
 * saved state, so it comes back after the system stops the app. The lessons flag is watched by the app shell, which owns
 * every way to this screen (KB-10).
 *
 * A tapped card opens its lesson (KB-3 to KB-5; plan T-052), one at a time, through [LessonOpening]: [opening] is
 * the dialog, and [ready] the lesson to show once its project is on the device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LessonsViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: LessonsRepository,
    opener: LessonOpener,
    featureFlags: FeatureFlags,
    analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    /** How many times "Try again" started a load. */
    private val attempt = MutableStateFlow(0)

    /** True from a "Try again" until its load reports its first state, so a second tap starts no second load. */
    private var retryPending = false

    // Started once and never stopped: coming back to the screen does not load the list again.
    private val library: StateFlow<LessonLibraryState?> = attempt
        .flatMapLatest { n ->
            repository.library()
                // The first load shows the list kept on the device without a loading state; a retry has none to show.
                .onStart { if (n > 0) emit(LessonLibraryState.Loading) }
                .onEach { retryPending = false }
        }
        .onEach { state -> logger.info(TAG, "library: ${describe(state)}") }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val selectedGroup: StateFlow<String?> = savedState.getStateFlow(KEY_GROUP, null)

    val uiState: StateFlow<LessonsUiState> = combine(library, repository.progress, selectedGroup) {
            state,
            progress,
            group,
        ->
        when (state) {
            null -> LessonsUiState.Starting
            LessonLibraryState.Loading -> LessonsUiState.Loading
            is LessonLibraryState.Unavailable -> LessonsUiState.Error
            is LessonLibraryState.Ready -> ready(state, progress, group)
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, LessonsUiState.Starting)

    private val loaded = MutableStateFlow<Map<String, ImageBitmap>>(emptyMap())

    /** The card images loaded so far, by [LessonCardUi.thumbnailKey]. */
    val thumbnails: StateFlow<Map<String, ImageBitmap>> = loaded.asStateFlow()

    /** Keys of the images being loaded. */
    private val loading = mutableSetOf<String>()

    private val lessonOpening =
        LessonOpening(savedState, opener, featureFlags, analytics, logger, viewModelScope)

    /** The dialog of the lesson being opened; null without one. Stays until [onLessonOpened]. */
    val opening: StateFlow<LessonOpeningUi?> = lessonOpening.opening

    /** The lesson to show in the drawing screen; the screen calls [onLessonOpened] once it did. */
    val ready: StateFlow<LessonToOpen?> = lessonOpening.ready

    val effects: Flow<LessonsEffect> = lessonOpening.comingSoon.map { LessonsEffect.ComingSoon }

    /** Opens a lesson. Does nothing while another one is opening, waits to show, or has its error on screen. */
    fun onLessonClick(lessonId: String) {
        val state = library.value as? LessonLibraryState.Ready ?: return
        lessonOpening.open(state.version, state.index, lessonId)
    }

    /** "Try again" on the error dialog, which stays when a newer list no longer has the lesson. */
    fun onOpenRetry() {
        val state = library.value as? LessonLibraryState.Ready ?: return
        lessonOpening.retry(state.version, state.index)
    }

    /** "Start over" on the dialog of a broken drawing. */
    fun onOpenStartOver() {
        val state = library.value as? LessonLibraryState.Ready ?: return
        lessonOpening.startOver(state.version, state.index)
    }

    /** Back or "Cancel" on the dialog. Does nothing once the lesson is ready. */
    fun onOpenCancel() = lessonOpening.cancel()

    /** The drawing screen took over. Only the first call for a lesson has an effect. */
    fun onLessonOpened() = lessonOpening.onOpened()

    /** The user left the screen meanwhile: the lesson stays in progress for the next tap, and nothing is logged. */
    fun onLessonNotOpened() = lessonOpening.onNotOpened()

    /** [groupId] null is "All". */
    fun onSelectGroup(groupId: String?) {
        savedState[KEY_GROUP] = groupId
    }

    /** "Try again" on the error state. Does nothing in any other state, and nothing while a retry is starting. */
    fun onRetry() {
        if (retryPending || library.value !is LessonLibraryState.Unavailable) return
        retryPending = true
        logger.info(TAG, "retry ${attempt.value + 1}")
        attempt.update { it + 1 }
    }

    /**
     * Called when [card] shows. Each image is loaded once and kept; one that failed is not kept, so it is tried again
     * the next time its card shows.
     */
    fun onThumbnailNeeded(card: LessonCardUi) {
        val key = card.thumbnailKey
        if (key in loaded.value || key in loading) return
        val state = library.value as? LessonLibraryState.Ready ?: return
        // A card of a list that was replaced meanwhile: the new list's cards ask with their own keys.
        if (key != thumbnailKey(state.version, card.lessonId)) return
        val entry = state.index.entry(card.lessonId) ?: return
        loading += key
        viewModelScope.launch {
            try {
                val image = repository.thumbnail(state.version, entry)
                if (image != null) loaded.update { it + (key to image) }
            } finally {
                loading -= key
            }
        }
    }

    private fun ready(state: LessonLibraryState.Ready, progress: LessonProgress, group: String?): LessonsUiState.Ready {
        val sections = state.index.groups.mapNotNull { section(state.version, state.index, it.id, it.title, progress) }
        // A saved group that the list no longer has reads as "All".
        val selected = group?.takeIf { id -> sections.any { it.id == id } }
        return LessonsUiState.Ready(
            filters = sections.map { LessonFilterUi(it.id, it.title) },
            selectedGroup = selected,
            sections = sections.filter { selected == null || it.id == selected },
        )
    }

    /** The section of a group; null for a group without lessons, which gets no header and no filter button. */
    private fun section(
        version: String,
        index: LessonIndex,
        groupId: String,
        groupTitle: String,
        progress: LessonProgress,
    ): LessonSectionUi? {
        val lessons = index.lessonsIn(groupId)
        if (lessons.isEmpty()) return null
        val cards = lessons.mapIndexed { i, entry ->
            val done = entry.id in progress.completed
            LessonCardUi(
                lessonId = entry.id,
                thumbnailKey = thumbnailKey(version, entry.id),
                groupTitle = groupTitle,
                number = i + 1,
                title = entry.title,
                minutes = entry.minutes,
                frameCount = entry.frameCount,
                done = done,
                // A lesson done and started again shows only "Done" (spec lessons, KB-5).
                progress = if (done) null else progress.inProgress[entry.id]?.fraction?.coerceIn(0f, 1f),
            )
        }
        return LessonSectionUi(
            id = groupId,
            title = groupTitle,
            doneCount = cards.count { it.done },
            lessonCount = cards.size,
            cards = cards,
        )
    }

    private fun thumbnailKey(version: String, lessonId: String): String = "$version/$lessonId"

    // No lesson titles: only the state, the content version and counts.
    private fun describe(state: LessonLibraryState): String = when (state) {
        LessonLibraryState.Loading -> "loading"
        is LessonLibraryState.Ready -> "ready version=${state.version} lessons=${state.index.lessons.size}"
        is LessonLibraryState.Unavailable -> "unavailable ${state.failure}"
    }

    internal companion object {
        /** The analytics event written when a lesson is open in the drawing screen (spec lessons, section 6). */
        const val EVENT_LESSON_START = "lesson_start"
        const val PARAM_LESSON_ID = "lesson_id"
        const val PARAM_GROUP = "group"
        const val PARAM_RESUMED = "resumed"
    }
}
