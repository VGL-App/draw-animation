package com.vgl.draw.animation.feature.lessons

import com.vgl.draw.animation.core.project.model.ProjectId

/** Every state of the Lessons screen (spec lessons, KB-1, KB-2). */
sealed interface LessonsUiState {
    /** The list kept on the device is being read: only the title shows, so a later opening never flashes a skeleton. */
    data object Starting : LessonsUiState

    /** The list is being downloaded: filter buttons and a skeleton, nothing to tap. */
    data object Loading : LessonsUiState

    /** The list could not be loaded: a message and "Try again". */
    data object Error : LessonsUiState

    /**
     * The list. [filters] has one entry per group, in the order of the list; [selectedGroup] is the id of the group
     * chosen, null for "All"; [sections] holds only the groups shown.
     */
    data class Ready(
        val filters: List<LessonFilterUi>,
        val selectedGroup: String?,
        val sections: List<LessonSectionUi>,
    ) : LessonsUiState
}

/** A filter button of one group. */
data class LessonFilterUi(val id: String, val title: String)

/** One group on the list: its header with "[doneCount] of [lessonCount]", then its cards. */
data class LessonSectionUi(
    val id: String,
    val title: String,
    val doneCount: Int,
    val lessonCount: Int,
    val cards: List<LessonCardUi>,
)

/**
 * One lesson card. [thumbnailKey] is `<content version>/<lesson id>`, the key of its image in the screen's
 * thumbnails. [number] is the position in the group, from 1. [progress] is the fill of the progress bar, between 0
 * and 1; null when the lesson is not in progress, and always null when [done] (spec lessons, KB-1, KB-5).
 */
data class LessonCardUi(
    val lessonId: String,
    val thumbnailKey: String,
    val groupTitle: String,
    val number: Int,
    val title: String,
    val minutes: Int,
    val frameCount: Int,
    val done: Boolean,
    val progress: Float?,
)

/**
 * The dialog over the list while a lesson opens (spec lessons, KB-3). Kept apart from [LessonsUiState]: the list still
 * shows under it.
 */
sealed interface LessonOpeningUi {
    val lessonId: String
    val title: String

    data class Opening(override val lessonId: String, override val title: String) : LessonOpeningUi

    data class Failed(override val lessonId: String, override val title: String) : LessonOpeningUi

    /** The drawing of a lesson in progress is broken for good: the lesson can only start over (KB-4). */
    data class Broken(override val lessonId: String, override val title: String) : LessonOpeningUi
}

/** A lesson whose project is on the device, waiting for the ad and the drawing screen. [group] is the group's id. */
data class LessonToOpen(val projectId: ProjectId, val lessonId: String, val group: String, val resumed: Boolean)

/** What the Lessons screen asks of the app shell once. */
sealed interface LessonsEffect {
    /** A card was tapped while the drawing screen is off (spec lessons, KB-10). */
    data object ComingSoon : LessonsEffect
}
