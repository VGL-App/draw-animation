package com.vgl.draw.animation.feature.lessons

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.data.LessonOpener
import com.vgl.draw.animation.feature.lessons.data.LessonResults
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** The "Lesson complete" screen (spec lessons, KB-5 to KB-7; plan T-053). */
@Suppress("UNUSED_PARAMETER")
@HiltViewModel
class LessonDoneViewModel @Inject constructor(
    savedState: SavedStateHandle,
    repository: LessonsRepository,
    results: LessonResults,
    opener: LessonOpener,
    featureFlags: FeatureFlags,
    analytics: Analytics,
    logger: AppLogger,
) : ViewModel() {
    val projectId: ProjectId? = null
    val uiState: StateFlow<LessonDoneUiState> = MutableStateFlow(LessonDoneUiState.Loading)
    val opening: StateFlow<LessonOpeningUi?> = MutableStateFlow(null)
    val ready: StateFlow<LessonToOpen?> = MutableStateFlow(null)
    val comingSoon: Flow<Unit> = emptyFlow()

    fun onNext() = Unit

    fun onOpenRetry() = Unit

    fun onOpenCancel() = Unit

    fun onLessonOpened() = Unit

    fun onLessonNotOpened() = Unit

    fun onSaveRetry() = Unit

    internal companion object {
        /** The analytics event written once each time a lesson is done (spec lessons, section 6). */
        const val EVENT_LESSON_COMPLETE = "lesson_complete"
        const val PARAM_DURATION_MS = "duration_ms"

        /** The group of a lesson that the list does not have, or without a list. */
        const val GROUP_UNKNOWN = "unknown"
    }
}
