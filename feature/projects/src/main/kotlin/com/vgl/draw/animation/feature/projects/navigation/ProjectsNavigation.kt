package com.vgl.draw.animation.feature.projects.navigation

import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.projects.ProjectsRoute
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/** Navigation destination of the project list, the start screen after loading (spec projects, KB-1). */
@Serializable
data object ProjectsDestination

/**
 * A null callback means its destination does not exist yet: the screen shows "Coming soon" instead.
 * [onFeatureDisabled] is called once when the projects flag is off; the app then opens the sample screen (KB-13).
 * Backing up and restoring run inside the screen, with the system file pickers (T-013); a restore asked by another
 * screen arrives through [restoreBackupInProjects].
 */
fun NavGraphBuilder.projectsScreen(
    onNewProject: (() -> Unit)?,
    onOpenProject: ((ProjectId) -> Unit)?,
    onOpenLessons: (() -> Unit)?,
    onOpenSettings: (() -> Unit)?,
    onFeatureDisabled: () -> Unit,
) {
    composable<ProjectsDestination> { entry ->
        val restoreRequest by entry.restoreRequests.collectAsStateWithLifecycle()
        ProjectsRoute(
            onNewProject = onNewProject,
            onOpenProject = onOpenProject,
            onOpenLessons = onOpenLessons,
            onOpenSettings = onOpenSettings,
            onFeatureDisabled = onFeatureDisabled,
            restoreRequest = restoreRequest,
            onRestoreRequestConsumed = entry::clearRestoreRequest,
        )
    }
}

/** The key of a restore request in the project list's saved state. */
internal const val RESTORE_REQUEST_KEY = "projects_restore_request"

/**
 * Goes back to the project list and restores [uri] there with its restore dialog (T-017, source "settings"). False,
 * doing nothing, when the list is not on the back stack (its flag is off).
 */
fun NavController.restoreBackupInProjects(uri: String): Boolean {
    val entry = try {
        getBackStackEntry<ProjectsDestination>()
    } catch (e: IllegalArgumentException) {
        return false
    }
    popBackStack<ProjectsDestination>(inclusive = false)
    entry.savedStateHandle[RESTORE_REQUEST_KEY] = uri
    return true
}

/** The restore request waiting for the project list, null when none. Kept in the entry's saved state. */
internal val NavBackStackEntry.restoreRequests: StateFlow<String?>
    get() = savedStateHandle.getStateFlow(RESTORE_REQUEST_KEY, null)

/** Marks the restore request as taken, so a recreated screen does not start it again. */
internal fun NavBackStackEntry.clearRestoreRequest() {
    savedStateHandle[RESTORE_REQUEST_KEY] = null
}
