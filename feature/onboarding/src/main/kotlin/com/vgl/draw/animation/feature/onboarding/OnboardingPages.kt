package com.vgl.draw.animation.feature.onboarding

import androidx.annotation.StringRes

/** The drawing at the top of a page ([OnboardingIllustration]). */
internal enum class OnboardingIllustrationKind { Frames, OnionSkin, SoundAndVideo, SavedWork }

/** What one onboarding page shows; the texts follow the text table of the design. */
internal data class OnboardingPage(
    @StringRes val title: Int,
    @StringRes val description: Int,
    val illustration: OnboardingIllustrationKind,
)

/** The pages in order; its size is [PAGE_COUNT]. */
internal val OnboardingPages: List<OnboardingPage> = listOf(
    OnboardingPage(
        title = R.string.onboarding_page_1_title,
        description = R.string.onboarding_page_1_description,
        illustration = OnboardingIllustrationKind.Frames,
    ),
    OnboardingPage(
        title = R.string.onboarding_page_2_title,
        description = R.string.onboarding_page_2_description,
        illustration = OnboardingIllustrationKind.OnionSkin,
    ),
    OnboardingPage(
        title = R.string.onboarding_page_3_title,
        description = R.string.onboarding_page_3_description,
        illustration = OnboardingIllustrationKind.SoundAndVideo,
    ),
    OnboardingPage(
        title = R.string.onboarding_page_4_title,
        description = R.string.onboarding_page_4_description,
        illustration = OnboardingIllustrationKind.SavedWork,
    ),
)
