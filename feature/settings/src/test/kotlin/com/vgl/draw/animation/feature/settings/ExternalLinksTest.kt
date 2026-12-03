package com.vgl.draw.animation.feature.settings

import android.app.Application
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** The two links of the "About" group and the version row (spec settings, KB-8). */
@RunWith(AndroidJUnit4::class)
class ExternalLinksTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()

    @Test
    fun privacyPolicy_opensAddress() {
        assertTrue(openLink(activity, PRIVACY_POLICY_URL))
        val intent = shadowOf(application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://studio.vgl.io.vn/privacy-policy", intent.dataString)
        assertNull(intent.`package`)
    }

    @Test
    fun rate_opensPlayPage() {
        assertTrue(openRatePage(activity))
        val intent = shadowOf(application).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("https://play.google.com/store/apps/details?id=com.vgl.draw.animation", intent.dataString)
        assertEquals("com.android.vending", intent.`package`)
        // One page only: Google Play opened, so the browser is not tried.
        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun rate_withoutPlay_opensBrowser() {
        shadowOf(application).checkActivities(true)
        // Control: with nothing to open the page, nothing opens.
        assertFalse(openRatePage(activity))
        assertNull(shadowOf(application).nextStartedActivity)

        // A browser, no Google Play.
        val browserIntent = Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_URL))
        val browser = ResolveInfo().apply {
            activityInfo = ActivityInfo().apply {
                packageName = "com.example.browser"
                name = "com.example.browser.Main"
            }
        }
        shadowOf(application.packageManager).addResolveInfoForIntent(browserIntent, browser)
        assertTrue(openRatePage(activity))
        val intent = shadowOf(application).nextStartedActivity
        assertEquals(PLAY_STORE_URL, intent.dataString)
        assertNull(intent.`package`)
    }

    @Test
    fun version_isInstalledVersion() {
        val info = shadowOf(application.packageManager).getInternalMutablePackageInfo(application.packageName)
        info.versionName = "9.8.7"
        assertEquals("9.8.7", appVersionName(activity))
        // Control: another installed version gives another text.
        info.versionName = "1.2.3"
        assertEquals("1.2.3", appVersionName(activity))
    }
}
