package com.vgl.draw.animation.feature.lessons.data

import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.project.model.ProjectId

/** Puts the project of a lesson on the device, ready for the drawing screen (spec lessons, KB-3 to KB-5). */
interface LessonOpener {
    /**
     * A lesson in progress keeps its project, step and content version, without a download. Any other lesson starts
     * at its first step in a new project built from the pack of [version], and the project of its last completion is
     * deleted. Never throws for load and write errors; cancelling before the lesson starts leaves nothing behind.
     *
     * A lesson in progress whose project is broken for good is [LessonOpenResult.Broken], and nothing changes. With
     * [startOver] it starts again at its first step instead, and the broken project is deleted once the new one has
     * started. [startOver] never costs a drawing: a project that can be read after all is resumed, and one that may be
     * intact (a passing read error, or written by a newer app) is [LessonOpenResult.Failed].
     */
    suspend fun open(
        version: String,
        index: LessonIndex,
        lessonId: String,
        startOver: Boolean = false,
    ): LessonOpenResult
}

sealed interface LessonOpenResult {
    /** [resumed] is true for a lesson that was in progress. */
    data class Ready(val projectId: ProjectId, val resumed: Boolean) : LessonOpenResult

    /** The lesson is in progress and its project is broken for good; nothing was changed. */
    data object Broken : LessonOpenResult

    /** [reason] is for the log: never a title, an id or a path (ADR-0019). */
    data class Failed(val reason: String) : LessonOpenResult
}
