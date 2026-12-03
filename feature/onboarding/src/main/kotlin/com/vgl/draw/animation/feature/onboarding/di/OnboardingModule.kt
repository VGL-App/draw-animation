package com.vgl.draw.animation.feature.onboarding.di

import com.vgl.draw.animation.feature.onboarding.data.DataStoreOnboardingRepository
import com.vgl.draw.animation.feature.onboarding.data.OnboardingRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
internal abstract class OnboardingModule {
    @Binds
    abstract fun bindOnboardingRepository(impl: DataStoreOnboardingRepository): OnboardingRepository
}
