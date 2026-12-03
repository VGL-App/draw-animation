package com.vgl.draw.animation.feature.projects.navigation

import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.projects.ProjectsRoute
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** Navigation destination of the project list, the start screen after loading (spec projects, KB-1). */
@Serializable
data object ProjectsDestination

/**
 * A null callback means its destination does not exist yet: the screen shows "Coming soon" instead.
 * [onFeatureDisabled] is called once when the projects flag is off; the app then opens the sample screen (KB-13).
 * Backing up and restoring run inside the screen, with the system file pickers (T-013).
 */
fun NavGraphBuilder.projectsScreen(
    onNewProject: (() -> Unit)?,
    onOpenProject: ((ProjectId) -> Unit)?,
    onOpenLessons: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onFeatureDisabled: () -> Unit,
) {
    composable<ProjectsDestination> {
        ProjectsRoute(
            onNewProject = onNewProject,
            onOpenProject = onOpenProject,
            onOpenLessons = onOpenLessons,
            onOpenSettings = onOpenSettings,
            onFeatureDisabled = onFeatureDisabled,
        )
    }
}

/** The key of a restore request in the project list's saved state. */
internal const val RESTORE_REQUEST_KEY = "projects_restore_request"

/**
 * Goes back to the project list and restores [uri] there with its restore dialog (T-017, source "settings"). False,
 * doing nothing, when the list is not on the back stack (its flag is off).
 */
fun NavController.restoreBackupInProjects(uri: String): Boolean = TODO()

/** The restore request waiting for the project list, null when none. */
internal val NavBackStackEntry.restoreRequests: StateFlow<String?>
    get() = MutableStateFlow(null)

/** Marks the restore request as taken, so a recreated screen does not start it again. */
internal fun NavBackStackEntry.clearRestoreRequest() = Unit
