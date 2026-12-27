package com.vgl.draw.animation.feature.export.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import javax.inject.Inject

/** Reads through [ProjectStore] and [FrameRenderer]; never writes into a project. */
internal class DefaultExportRepository @Inject constructor(
    private val store: ProjectStore,
    private val renderer: FrameRenderer,
) : ExportRepository {
    override suspend fun open(id: ProjectId): Project? = (store.read(id) as? ProjectReadResult.Ok)?.project

    override suspend fun preview(project: Project, frameIndex: Int): ImageBitmap =
        renderer.render(project, frameIndex = 0, size = RenderSize.thumbnail(project), includeBackground = true)
            .asImageBitmap()
}
