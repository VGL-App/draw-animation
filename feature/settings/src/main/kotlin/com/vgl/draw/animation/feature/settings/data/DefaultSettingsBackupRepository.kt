package com.vgl.draw.animation.feature.settings.data

import android.net.Uri
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.core.project.backup.BackupFileNames
import com.vgl.draw.animation.core.project.backup.ProjectBackup
import com.vgl.draw.animation.core.project.repository.ProjectListItem
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * The backup of every project over `:core:project`. A project that cannot be read is not backed up
 * (`ProjectBackup.exportAll` skips it), so it does not count for [hasProjects]. [today] gives the date of the
 * suggested file name.
 */
internal class DefaultSettingsBackupRepository(
    private val backup: ProjectBackup,
    projects: ProjectRepository,
    private val today: () -> LocalDate,
) : SettingsBackupRepository {
    override val hasProjects: Flow<Boolean> =
        projects.projects.map { list -> list.any { it is ProjectListItem.Readable } }.distinctUntilChanged()

    override fun suggestedFileName(): String = BackupFileNames.forAll(today())

    override suspend fun backUpAll(target: String): BackupExportResult = backup.exportAll(Uri.parse(target))
}
