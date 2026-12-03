package com.vgl.draw.animation.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.feature.settings.SettingsRoute
import kotlinx.serialization.Serializable

/** The Settings screen, opened from the settings button of the project list (spec settings, KB-1). */
@Serializable
data object SettingsDestination

/**
 * Registers the Settings screen; [onBack] leaves it (top bar back button, Settings flag off). [onRestoreFile] hands
 * the uri of the backup file chosen with "Restore from a file" to the shell, which goes back to the project list and
 * restores it there (spec settings, KB-6); false when the list is gone, and the screen then stays and says so.
 */
fun NavGraphBuilder.settingsScreen(onBack: () -> Unit, onRestoreFile: (String) -> Boolean) {
    composable<SettingsDestination> { SettingsRoute(onBack = onBack, onRestoreFile = onRestoreFile) }
}
