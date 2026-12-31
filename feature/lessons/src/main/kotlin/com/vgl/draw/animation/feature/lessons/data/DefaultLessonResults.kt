package com.vgl.draw.animation.feature.lessons.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.storage.ProjectStore

/** Over the stores of `:core:project` and `:core:lessons`; [clock] is the time now, in milliseconds. */
@Suppress("UnusedPrivateProperty")
internal class DefaultLessonResults(
    private val projects: ProjectStore,
    private val renderer: FrameRenderer,
    private val progress: LessonProgressStore,
    private val clock: () -> Long,
) : LessonResults {
    override suspend fun project(id: ProjectId): Project? = null

    override suspend fun preview(project: Project): ImageBitmap? = null

    override suspend fun complete(lessonId: String): Long? = null
}
