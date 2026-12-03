package com.vgl.draw.animation.feature.onboarding.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.mutablePreferencesOf
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DataStoreOnboardingRepositoryTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun markCompleted_thenNewInstanceReadsTrue() = runBlocking {
        val file = File(tempFolder.newFolder(), "test.preferences_pb")

        val firstScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val first = DataStoreOnboardingRepository(PreferenceDataStoreFactory.create(scope = firstScope) { file })
        // Control: nothing written yet.
        assertFalse(first.completed.first())
        first.markCompleted()
        assertTrue(first.completed.first())
        // One DataStore per file at a time: close the first one before opening the file again.
        firstScope.coroutineContext.job.cancelAndJoin()

        val secondScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val second = DataStoreOnboardingRepository(PreferenceDataStoreFactory.create(scope = secondScope) { file })
        assertTrue(second.completed.first())
        secondScope.coroutineContext.job.cancelAndJoin()
    }

    @Test
    fun readIOException_emitsFalseThenRecovers() = runTest {
        val repository = DataStoreOnboardingRepository(FlakyDataStore(failuresBeforeSuccess = 1, completed = true))
        assertEquals(listOf(false, true), repository.completed.take(2).toList())
    }
}

/** Fails to read [failuresBeforeSuccess] times, then serves a stored "completed" mark (a transient I/O error). */
private class FlakyDataStore(private var failuresBeforeSuccess: Int, completed: Boolean) : DataStore<Preferences> {
    // Raw key written here on purpose, not taken from the implementation: renaming it must turn tests red.
    private val stored = mutablePreferencesOf(booleanPreferencesKey("onboarding_completed") to completed)

    override val data: Flow<Preferences> = flow {
        if (failuresBeforeSuccess > 0) {
            failuresBeforeSuccess--
            throw IOException("transient read failure")
        }
        emit(stored)
    }

    override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences = transform(stored)
}
