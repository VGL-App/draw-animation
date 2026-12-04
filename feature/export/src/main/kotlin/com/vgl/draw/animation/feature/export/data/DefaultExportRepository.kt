package com.vgl.draw.animation.feature.export.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.storage.ProjectStore
import javax.inject.Inject

/** Reads through [ProjectStore] and [FrameRenderer]; never writes into a project. */
internal class DefaultExportRepository @Inject constructor(
    private val store: ProjectStore,
    private val renderer: FrameRenderer,
) : ExportRepository {
    override suspend fun open(id: ProjectId): Project? = null

    override suspend fun preview(project: Project): ImageBitmap = ImageBitmap(1, 1)
}
