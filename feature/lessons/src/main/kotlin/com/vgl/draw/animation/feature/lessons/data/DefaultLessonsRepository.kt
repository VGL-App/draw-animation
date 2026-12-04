package com.vgl.draw.animation.feature.lessons.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.feature.lessons.di.LessonsIoDispatcher
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

internal class DefaultLessonsRepository @Inject constructor(
    private val content: LessonContent,
    private val progressStore: LessonProgressStore,
    @LessonsIoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LessonsRepository {
    override fun library(): Flow<LessonLibraryState> = emptyFlow()

    override val progress: Flow<LessonProgress> get() = emptyFlow()

    override suspend fun thumbnail(version: String, entry: LessonEntry): ImageBitmap? = null
}
