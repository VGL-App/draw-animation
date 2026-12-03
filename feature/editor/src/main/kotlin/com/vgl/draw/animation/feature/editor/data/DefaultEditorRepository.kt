package com.vgl.draw.animation.feature.editor.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.storage.ProjectStore
import javax.inject.Inject

/** Skeleton for the tests written first (T-018): opens nothing and draws an empty image. */
internal class DefaultEditorRepository @Inject constructor(
    @Suppress("UnusedPrivateProperty") private val store: ProjectStore,
    @Suppress("UnusedPrivateProperty") private val renderer: FrameRenderer,
) : EditorRepository {
    override suspend fun open(id: ProjectId): Project? = null

    override suspend fun frameImage(project: Project, frameIndex: Int): ImageBitmap = ImageBitmap(1, 1)
}
