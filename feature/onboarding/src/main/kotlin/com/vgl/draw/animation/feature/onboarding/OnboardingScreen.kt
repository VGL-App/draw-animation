package com.vgl.draw.animation.feature.onboarding

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.NativeStepAd

/** Test tags of the onboarding screen; the device scenarios read the same ids. */
object OnboardingTestTags {
    const val SCREEN = "onboarding_screen"
    const val CONTENT = "onboarding_content"
    const val PAGER = "onboarding_pager"
    const val PAGE_INDICATOR = "onboarding_page_indicator"
    const val AD_FRAME = "onboarding_ad_frame"
    const val BUTTON = "onboarding_button"

    fun title(page: Int): String = "onboarding_title_$page"

    fun illustration(page: Int): String = "onboarding_illustration_$page"
}

/** The icon before the label of the bottom button. */
internal enum class OnboardingButtonIcon { Arrow, Brush }

// Skeleton of the test step (T-015): replaced by the real implementation in the code commit.
internal fun onboardingButtonIcon(@Suppress("unused") page: Int): OnboardingButtonIcon = OnboardingButtonIcon.Arrow

@Composable
fun OnboardingRoute(onFinished: () -> Unit, viewModel: OnboardingViewModel = hiltViewModel()) = Unit

@Composable
fun OnboardingScreen(
    page: Int,
    adAllowed: Boolean,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onPageSettled: (Int) -> Unit,
    onStartDrawing: () -> Unit,
    modifier: Modifier = Modifier,
    stepAd: @Composable (step: Int, modifier: Modifier) -> Unit = { step, m ->
        NativeStepAd(AdPlacement.NATIVE_ONBOARDING, step = step, modifier = m)
    },
) {
    Box(modifier)
}
