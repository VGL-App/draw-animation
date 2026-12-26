package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import com.vgl.draw.animation.core.lessons.content.LessonPack
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.project.model.Project
import kotlinx.coroutines.flow.Flow

/**
 * The guidance of a lesson on the drawing screen (spec editor, KB-18; plan T-039): the step the user is on, the texts
 * of the steps, the red guide and the images of "Show me". The step is kept by the progress of the lessons.
 */
interface LessonGuides {
    /**
     * The attempt being done on [project], then every change; null when [project] is no lesson, the lesson is not in
     * progress, or it is in progress on another project. Progress that cannot be read is null too, then read again.
     */
    fun lessonAttempt(project: Project): Flow<LessonAttempt?>

    /** The steps of [lessonId], from the device when they are there; null when they cannot be loaded. */
    suspend fun loadLesson(lessonId: String, contentVersion: String): LessonPack?

    /** The red guide of [step] (from 0); null when the step has none, or it cannot be shown. */
    suspend fun guideImage(pack: LessonPack, step: Int): Bitmap?

    /**
     * Image [index] of "Show me" of [step], decoded into [reuse] when it fits: nobody else may use [reuse] meanwhile.
     * Null when it cannot be shown.
     */
    suspend fun demoImage(pack: LessonPack, step: Int, index: Int, reuse: Bitmap?): Bitmap?

    /** Keeps [step] in the progress of [lessonId]; false when it is not in progress any more. Throws IOException. */
    suspend fun setLessonStep(lessonId: String, step: Int): Boolean
}
