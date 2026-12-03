package com.vgl.draw.animation.feature.onboarding.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.vgl.draw.animation.feature.onboarding.OnboardingRoute
import kotlinx.serialization.Serializable

/** Navigation destination of onboarding. The app module wires it into its NavHost. */
@Serializable
data object OnboardingDestination

/**
 * Onboarding, without enter or exit transition: a user who already completed it passes through an empty frame on the
 * way to the project list, and a fade would show it (plan T-015, question 9). [onFinished] is called once, when
 * onboarding is skipped (flag off, already completed) or completed.
 */
fun NavGraphBuilder.onboardingScreen(onFinished: () -> Unit) {
    composable<OnboardingDestination>(
        enterTransition = { EnterTransition.None },
        exitTransition = { ExitTransition.None },
    ) {
        OnboardingRoute(onFinished = onFinished)
    }
}
