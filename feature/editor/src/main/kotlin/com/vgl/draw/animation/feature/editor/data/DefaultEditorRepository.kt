package com.vgl.draw.animation.feature.editor.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import javax.inject.Inject

/**
 * Reads through [ProjectStore] and [FrameRenderer] and never writes: saving a project that was deleted meanwhile
 * would bring it back without its drawings (plan T-018, section 6); saving comes with T-020.
 */
internal class DefaultEditorRepository @Inject constructor(
    private val store: ProjectStore,
    private val renderer: FrameRenderer,
) : EditorRepository {
    override suspend fun open(id: ProjectId): Project? = (store.read(id) as? ProjectReadResult.Ok)?.project

    override suspend fun frameImage(project: Project, frameIndex: Int): ImageBitmap = renderer.render(
        project = project,
        frameIndex = frameIndex,
        size = RenderSize.forExport(project, project.resolution),
        includeBackground = true,
    ).asImageBitmap()
}
