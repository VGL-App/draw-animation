package com.vgl.draw.animation.feature.lessons.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.LessonDoneRoute
import kotlinx.serialization.Serializable

/**
 * Navigation destination of the "Lesson complete" screen (spec lessons, KB-5). [projectId] is the value of the id of
 * the project made in the lesson; the view model reads both from its saved state under the names of these fields.
 */
@Serializable
data class LessonDoneDestination(val lessonId: String, val projectId: String)

/**
 * [onOpenLesson] opens the drawing screen on the project of the next lesson and returns false when it did not;
 * [onExport] opens the Export screen on the project just made; [onComingSoon] says that the drawing screen is not
 * there yet. The system Back is left to the navigation host.
 */
fun NavGraphBuilder.lessonDoneScreen(
    onClose: () -> Unit,
    onOpenLesson: (ProjectId) -> Boolean,
    onExport: (ProjectId) -> Unit,
    onComingSoon: () -> Unit,
) {
    composable<LessonDoneDestination> {
        LessonDoneRoute(
            onClose = onClose,
            onOpenLesson = onOpenLesson,
            onExport = onExport,
            onComingSoon = onComingSoon,
        )
    }
}
