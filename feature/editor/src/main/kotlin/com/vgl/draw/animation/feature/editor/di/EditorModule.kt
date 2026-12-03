package com.vgl.draw.animation.feature.editor.di

import com.vgl.draw.animation.feature.editor.data.DefaultEditorRepository
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class EditorModule {
    @Binds
    abstract fun bindEditorRepository(impl: DefaultEditorRepository): EditorRepository
}
