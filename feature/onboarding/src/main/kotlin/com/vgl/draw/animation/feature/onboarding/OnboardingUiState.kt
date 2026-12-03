package com.vgl.draw.animation.feature.onboarding

/** Number of onboarding pages (spec onboarding, KB-1). */
internal const val PAGE_COUNT = 4

/** Index of the last page, the one with "Start drawing". */
internal const val LAST_PAGE = PAGE_COUNT - 1

/** Every state of the onboarding screen. */
sealed interface OnboardingUiState {
    /** The flag or the stored "completed" mark is not known yet. */
    data object Loading : OnboardingUiState

    /** The flag is off or onboarding was completed: the route hands over to the project list. */
    data object Skip : OnboardingUiState

    /** The pages are shown; [page] is the index of the page on screen, 0 to [LAST_PAGE]. */
    data class Pages(val page: Int) : OnboardingUiState
}

/** One-shot effects of the onboarding screen. */
sealed interface OnboardingEffect {
    /** "Start drawing" was handled: open the project list. */
    data object Finished : OnboardingEffect
}
