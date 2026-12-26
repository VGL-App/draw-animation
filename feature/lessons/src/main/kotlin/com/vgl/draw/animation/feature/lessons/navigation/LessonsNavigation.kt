package com.vgl.draw.animation.feature.lessons.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.LessonsRoute
import kotlinx.serialization.Serializable

/** Navigation destination of the Lessons screen, the second tab of the app shell (spec lessons, KB-1). */
@Serializable
data object LessonsDestination

/** [onOpenLesson] opens the drawing screen on a lesson project; [onComingSoon] says that it is not there yet. */
fun NavGraphBuilder.lessonsScreen(onOpenLesson: (ProjectId) -> Unit, onComingSoon: () -> Unit) {
    composable<LessonsDestination> {
        LessonsRoute(onOpenLesson = onOpenLesson, onComingSoon = onComingSoon)
    }
}
