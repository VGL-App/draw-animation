package com.vgl.draw.animation.feature.editor.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId

/**
 * What the drawing screen reads of a saved project (spec editor, KB-1). This version only reads: drawing and saving
 * come with later tickets.
 */
interface EditorRepository {
    /** The project, or null when it cannot be opened: missing, unreadable, or saved by a newer version of the app. */
    suspend fun open(id: ProjectId): Project?

    /**
     * Frame [frameIndex] of [project] at the project's own size, over its background. Throws
     * [java.io.IOException] when the project files cannot be read.
     */
    suspend fun frameImage(project: Project, frameIndex: Int): ImageBitmap
}
