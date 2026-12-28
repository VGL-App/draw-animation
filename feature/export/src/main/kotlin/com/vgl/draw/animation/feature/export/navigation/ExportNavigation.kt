package com.vgl.draw.animation.feature.export.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.feature.export.ExportRoute
import kotlinx.serialization.Serializable

/**
 * Navigation destination of the Export screen (spec export, KB-1). [projectId] is the value of the project's id; the
 * view model reads it from its saved state under the name of this field.
 */
@Serializable
data class ExportDestination(val projectId: String)

/**
 * [onClose] leaves the screen. The system Back is left to the navigation host, except during an export and once the
 * files are saved, where the screen takes it.
 */
fun NavGraphBuilder.exportScreen(onClose: () -> Unit) {
    composable<ExportDestination> {
        ExportRoute(onClose = onClose)
    }
}
