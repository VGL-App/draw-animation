package com.vgl.draw.animation.feature.onboarding

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.vgl.draw.animation.core.ads.NativeAdAssets
import com.vgl.draw.animation.core.ads.NativeAdCard
import com.vgl.draw.animation.core.ads.NativeAdSize
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Screenshot tests (Roborazzi), named after the design images in docs/features/onboarding/design/screens/; the texts
 * of the design are English. Tests have no ads controller, so the step card is a fake [NativeAdCard] with the
 * placeholder texts of the design, passed through `stepAd`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingScreenScreenshotTest {
    @Test
    fun page1_light() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-1_light.png") {
            Screen(page = 0, dark = false)
        }
    }

    @Test
    fun page1_dark() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-1_dark.png") {
            Screen(page = 0, dark = true)
        }
    }

    @Test
    fun page2_light() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-2_light.png") {
            Screen(page = 1, dark = false)
        }
    }

    @Test
    fun page2_dark() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-2_dark.png") {
            Screen(page = 1, dark = true)
        }
    }

    @Test
    fun page3_light() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-3_light.png") {
            Screen(page = 2, dark = false)
        }
    }

    @Test
    fun page3_dark() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-3_dark.png") {
            Screen(page = 2, dark = true)
        }
    }

    @Test
    fun page4_light() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-4_light.png") {
            Screen(page = 3, dark = false)
        }
    }

    @Test
    fun page4_dark() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-4_dark.png") {
            Screen(page = 3, dark = true)
        }
    }

    @Test
    fun page1NoAd_light() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-1-no-ad_light.png") {
            Screen(page = 0, dark = false, adAllowed = false)
        }
    }

    @Test
    fun page1NoAd_dark() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-1-no-ad_dark.png") {
            Screen(page = 0, dark = true, adAllowed = false)
        }
    }

    /** The low frame with the card, on the page with the longest description. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun page2_small() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-2_small.png") {
            Screen(page = 1, dark = false)
        }
    }

    /** The low frame at the largest font scale, with the card (270 dp): the button stays on screen. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun page4_fontScale2_small() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-4_fontscale2_small.png") {
            Screen(page = 3, dark = false, fontScale = 2f)
        }
    }

    /** The unfolded foldable (ADR-0020): one column of at most 411 dp, centered. */
    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun page1_unfolded() {
        captureRoboImage("src/test/screenshots/OnboardingScreen_page-1_unfolded.png") {
            Screen(page = 0, dark = false)
        }
    }

    @Composable
    private fun Screen(page: Int, dark: Boolean, adAllowed: Boolean = true, fontScale: Float = 1f) {
        Scaled(fontScale) {
            AppTheme(darkTheme = dark) {
                OnboardingScreen(
                    page = page,
                    adAllowed = adAllowed,
                    onNext = {},
                    onBack = {},
                    onPageSettled = {},
                    onStartDrawing = {},
                    stepAd = { _, modifier -> NativeAdCard(adAssets, NativeAdSize.STEP, modifier) },
                )
            }
        }
    }

    @Composable
    private fun Scaled(fontScale: Float, content: @Composable () -> Unit) {
        val base = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale), content = content)
    }

    // The placeholder texts of the ad in the design (context/, frame "NativeAdMedium").
    private val adAssets = NativeAdAssets(
        headline = "Sponsored app name",
        advertiser = "Advertiser",
        body = null,
        callToAction = "Install",
        icon = null,
        hasMedia = true,
    )
}
