package com.vgl.draw.animation.feature.lessons.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.feature.lessons.LessonsRoute
import kotlinx.serialization.Serializable

/** Navigation destination of the Lessons screen, the second tab of the app shell (spec lessons, KB-1). */
@Serializable
data object LessonsDestination

/** [onLessonClick] receives the id of the lesson whose card was tapped. */
fun NavGraphBuilder.lessonsScreen(onLessonClick: (String) -> Unit) {
    composable<LessonsDestination> {
        LessonsRoute(onLessonClick = onLessonClick)
    }
}
