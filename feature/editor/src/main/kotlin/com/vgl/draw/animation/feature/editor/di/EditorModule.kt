package com.vgl.draw.animation.feature.editor.di

import com.vgl.draw.animation.feature.editor.data.AndroidSoundSource
import com.vgl.draw.animation.feature.editor.data.AndroidVoiceRecorder
import com.vgl.draw.animation.feature.editor.data.DefaultEditorRepository
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.data.SoundSource
import com.vgl.draw.animation.feature.editor.data.VoiceRecorder
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class EditorModule {
    @Binds
    abstract fun bindEditorRepository(impl: DefaultEditorRepository): EditorRepository

    @Binds
    abstract fun bindSoundSource(impl: AndroidSoundSource): SoundSource

    // Not a singleton: each view model has its own recorder, alive as long as it (plan T-032).
    @Binds
    abstract fun bindVoiceRecorder(impl: AndroidVoiceRecorder): VoiceRecorder
}
