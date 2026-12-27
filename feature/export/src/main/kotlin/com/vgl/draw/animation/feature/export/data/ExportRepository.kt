package com.vgl.draw.animation.feature.export.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId

/** What the Export screen reads of a saved project (spec export, KB-1). Nothing is written. */
interface ExportRepository {
    /** The project, or null when it cannot be opened: missing, unreadable, or saved by a newer version of the app. */
    suspend fun open(id: ProjectId): Project?

    /**
     * Frame [frameIndex] of [project] with its background, at the size of a project thumbnail. Throws
     * [java.io.IOException] when the project files cannot be read.
     */
    suspend fun preview(project: Project, frameIndex: Int = 0): ImageBitmap
}
