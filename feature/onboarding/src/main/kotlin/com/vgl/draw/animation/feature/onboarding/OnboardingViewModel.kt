package com.vgl.draw.animation.feature.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.feature.onboarding.data.OnboardingRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.io.IOException
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The four onboarding pages (spec onboarding). The page lives here, not in the pager, so it survives a rotation and
 * each tap on "Next" moves exactly one page from the current value, however fast the taps come. The feature flag is
 * watched all along (ADR-0003): turned off while the pages show, the screen hands over to the project list without
 * marking onboarding as completed.
 */
@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val repository: OnboardingRepository,
    featureFlags: FeatureFlags,
    private val analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    private val page = MutableStateFlow(0)

    /** What was last written to the log about the state, so that a page change does not repeat it. */
    private var loggedState: String? = null

    /** True from the first handled "Start drawing": later taps are ignored. */
    private var finishing = false

    val uiState: StateFlow<OnboardingUiState> =
        combine(featureFlags.enabled(FeatureFlag.ONBOARDING), repository.completed, page) { enabled, completed, p ->
            when {
                !enabled -> {
                    logState("Skipped: flag off")
                    OnboardingUiState.Skip
                }

                completed -> {
                    logState("Skipped: already completed")
                    OnboardingUiState.Skip
                }

                else -> {
                    logState("Pages shown")
                    OnboardingUiState.Pages(p)
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), OnboardingUiState.Loading)

    private val effectChannel = Channel<OnboardingEffect>(Channel.BUFFERED)
    val effects: Flow<OnboardingEffect> = effectChannel.receiveAsFlow()

    init {
        // Collected for the whole life of the view model, not only while the screen is subscribed: a rotation
        // builds the screen again and must not log the page on screen a second time.
        uiState
            .filterIsInstance<OnboardingUiState.Pages>()
            .map { it.page }
            .distinctUntilChanged()
            .onEach { shown ->
                logger.info(LOG_TAG, "Page ${shown + 1} shown")
                analytics.log(AnalyticsEvent(EVENT_PAGE_VIEW, mapOf(PARAM_PAGE to "${shown + 1}")))
            }
            .launchIn(viewModelScope)
    }

    /** "Next": one page forward from the current value, never past the last page. */
    fun onNext() = page.update { min(it + 1, LAST_PAGE) }

    /** System Back on pages 2 to 4: one page back. */
    fun onBack() = page.update { max(it - 1, 0) }

    /** The user swiped and the pager came to rest on [page]. */
    fun onPageSettled(page: Int) {
        this.page.value = page.coerceIn(0, LAST_PAGE)
    }

    /**
     * "Start drawing" on the last page: stores the mark, then asks the route to open the project list. A write error
     * does not keep the user on the last page (spec onboarding, question 9).
     */
    fun onStartDrawing() {
        if (uiState.value != OnboardingUiState.Pages(LAST_PAGE)) return
        if (finishing) {
            logger.info(LOG_TAG, "Start drawing ignored: already finishing")
            return
        }
        finishing = true
        analytics.log(AnalyticsEvent(EVENT_COMPLETE))
        viewModelScope.launch {
            try {
                repository.markCompleted()
                logger.info(LOG_TAG, "Completed")
            } catch (e: IOException) {
                logger.error(LOG_TAG, "Not marked as completed", e)
            }
            effectChannel.send(OnboardingEffect.Finished)
        }
    }

    private fun logState(state: String) {
        if (loggedState == state) return
        loggedState = state
        logger.info(LOG_TAG, state)
    }

    internal companion object {
        const val EVENT_PAGE_VIEW = "onboarding_page_view"
        const val PARAM_PAGE = "page"
        const val EVENT_COMPLETE = "onboarding_complete"
        const val LOG_TAG = "Onboarding"
        private const val STOP_TIMEOUT_MILLIS = 5_000L
    }
}
