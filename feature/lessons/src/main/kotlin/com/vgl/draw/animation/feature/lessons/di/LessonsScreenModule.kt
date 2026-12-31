package com.vgl.draw.animation.feature.lessons.di

import android.content.Context
import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.lessons.R
import com.vgl.draw.animation.feature.lessons.data.DefaultLessonOpener
import com.vgl.draw.animation.feature.lessons.data.DefaultLessonResults
import com.vgl.draw.animation.feature.lessons.data.DefaultLessonsRepository
import com.vgl.draw.animation.feature.lessons.data.LessonOpener
import com.vgl.draw.animation.feature.lessons.data.LessonResults
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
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

        @Provides
        fun lessonResults(
            projectStore: ProjectStore,
            renderer: FrameRenderer,
            progressStore: LessonProgressStore,
        ): LessonResults = DefaultLessonResults(
            projects = projectStore,
            renderer = renderer,
            progress = progressStore,
            clock = System::currentTimeMillis,
        )

        /** One for the app: its lock keeps two openings from building at the same time. */
        @Provides
        @Singleton
        fun lessonOpener(
            @ApplicationContext context: Context,
            content: LessonContent,
            progressStore: LessonProgressStore,
            projectStore: ProjectStore,
            projects: ProjectRepository,
            logger: AppLogger,
            @LessonsIoDispatcher ioDispatcher: CoroutineDispatcher,
        ): LessonOpener = DefaultLessonOpener(
            content = content,
            progressStore = progressStore,
            projectStore = projectStore,
            projects = projects,
            logger = logger,
            ioDispatcher = ioDispatcher,
            clock = System::currentTimeMillis,
            projectName = { number, title -> context.getString(R.string.lessons_project_name, number, title) },
        )
    }
}
