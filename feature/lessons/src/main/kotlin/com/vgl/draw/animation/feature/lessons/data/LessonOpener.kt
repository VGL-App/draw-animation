package com.vgl.draw.animation.feature.lessons.data

import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.project.model.ProjectId

/** Puts the project of a lesson on the device, ready for the drawing screen (spec lessons, KB-3 to KB-5). */
interface LessonOpener {
    /**
     * A lesson in progress keeps its project, step and content version, without a download. Any other lesson starts
     * at its first step in a new project built from the pack of [version], and the project of its last completion is
     * deleted. Never throws for load and write errors; cancelling before the lesson starts leaves nothing behind.
     */
    suspend fun open(version: String, index: LessonIndex, lessonId: String): LessonOpenResult
}

sealed interface LessonOpenResult {
    /** [resumed] is true for a lesson that was in progress. */
    data class Ready(val projectId: ProjectId, val resumed: Boolean) : LessonOpenResult

    /** [reason] is for the log: never a title, an id or a path (ADR-0019). */
    data class Failed(val reason: String) : LessonOpenResult
}
