package com.vgl.draw.animation.feature.lessons.data

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import kotlinx.coroutines.flow.Flow

/** What the Lessons screen reads: the lesson list and the progress of `:core:lessons`, and the card images. */
interface LessonsRepository {
    /** Cold flow: collect again to load again. The list kept on the device comes first, without a loading state. */
    fun library(): Flow<LessonLibraryState>

    /** Lessons done and lessons in progress, then every change. */
    val progress: Flow<LessonProgress>

    /** The card image of a lesson of [version], scaled down for a card; null when it cannot be loaded or read. */
    suspend fun thumbnail(version: String, entry: LessonEntry): ImageBitmap?
}
