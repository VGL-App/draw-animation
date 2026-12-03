package com.vgl.draw.animation.feature.onboarding.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

// Skeleton of the test step (T-015): replaced by the real implementation in the code commit.
internal class DataStoreOnboardingRepository @Inject constructor(
    @Suppress("unused") private val dataStore: DataStore<Preferences>,
) : OnboardingRepository {
    override val completed: Flow<Boolean> = flowOf(false)

    override suspend fun markCompleted() = Unit
}
