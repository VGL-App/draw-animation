package com.vgl.draw.animation.feature.onboarding

import com.vgl.draw.animation.feature.onboarding.data.OnboardingRepository
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The "completed" mark in memory. [writes] counts the calls of [markCompleted]; with [failWrites] each call throws
 * [IOException]; with [writeGate] a call waits for the gate before it stores the mark and returns. [order] receives
 * "markCompleted" when a call returns, so a test reads what happened before and after.
 */
internal class FakeOnboardingRepository(completed: Boolean = false) : OnboardingRepository {
    val stored = MutableStateFlow(completed)
    var writes = 0
        private set
    var failWrites = false
    var writeGate: CompletableDeferred<Unit>? = null
    val order = mutableListOf<String>()

    override val completed: StateFlow<Boolean> = stored

    override suspend fun markCompleted() {
        writes++
        writeGate?.await()
        if (failWrites) throw IOException("disk full")
        stored.value = true
        order += "markCompleted"
    }
}
