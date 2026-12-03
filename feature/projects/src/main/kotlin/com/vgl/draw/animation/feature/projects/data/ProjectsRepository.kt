package com.vgl.draw.animation.feature.projects.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.core.project.backup.RestoreProgress
import com.vgl.draw.animation.core.project.backup.RestoreResult
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.repository.ProjectListItem
import com.vgl.draw.animation.core.project.repository.ProjectResult
import kotlinx.coroutines.flow.Flow

/**
 * What the project list reads and changes: the projects, one thumbnail at a time, the menu actions (rename,
 * duplicate, delete, back up) and restoring a backup file. Keeps no image in memory. File locations are the system
 * picker's uris as strings.
 */
interface ProjectsRepository {
    /** User projects, most recently updated first, unreadable ones last (from `ProjectRepository.projects`). */
    val items: Flow<List<ProjectListItem>>

    /**
     * The project's `thumbnail.png`, decoded at the smallest power-of-two scale that keeps it at least [maxWidthPx]
     * wide. A missing file of a readable project is drawn once first. Null when there is no image or it cannot be
     * read or decoded. Never throws an [java.io.IOException].
     */
    suspend fun thumbnail(id: ProjectId, maxWidthPx: Int): ImageBitmap?

    /** Renames the project (`ProjectRepository.rename`). [name] must not be blank. */
    suspend fun rename(id: ProjectId, name: String): ProjectResult<Project>

    /** Copies the project; the copy comes first in [items] (`ProjectRepository.duplicate`). */
    suspend fun duplicate(id: ProjectId): ProjectResult<Project>

    /** Deletes the project and its files (`ProjectRepository.delete`). */
    suspend fun delete(id: ProjectId): ProjectResult<Unit>

    /** Writes the project to the file the user chose ([target] is the picker's uri as a string). Never throws IOException. */
    suspend fun backUp(id: ProjectId, target: String): BackupExportResult

    /**
     * Restores every project of [source] as new projects (`ProjectBackup.restore`). Cancelling stops it, leaving
     * nothing. [onProgress] runs on the IO dispatcher.
     */
    suspend fun restore(source: String, onProgress: suspend (RestoreProgress) -> Unit): RestoreResult
}
