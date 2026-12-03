package com.vgl.draw.animation.feature.settings.data

import com.vgl.draw.animation.core.project.backup.BackupExportResult
import kotlinx.coroutines.flow.Flow

/** What "Back up all projects" of the Settings screen needs from the projects on the device (spec settings, KB-5). */
interface SettingsBackupRepository {
    /** True while at least one readable user project exists (ProjectRepository.projects). */
    val hasProjects: Flow<Boolean>

    /** BackupFileNames.forAll(today), for example "Frameloop-backup-2026-11-21.frameloop". */
    fun suggestedFileName(): String

    /** ProjectBackup.exportAll(Uri.parse(target)). Never throws IOException. */
    suspend fun backUpAll(target: String): BackupExportResult
}
