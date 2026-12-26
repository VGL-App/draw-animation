package com.vgl.draw.animation.feature.editor.di

import com.vgl.draw.animation.feature.editor.data.AndroidReferenceReader
import com.vgl.draw.animation.feature.editor.data.AndroidSoundPlayer
import com.vgl.draw.animation.feature.editor.data.AndroidSoundSource
import com.vgl.draw.animation.feature.editor.data.AndroidVoiceRecorder
import com.vgl.draw.animation.feature.editor.data.DefaultEditorRepository
import com.vgl.draw.animation.feature.editor.data.DefaultLessonGuides
import com.vgl.draw.animation.feature.editor.data.DefaultReferenceStore
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.data.LessonGuides
import com.vgl.draw.animation.feature.editor.data.ReferenceReader
import com.vgl.draw.animation.feature.editor.data.ReferenceStore
import com.vgl.draw.animation.feature.editor.data.SoundPlayer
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

    @Binds
    abstract fun bindReferenceStore(impl: DefaultReferenceStore): ReferenceStore

    @Binds
    abstract fun bindLessonGuides(impl: DefaultLessonGuides): LessonGuides

    @Binds
    abstract fun bindReferenceReader(impl: AndroidReferenceReader): ReferenceReader

    // Not a singleton: each view model has its own recorder, alive as long as it (plan T-032).
    @Binds
    abstract fun bindVoiceRecorder(impl: AndroidVoiceRecorder): VoiceRecorder

    // Not a singleton either: each view model has its own player, let go when it is cleared (plan T-035).
    @Binds
    abstract fun bindSoundPlayer(impl: AndroidSoundPlayer): SoundPlayer
}
