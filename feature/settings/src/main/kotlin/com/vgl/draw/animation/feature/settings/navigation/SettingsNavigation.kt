package com.vgl.draw.animation.feature.settings.navigation

import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.feature.settings.SettingsRoute
import kotlinx.serialization.Serializable

/** The Settings screen, opened from the settings button of the project list (spec settings, KB-1). */
@Serializable
data object SettingsDestination

/** Registers the Settings screen; [onBack] leaves it (top bar back button, Settings flag off). */
fun NavGraphBuilder.settingsScreen(onBack: () -> Unit) {
    composable<SettingsDestination> { SettingsRoute(onBack = onBack) }
}
