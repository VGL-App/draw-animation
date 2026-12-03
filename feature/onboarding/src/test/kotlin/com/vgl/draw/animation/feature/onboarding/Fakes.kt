package com.vgl.draw.animation.feature.onboarding

import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.config.FeatureFlags
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Feature flags with [onboarding] for [FeatureFlag.ONBOARDING], changeable while a test runs; other flags off. */
internal class FakeFeatureFlags(onboarding: Boolean = true) : FeatureFlags {
    val onboarding = MutableStateFlow(onboarding)

    override fun enabled(flag: FeatureFlag): Flow<Boolean> =
        if (flag == FeatureFlag.ONBOARDING) onboarding else flowOf(false)
}

/** Keeps every analytics event logged, in order. */
internal class RecordingAnalytics : Analytics {
    private val recorded = mutableListOf<AnalyticsEvent>()

    val events: List<AnalyticsEvent> get() = synchronized(recorded) { recorded.toList() }

    override fun log(event: AnalyticsEvent) {
        synchronized(recorded) { recorded += event }
    }
}
