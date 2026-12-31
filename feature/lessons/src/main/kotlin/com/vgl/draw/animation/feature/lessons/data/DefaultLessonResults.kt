package com.vgl.draw.animation.feature.lessons.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import java.io.IOException

/** Over the stores of `:core:project` and `:core:lessons`; [clock] is the time now, in milliseconds. */
internal class DefaultLessonResults(
    private val projects: ProjectStore,
    private val renderer: FrameRenderer,
    private val progress: LessonProgressStore,
    private val clock: () -> Long,
) : LessonResults {
    override suspend fun project(id: ProjectId): Project? = (projects.read(id) as? ProjectReadResult.Ok)?.project

    override suspend fun preview(project: Project): ImageBitmap? = try {
        renderer.render(project, frameIndex = 0, size = RenderSize.thumbnail(project), includeBackground = true)
            .asImageBitmap()
    } catch (_: IOException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    override suspend fun complete(lessonId: String): Long? = progress.complete(lessonId, clock())
}
