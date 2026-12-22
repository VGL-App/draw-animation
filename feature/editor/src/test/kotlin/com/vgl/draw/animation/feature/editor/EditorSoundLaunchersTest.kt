package com.vgl.draw.animation.feature.editor

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * The real [rememberEditorSoundLaunchers] (plan T-032, section 4): the intents and the permission question on the
 * activity's own registry, the permission as Robolectric's application grants it, and the order of holding and
 * releasing the ads that show by themselves (docs/ops/ads-guide.md) on a [SoundResultRegistry].
 */
@RunWith(AndroidJUnit4::class)
class EditorSoundLaunchersTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val order = mutableListOf<String>()
    private val registry = SoundResultRegistry(order)
    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
    }

    private val callbacks = EditorSoundCallbacks(
        onMusicPicked = { order += "music:$it" },
        onMicResult = { granted, canAskAgain -> order += "mic:$granted,$canAskAgain" },
        onSettingsReturn = { order += "settings:$it" },
        onUnavailable = { order += "unavailable" },
        onSettingsUnavailable = { order += "settingsUnavailable" },
    )

    private fun realLaunchers(): EditorSoundLaunchers {
        lateinit var launchers: EditorSoundLaunchers
        composeRule.setContent { launchers = rememberEditorSoundLaunchers(callbacks) }
        composeRule.waitForIdle()
        return launchers
    }

    private fun recordedLaunchers(): EditorSoundLaunchers {
        lateinit var launchers: EditorSoundLaunchers
        composeRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                launchers = rememberEditorSoundLaunchers(
                    callbacks,
                    onBeforeLeaving = { order += "hold" },
                    onBack = { order += "release" },
                )
            }
        }
        composeRule.waitForIdle()
        return launchers
    }

    private val application: Application get() = ApplicationProvider.getApplicationContext()

    @Test
    fun pickMusic_launchesOpenDocument_forAudio() {
        val launchers = realLaunchers()
        composeRule.runOnIdle { launchers.pickMusic() }
        val started = shadowOf(composeRule.activity).nextStartedActivityForResult
        assertNotNull("a picker was started", started)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, started.intent.action)
        val types = started.intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES).orEmpty().toList()
        assertTrue("type ${started.intent.type}, mime types $types", "audio/*" in types)
    }

    @Test
    fun requestMic_asksForRecordAudio() {
        val launchers = realLaunchers()
        composeRule.runOnIdle { launchers.requestMicPermission() }
        val asked = shadowOf(composeRule.activity).lastRequestedPermission
        assertNotNull("the permission was asked", asked)
        assertEquals(listOf(Manifest.permission.RECORD_AUDIO), asked.requestedPermissions.toList())
    }

    @Test
    fun hasMicrophone_followsTheDevice() {
        val launchers = realLaunchers()
        shadowOf(application.packageManager).setSystemFeature(PackageManager.FEATURE_MICROPHONE, false)
        assertFalse(launchers.hasMicrophone())
        shadowOf(application.packageManager).setSystemFeature(PackageManager.FEATURE_MICROPHONE, true)
        assertTrue(launchers.hasMicrophone())
    }

    @Test
    fun hasMicPermission_followsTheDevice() {
        val launchers = realLaunchers()
        shadowOf(application).denyPermissions(Manifest.permission.RECORD_AUDIO)
        assertFalse(launchers.hasMicPermission())
        shadowOf(application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        assertTrue(launchers.hasMicPermission())
    }

    @Test
    fun openAppSettings_opensTheDetailsOfTheApp() {
        val launchers = realLaunchers()
        composeRule.runOnIdle { launchers.openAppSettings() }
        val started = shadowOf(application).nextStartedActivity ?: shadowOf(composeRule.activity).nextStartedActivity
        assertNotNull("settings were started", started)
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, started.action)
        assertEquals(Uri.fromParts("package", application.packageName, null), started.data)
    }

    @Test
    fun pickMusic_holdsBeforeLaunch_releasesFirstInCallback() {
        val launchers = recordedLaunchers()
        registry.answer = SoundResultRegistry.Answer.Now(Uri.parse("content://t/1"))
        composeRule.runOnIdle { launchers.pickMusic() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "music:content://t/1"), order)

        order.clear()
        registry.answer = SoundResultRegistry.Answer.Now(null)
        composeRule.runOnIdle { launchers.pickMusic() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "music:null"), order)
    }

    @Test
    fun pickMusic_noPicker_releasesAndSaysUnavailable() {
        val launchers = recordedLaunchers()
        registry.answer = SoundResultRegistry.Answer.Fail
        composeRule.runOnIdle { launchers.pickMusic() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "unavailable"), order)
    }

    @Test
    fun requestMic_holdsAroundTheQuestion_andTellsWhetherItCanAskAgain() {
        val launchers = recordedLaunchers()
        registry.answer = SoundResultRegistry.Answer.Granted(true)
        composeRule.runOnIdle { launchers.requestMicPermission() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "mic:true,true"), order)

        // Refused, and the system would explain next time: it can ask again.
        order.clear()
        shadowOf(application.packageManager)
            .setShouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO, true)
        registry.answer = SoundResultRegistry.Answer.Granted(false)
        composeRule.runOnIdle { launchers.requestMicPermission() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "mic:false,true"), order)

        // Refused for good: no explanation any more.
        order.clear()
        shadowOf(application.packageManager)
            .setShouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO, false)
        composeRule.runOnIdle { launchers.requestMicPermission() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "mic:false,false"), order)
    }

    @Test
    fun openAppSettings_noSettings_releasesAndSaysSettingsUnavailable() {
        val launchers = recordedLaunchers()
        // No activity answers the intent: startActivity throws ActivityNotFoundException, as on a device without it.
        shadowOf(application).checkActivities(true)
        composeRule.runOnIdle { launchers.openAppSettings() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "release", "settingsUnavailable"), order)
        // Nothing more when the app comes back: the settings never opened.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "release", "settingsUnavailable"), order)
    }

    /**
     * The activity is built again while the settings are open (a rotation, the dark theme): the return is still
     * reported, so the card "Microphone is off" goes (review of RUN-20261221-01, point 4).
     */
    @Test
    fun openAppSettings_screenRestoredMeanwhile_stillReportsTheReturn() {
        val tester = StateRestorationTester(composeRule)
        lateinit var launchers: EditorSoundLaunchers
        tester.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                launchers = rememberEditorSoundLaunchers(
                    callbacks,
                    onBeforeLeaving = { order += "hold" },
                    onBack = { order += "release" },
                )
            }
        }
        shadowOf(application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        composeRule.runOnIdle { launchers.openAppSettings() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold"), order)

        tester.emulateSavedInstanceStateRestore()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "release", "settings:true"), order)
    }

    @Test
    fun openAppSettings_holds_releasesOnReturn_once() {
        val launchers = recordedLaunchers()
        shadowOf(application).grantPermissions(Manifest.permission.RECORD_AUDIO)
        composeRule.runOnIdle { launchers.openAppSettings() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold"), order)

        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "release", "settings:true"), order)

        // Another trip to the background without the settings: nothing more.
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "release", "settings:true"), order)
    }
}

/**
 * An [ActivityResultRegistry] that answers by hand (plan T-032): "launch" in [order] at each launch, then [answer]:
 * a uri for the picker, a boolean for the permission, or [ActivityNotFoundException] as when no app can open it.
 */
class SoundResultRegistry(private val order: MutableList<String>) : ActivityResultRegistry() {
    var answer: Answer = Answer.Hold

    sealed interface Answer {
        data object Hold : Answer

        data class Now(val uri: Uri?) : Answer

        data class Granted(val granted: Boolean) : Answer

        data object Fail : Answer
    }

    override fun <I, O> onLaunch(
        requestCode: Int,
        contract: ActivityResultContract<I, O>,
        input: I,
        options: ActivityOptionsCompat?,
    ) {
        order += "launch"
        when (val current = answer) {
            Answer.Hold -> Unit
            is Answer.Now -> if (current.uri != null) {
                dispatchResult(requestCode, Activity.RESULT_OK, Intent().setData(current.uri))
            } else {
                dispatchResult(requestCode, Activity.RESULT_CANCELED, null)
            }
            is Answer.Granted -> {
                check(contract is ActivityResultContracts.RequestPermission) { "not the permission question" }
                dispatchResult(requestCode, current.granted)
            }
            Answer.Fail -> throw ActivityNotFoundException("no picker")
        }
    }
}
