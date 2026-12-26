package com.vgl.draw.animation.feature.lessons.data

import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonIndex
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.storage.ProjectStore
import kotlinx.coroutines.CoroutineDispatcher

/** [LessonOpener] over the lesson and project stores (plan T-052, section 3.1). Empty until the code commit. */
internal class DefaultLessonOpener(
    private val content: LessonContent,
    private val progressStore: LessonProgressStore,
    private val projectStore: ProjectStore,
    private val projects: ProjectRepository,
    private val logger: AppLogger,
    private val ioDispatcher: CoroutineDispatcher,
    private val clock: () -> Long,
    private val projectName: (number: Int, title: String) -> String,
) : LessonOpener {
    override suspend fun open(version: String, index: LessonIndex, lessonId: String): LessonOpenResult = TODO("T-052")
}
