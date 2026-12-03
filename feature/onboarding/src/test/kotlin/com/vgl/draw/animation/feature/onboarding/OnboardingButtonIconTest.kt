package com.vgl.draw.animation.feature.onboarding

import org.junit.Assert.assertEquals
import org.junit.Test

class OnboardingButtonIconTest {
    @Test
    fun arrowOnFirstThreePages_brushOnLast() {
        for (page in 0 until LAST_PAGE) {
            assertEquals("page $page", OnboardingButtonIcon.Arrow, onboardingButtonIcon(page))
        }
        assertEquals(OnboardingButtonIcon.Brush, onboardingButtonIcon(LAST_PAGE))
    }
}
