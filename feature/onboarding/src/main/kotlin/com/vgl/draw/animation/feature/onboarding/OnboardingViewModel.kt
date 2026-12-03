package com.vgl.draw.animation.feature.onboarding

import androidx.lifecycle.ViewModel
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.feature.onboarding.data.OnboardingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

// Skeleton of the test step (T-015): replaced by the real implementation in the code commit.
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    @Suppress("unused") private val repository: OnboardingRepository,
    @Suppress("unused") featureFlags: FeatureFlags,
    @Suppress("unused") private val analytics: Analytics,
    @Suppress("unused") private val logger: AppLogger,
) : ViewModel() {
    val uiState: StateFlow<OnboardingUiState> = MutableStateFlow(OnboardingUiState.Loading)

    val effects: Flow<OnboardingEffect> = emptyFlow()

    fun onNext() = Unit

    fun onBack() = Unit

    fun onPageSettled(page: Int) = Unit

    fun onStartDrawing() = Unit

    internal companion object {
        const val EVENT_PAGE_VIEW = "onboarding_page_view"
        const val PARAM_PAGE = "page"
        const val EVENT_COMPLETE = "onboarding_complete"
        const val LOG_TAG = "Onboarding"
    }
}
