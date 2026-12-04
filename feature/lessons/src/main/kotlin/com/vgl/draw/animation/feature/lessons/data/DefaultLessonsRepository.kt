package com.vgl.draw.animation.feature.lessons.data

import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.feature.lessons.di.LessonsIoDispatcher
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

// A card is at most 278 dp wide (a phone on its side): 512 px or more keeps the image sharp enough on it.
private const val THUMBNAIL_WIDTH_PX = 512

internal class DefaultLessonsRepository @Inject constructor(
    private val content: LessonContent,
    private val progressStore: LessonProgressStore,
    @LessonsIoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : LessonsRepository {
    override fun library(): Flow<LessonLibraryState> = content.library()

    override val progress: Flow<LessonProgress> get() = progressStore.progress

    override suspend fun thumbnail(version: String, entry: LessonEntry): ImageBitmap? {
        // Never throws for load errors (LessonContent).
        val file = content.thumbnail(version, entry) ?: return null
        return withContext(ioDispatcher) {
            // The size first, then the pixels scaled down: BitmapFactory returns null for a missing or broken file.
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@withContext null
            val options = BitmapFactory.Options().apply {
                inSampleSize = maxOf(1, bounds.outWidth / THUMBNAIL_WIDTH_PX)
            }
            BitmapFactory.decodeFile(file.path, options)?.asImageBitmap()
        }
    }
}
