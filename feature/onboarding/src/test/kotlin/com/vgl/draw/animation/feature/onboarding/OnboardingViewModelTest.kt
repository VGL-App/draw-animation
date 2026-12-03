package com.vgl.draw.animation.feature.onboarding

import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.onboarding.OnboardingUiState.Pages
import com.vgl.draw.animation.feature.onboarding.OnboardingUiState.Skip
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeOnboardingRepository()
    private val flags = FakeFeatureFlags(onboarding = true)
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private fun viewModel(repository: FakeOnboardingRepository = this.repository) = OnboardingViewModel(
        repository = repository,
        featureFlags = flags,
        analytics = analytics,
        logger = logger,
    )

    /** Collects the state as the screen does, so the WhileSubscribed state flow runs. */
    private fun TestScope.subscribe(viewModel: OnboardingViewModel): Job =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }

    /** Collects the effects of [viewModel] into a list. */
    private fun TestScope.effectsOf(viewModel: OnboardingViewModel): List<OnboardingEffect> {
        val effects = mutableListOf<OnboardingEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.collect { effects += it } }
        return effects
    }

    private fun pageView(page: Int) =
        AnalyticsEvent(OnboardingViewModel.EVENT_PAGE_VIEW, mapOf(OnboardingViewModel.PARAM_PAGE to "$page"))

    private fun completeEvents() = analytics.events.filter { it.name == OnboardingViewModel.EVENT_COMPLETE }

    @Test
    fun flagOnNotCompleted_showsFirstPage() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        assertEquals(Pages(0), viewModel.uiState.value)
    }

    @Test
    fun next_movesOnePage_upToLast() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        val seen = (1..4).map {
            viewModel.onNext()
            viewModel.uiState.value
        }
        assertEquals(listOf(Pages(1), Pages(2), Pages(3), Pages(3)), seen)
    }

    @Test
    fun back_movesOnePage_notBelowFirst() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        viewModel.onNext()
        viewModel.onNext()
        assertEquals(Pages(2), viewModel.uiState.value)
        val seen = (1..3).map {
            viewModel.onBack()
            viewModel.uiState.value
        }
        assertEquals(listOf(Pages(1), Pages(0), Pages(0)), seen)
    }

    @Test
    fun startDrawing_marksCompletedThenFinishes() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        val effects = effectsOf(viewModel)
        repeat(3) { viewModel.onNext() }
        val gate = CompletableDeferred<Unit>()
        repository.writeGate = gate

        viewModel.onStartDrawing()
        // The write has started and not returned yet: no Finished before the mark is stored.
        assertEquals(1, repository.writes)
        assertEquals(emptyList<OnboardingEffect>(), effects)

        gate.complete(Unit)
        assertEquals(listOf(OnboardingEffect.Finished), effects)
        assertEquals(listOf("markCompleted"), repository.order)
        assertEquals(1, repository.writes)
    }

    @Test
    fun startDrawing_onOtherPage_ignored() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        val effects = effectsOf(viewModel)
        viewModel.onNext()
        assertEquals(Pages(1), viewModel.uiState.value)

        viewModel.onStartDrawing()
        assertEquals(0, repository.writes)
        assertEquals(emptyList<OnboardingEffect>(), effects)
        assertEquals(emptyList<AnalyticsEvent>(), completeEvents())
    }

    @Test
    fun startDrawingTwice_finishesOnce() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        val effects = effectsOf(viewModel)
        repeat(3) { viewModel.onNext() }
        // The first write is still running when the second tap comes.
        val gate = CompletableDeferred<Unit>()
        repository.writeGate = gate

        viewModel.onStartDrawing()
        viewModel.onStartDrawing()
        gate.complete(Unit)
        viewModel.onStartDrawing()

        assertEquals(1, repository.writes)
        assertEquals(listOf(OnboardingEffect.Finished), effects)
    }

    @Test
    fun markCompletedFails_stillFinishes_logsError() = runTest {
        repository.failWrites = true
        val viewModel = viewModel()
        subscribe(viewModel)
        val effects = effectsOf(viewModel)
        repeat(3) { viewModel.onNext() }

        viewModel.onStartDrawing()

        assertEquals(listOf(OnboardingEffect.Finished), effects)
        val errors = logger.entries.filter { it.level == LogLevel.ERROR }
        assertEquals(1, errors.size)
        assertEquals("Onboarding", errors.single().tag)
    }

    @Test
    fun newViewModel_startsAtFirstPage() = runTest {
        val first = viewModel()
        subscribe(first)
        first.onNext()
        first.onNext()
        assertEquals(Pages(2), first.uiState.value)

        val second = viewModel()
        subscribe(second)
        assertEquals(Pages(0), second.uiState.value)
    }

    @Test
    fun completed_skips() = runTest {
        // Control: the same flag with nothing stored shows the pages.
        val control = viewModel()
        subscribe(control)
        assertEquals(Pages(0), control.uiState.value)

        val completedViewModel = viewModel(FakeOnboardingRepository(completed = true))
        subscribe(completedViewModel)
        assertEquals(Skip, completedViewModel.uiState.value)
    }

    @Test
    fun flagOff_skips_doesNotWrite() = runTest {
        flags.onboarding.value = false
        val viewModel = viewModel()
        subscribe(viewModel)
        assertEquals(Skip, viewModel.uiState.value)
        viewModel.onStartDrawing()
        assertEquals(0, repository.writes)
    }

    @Test
    fun flagTurnsOffWhileShown_skips_doesNotWrite() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        viewModel.onNext()
        viewModel.onNext()
        assertEquals(Pages(2), viewModel.uiState.value)

        flags.onboarding.value = false
        assertEquals(Skip, viewModel.uiState.value)
        assertEquals(0, repository.writes)
        assertEquals(emptyList<AnalyticsEvent>(), completeEvents())
    }

    @Test
    fun flagOffThenOnNewStart_showsFirstPage() = runTest {
        flags.onboarding.value = false
        val first = viewModel()
        subscribe(first)
        assertEquals(Skip, first.uiState.value)
        assertEquals(0, repository.writes)

        flags.onboarding.value = true
        val second = viewModel()
        subscribe(second)
        assertEquals(Pages(0), second.uiState.value)
    }

    @Test
    fun pageView_loggedOnEachPageShown() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        assertEquals(listOf(pageView(1)), analytics.events)

        viewModel.onNext()
        viewModel.onBack()
        viewModel.onPageSettled(0)

        assertEquals(listOf(pageView(1), pageView(2), pageView(1)), analytics.events)
    }

    @Test
    fun pageView_notRepeatedWhenUiResubscribes() = runTest {
        val viewModel = viewModel()
        val first = subscribe(viewModel)
        viewModel.onNext()
        assertEquals(listOf(pageView(1), pageView(2)), analytics.events)

        first.cancel()
        subscribe(viewModel)
        assertEquals(Pages(1), viewModel.uiState.value)
        assertEquals(listOf(pageView(1), pageView(2)), analytics.events)
    }

    @Test
    fun skip_logsNoPageView() = runTest {
        val completedViewModel = viewModel(FakeOnboardingRepository(completed = true))
        subscribe(completedViewModel)
        assertEquals(Skip, completedViewModel.uiState.value)

        flags.onboarding.value = false
        val flagOffViewModel = viewModel()
        subscribe(flagOffViewModel)
        assertEquals(Skip, flagOffViewModel.uiState.value)

        assertEquals(emptyList<AnalyticsEvent>(), analytics.events)
    }

    @Test
    fun startDrawing_logsCompleteOnce() = runTest {
        val viewModel = viewModel()
        subscribe(viewModel)
        repeat(3) { viewModel.onNext() }

        viewModel.onStartDrawing()
        viewModel.onStartDrawing()

        assertEquals(listOf(AnalyticsEvent(OnboardingViewModel.EVENT_COMPLETE)), completeEvents())
        assertTrue(completeEvents().single().params.isEmpty())
    }
}
