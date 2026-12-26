package com.vgl.draw.animation.feature.lessons.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.lessons.LessonsRoute
import kotlinx.serialization.Serializable

/** Navigation destination of the Lessons screen, the second tab of the app shell (spec lessons, KB-1). */
@Serializable
data object LessonsDestination

/**
 * [onOpenLesson] opens the drawing screen on a lesson project and returns false when it did not; [onComingSoon] says
 * that the drawing screen is not there yet.
 */
fun NavGraphBuilder.lessonsScreen(onOpenLesson: (ProjectId) -> Boolean, onComingSoon: () -> Unit) {
    composable<LessonsDestination> {
        LessonsRoute(onOpenLesson = onOpenLesson, onComingSoon = onComingSoon)
    }
}
