package com.vgl.draw.animation.feature.export.di

import com.vgl.draw.animation.feature.export.data.DefaultExportRepository
import com.vgl.draw.animation.feature.export.data.ExportRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class ExportModule {
    @Binds
    abstract fun bindExportRepository(impl: DefaultExportRepository): ExportRepository
}
