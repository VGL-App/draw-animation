package com.vgl.draw.animation.feature.onboarding.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import java.io.IOException
import javax.inject.Inject
import kotlin.math.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen

/** The "completed" mark as one key of the app's shared DataStore; it goes away with the app's data. */
internal class DataStoreOnboardingRepository @Inject constructor(private val dataStore: DataStore<Preferences>) :
    OnboardingRepository {
    // A read error must never crash the screen or freeze it: read as "not completed", wait, then read again. A user
    // who completed onboarding may see it once more at that start (plan T-015, section 3.1).
    // Corrupted files are handled once for the whole app in :core:data (DataStoreModule).
    override val completed: Flow<Boolean> = dataStore.data
        .retryWhen { cause, attempt ->
            if (cause !is IOException) return@retryWhen false
            emit(emptyPreferences())
            delay(retryDelayMillis(attempt))
            true
        }
        .map { preferences -> preferences[COMPLETED_KEY] ?: false }
        .distinctUntilChanged()

    /** Throws [IOException] when the mark cannot be written; the view model goes on without it. */
    override suspend fun markCompleted() {
        dataStore.edit { preferences -> preferences[COMPLETED_KEY] = true }
    }

    private companion object {
        val COMPLETED_KEY = booleanPreferencesKey("onboarding_completed")
        const val MAX_RETRY_DELAY_MILLIS = 30_000L

        fun retryDelayMillis(attempt: Long): Long =
            min(1_000L shl attempt.coerceAtMost(5).toInt(), MAX_RETRY_DELAY_MILLIS)
    }
}
