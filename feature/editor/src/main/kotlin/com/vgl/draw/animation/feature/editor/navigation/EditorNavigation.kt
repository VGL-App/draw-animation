package com.vgl.draw.animation.feature.editor.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.EditorRoute
import kotlinx.serialization.Serializable

/**
 * Navigation destination of the drawing screen (spec editor, KB-1). [projectId] is the value of the project's id; the
 * view model reads it from its saved state under the name of this field.
 */
@Serializable
data class EditorDestination(val projectId: String)

/**
 * [onBack] leaves the screen (back button). [onDisabled] is called once when the editor flag is off as the screen
 * opens: the shell goes back and shows "Coming soon" (spec editor, KB-22). [onExport] is called by "Export" with the
 * project being drawn: the shell opens the Export screen (spec export, KB-1). [onLessonDone] is called by "Finish" on the
 * last step of a lesson, everything written: the shell opens what comes after a lesson (spec editor, KB-18).
 */
fun NavGraphBuilder.editorScreen(
    onBack: () -> Unit,
    onDisabled: () -> Unit,
    onExport: (ProjectId) -> Unit,
    onLessonDone: (lessonId: String, projectId: ProjectId) -> Unit,
) {
    composable<EditorDestination> {
        EditorRoute(onBack = onBack, onDisabled = onDisabled, onExport = onExport, onLessonDone = onLessonDone)
    }
}
