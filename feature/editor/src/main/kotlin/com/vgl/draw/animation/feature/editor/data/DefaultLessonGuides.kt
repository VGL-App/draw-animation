package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonPack
import com.vgl.draw.animation.core.lessons.content.LessonPackResult
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectKind
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** [LessonGuides] over the content and the progress of `:core:lessons`. Logs hold no path, id or text of a lesson. */
internal class DefaultLessonGuides @Inject constructor(
    private val content: LessonContent,
    private val progress: LessonProgressStore,
    private val logger: AppLogger,
) : LessonGuides {
    override fun lessonAttempt(project: Project): Flow<LessonAttempt?> {
        val lessonId = (project.kind as? ProjectKind.Lesson)?.lessonId ?: return flowOf(null)
        return progress.progress
            .map { it.inProgress[lessonId]?.takeIf { attempt -> attempt.projectId == project.id.value } }
            .distinctUntilChanged()
    }

    override suspend fun loadLesson(lessonId: String, contentVersion: String): LessonPack? =
        when (val result = content.loadPack(contentVersion, lessonId)) {
            is LessonPackResult.Ready -> result.pack
            is LessonPackResult.Unavailable -> {
                logger.warn(TAG, "Lesson: steps not loaded ${result.failure.name}")
                null
            }
        }

    override suspend fun guideImage(pack: LessonPack, step: Int): Bitmap? =
        pack.guideFile(step)?.let { decode(it, reuse = null, what = "guide") }

    override suspend fun demoImage(pack: LessonPack, step: Int, index: Int, reuse: Bitmap?): Bitmap? =
        pack.demoFiles(step).getOrNull(index)?.let { decode(it, reuse, what = "demo image") }

    override suspend fun setLessonStep(lessonId: String, step: Int): Boolean = progress.setStep(lessonId, step)

    private suspend fun decode(file: File, reuse: Bitmap?, what: String): Bitmap? = withContext(Dispatchers.IO) {
        val image = try {
            read(file, reuse)
        } catch (e: OutOfMemoryError) {
            null
        }
        if (image == null) logger.warn(TAG, "Lesson: $what not read")
        image
    }

    private fun read(file: File, reuse: Bitmap?): Bitmap? {
        if (reuse != null) {
            try {
                BitmapFactory.decodeFile(file.path, options(reuse))?.let { return it }
            } catch (e: IllegalArgumentException) {
                // Another size than [reuse]: decoded into an image of its own below.
            }
        }
        return BitmapFactory.decodeFile(file.path, options(reuse = null))
    }

    private fun options(reuse: Bitmap?) = BitmapFactory.Options().apply {
        inMutable = true
        inBitmap = reuse
    }

    private companion object {
        const val TAG = "Editor"
    }
}
