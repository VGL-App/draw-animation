package com.vgl.draw.animation.feature.lessons.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId

/** What the "Lesson complete" screen reads and writes: the project the user made and the lesson marked done. */
interface LessonResults {
    /** Null when the project is gone or cannot be read. */
    suspend fun project(id: ProjectId): Project?

    /** The first frame at thumbnail size; null when it cannot be drawn. */
    suspend fun preview(project: Project): ImageBitmap?

    /** Marks the lesson done: the time since its start, null when it was done already. Throws IOException. */
    suspend fun complete(lessonId: String): Long?
}
