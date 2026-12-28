package com.vgl.draw.animation.feature.export

import android.Manifest
import android.app.Application
import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/** The real [rememberExportStorageAccess] as on Android 9 (plan T-047, section 4). */
@RunWith(AndroidJUnit4::class)
class ExportStorageAccessTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val application: Application get() = ApplicationProvider.getApplicationContext()
    private val order = mutableListOf<String>()
    private lateinit var access: ExportStorageAccess

    /** What the user answers; null: the question stays open. */
    private var answer: Boolean? = null
    private var launchFails = false
    private val registry = object : ActivityResultRegistry(), ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry get() = this

        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            check(contract is ActivityResultContracts.RequestPermission) { "not the permission question" }
            if (launchFails) throw ActivityNotFoundException()
            order += "ask:$input"
            answer?.let { dispatchResult(requestCode, it) }
        }
    }
    private val tester = StateRestorationTester(composeRule)

    /** The version of Android the access is told. */
    private var sdk by mutableIntStateOf(28)

    private fun show(sdkInt: Int = 28) {
        sdk = sdkInt
        tester.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registry) {
                access = rememberExportStorageAccess(
                    ExportStorageCallbacks(
                        onAnswer = { granted, canAskAgain -> order += "answer:$granted,$canAskAgain" },
                        onSettingsReturn = { order += "settings:$it" },
                    ),
                    sdkInt = sdk,
                    onBeforeLeaving = { order += "hold" },
                    onBack = { order += "release" },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun ask(): List<String> {
        order.clear()
        composeRule.runOnIdle { access.ask() }
        composeRule.waitForIdle()
        return order.toList()
    }

    private fun setRationale(shown: Boolean) =
        shadowOf(application.packageManager).setShouldShowRequestPermissionRationale(PERMISSION, shown)

    @Test
    fun granted_followsThePhone_onAndroid9() {
        show()
        shadowOf(application).denyPermissions(PERMISSION)
        assertFalse(access.granted())
        shadowOf(application).grantPermissions(PERMISSION)
        assertTrue(access.granted())
    }

    @Test
    fun granted_withoutPermission_fromAndroid10() {
        shadowOf(application).denyPermissions(PERMISSION)
        show(sdkInt = 29)
        assertTrue(access.granted())
        // Control: the same phone as Android 9.
        sdk = 28
        composeRule.waitForIdle()
        assertFalse(access.granted())
    }

    @Test
    fun ask_holdsAds_andTellsWhetherItCanAskAgain() {
        show()
        answer = true
        assertEquals(listOf("hold", "ask:$PERMISSION", "release", "answer:true,true"), ask())
        answer = false
        setRationale(true)
        assertEquals(listOf("hold", "ask:$PERMISSION", "release", "answer:false,true"), ask())
        setRationale(false)
        assertEquals(listOf("hold", "ask:$PERMISSION", "release", "answer:false,false"), ask())
    }

    /** The system answers a second question at once, as refused, while the first is still open. */
    @Test
    fun ask_twice_onlyOneQuestion() {
        show()
        answer = null
        assertEquals(listOf("hold", "ask:$PERMISSION"), ask())
        assertEquals(emptyList<String>(), ask())
    }

    @Test
    fun ask_noScreen_releasesTheAds() {
        show()
        launchFails = true
        assertEquals(listOf("hold", "release", "answer:false,false"), ask())
        launchFails = false
        answer = true
        assertEquals(listOf("hold", "ask:$PERMISSION", "release", "answer:true,true"), ask())
    }

    private fun leaveAndReturn() {
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
    }

    /** Also when the screen is built again while the settings are open. */
    @Test
    fun settings_openThePageOfTheApp_andTellTheReturnOnce() {
        show()
        shadowOf(application).denyPermissions(PERMISSION)
        composeRule.runOnIdle { access.openSettings() }
        composeRule.waitForIdle()
        val started = shadowOf(composeRule.activity).nextStartedActivity
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
        assertEquals(Uri.fromParts("package", application.packageName, null), started.data)
        assertEquals(listOf("hold"), order)

        shadowOf(application).grantPermissions(PERMISSION)
        tester.emulateSavedInstanceStateRestore()
        leaveAndReturn()
        assertEquals(listOf("hold", "release", "settings:true"), order)
        leaveAndReturn()
        assertEquals(listOf("hold", "release", "settings:true"), order)
    }

    @Test
    fun settings_missing_releasesTheAds() {
        show()
        shadowOf(application).checkActivities(true)
        composeRule.runOnIdle { access.openSettings() }
        composeRule.waitForIdle()
        leaveAndReturn()
        assertEquals(listOf("hold", "release"), order)
    }

    private companion object {
        const val PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE
    }
}
