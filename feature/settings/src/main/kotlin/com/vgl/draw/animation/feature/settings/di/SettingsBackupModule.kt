package com.vgl.draw.animation.feature.settings.di

import com.vgl.draw.animation.core.project.backup.ProjectBackup
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.feature.settings.data.DefaultSettingsBackupRepository
import com.vgl.draw.animation.feature.settings.data.SettingsBackupRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import java.time.LocalDate

@Module
@InstallIn(SingletonComponent::class)
internal object SettingsBackupModule {
    @Provides
    fun settingsBackupRepository(backup: ProjectBackup, projects: ProjectRepository): SettingsBackupRepository =
        DefaultSettingsBackupRepository(backup, projects, today = { LocalDate.now() })
}
