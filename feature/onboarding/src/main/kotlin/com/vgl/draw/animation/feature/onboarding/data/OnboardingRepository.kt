package com.vgl.draw.animation.feature.onboarding.data

import kotlinx.coroutines.flow.Flow

/** Whether the user went through onboarding to the end ("Start drawing"). */
interface OnboardingRepository {
    val completed: Flow<Boolean>

    /** Throws [java.io.IOException] when the mark cannot be written. */
    suspend fun markCompleted()
}
