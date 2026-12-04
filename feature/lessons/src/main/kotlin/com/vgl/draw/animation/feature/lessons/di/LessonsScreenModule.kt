package com.vgl.draw.animation.feature.lessons.di

import com.vgl.draw.animation.feature.lessons.data.DefaultLessonsRepository
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The dispatcher the Lessons screen reads card images on; tests pass their own. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class LessonsIoDispatcher

/** Named after the screen: `LessonsModule` is the module of `:core:lessons`. */
@Module
@InstallIn(SingletonComponent::class)
internal abstract class LessonsScreenModule {
    @Binds
    abstract fun bindLessonsRepository(impl: DefaultLessonsRepository): LessonsRepository

    companion object {
        @Provides
        @LessonsIoDispatcher
        fun ioDispatcher(): CoroutineDispatcher = Dispatchers.IO
    }
}
