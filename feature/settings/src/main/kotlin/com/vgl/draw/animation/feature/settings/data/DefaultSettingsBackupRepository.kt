package com.vgl.draw.animation.feature.settings.data

import com.vgl.draw.animation.core.project.backup.BackupExportFailure
import com.vgl.draw.animation.core.project.backup.BackupExportResult
import com.vgl.draw.animation.core.project.backup.ProjectBackup
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Skeleton of plan T-017, step 3: the bodies come with the code commit. */
internal class DefaultSettingsBackupRepository(
    private val backup: ProjectBackup,
    private val projects: ProjectRepository,
    private val today: () -> LocalDate,
) : SettingsBackupRepository {
    override val hasProjects: Flow<Boolean> = flowOf(false)

    override fun suggestedFileName(): String = ""

    override suspend fun backUpAll(target: String): BackupExportResult =
        BackupExportResult.Failure(BackupExportFailure.WRITE_FAILED)
}
