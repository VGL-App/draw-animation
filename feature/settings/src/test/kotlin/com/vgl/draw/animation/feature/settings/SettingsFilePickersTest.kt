package com.vgl.draw.animation.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * The real [rememberSettingsFilePickers] (plan T-017, section 4): the intents of the two system pickers on the
 * activity's own registry, and the order of holding and releasing the ads that show by themselves (G-03, way 1) on a
 * [FakeResultRegistry].
 */
@RunWith(AndroidJUnit4::class)
class SettingsFilePickersTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val order = mutableListOf<String>()
    private val registry = FakeResultRegistry(order)
    private val registryOwner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
    }

    /** The pickers on the activity's registry, with the default ad suppression. */
    private fun realPickers(): SettingsFilePickers {
        lateinit var pickers: SettingsFilePickers
        composeRule.setContent {
            pickers = rememberSettingsFilePickers(
                onBackupFileCreated = { order += "result:$it" },
                onBackupFileOpened = { order += "result:$it" },
                onPickerUnavailable = { order += "unavailable" },
            )
        }
        composeRule.waitForIdle()
        return pickers
    }

    /** The pickers on [registry]; every step is written to [order]. */
    private fun recordedPickers(): SettingsFilePickers {
        lateinit var pickers: SettingsFilePickers
        composeRule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides registryOwner) {
                pickers = rememberSettingsFilePickers(
                    onBackupFileCreated = { order += "result:$it" },
                    onBackupFileOpened = { order += "result:$it" },
                    onPickerUnavailable = { order += "unavailable" },
                    onBeforePicker = { order += "hold" },
                    onPickerResult = { order += "release" },
                )
            }
        }
        composeRule.waitForIdle()
        return pickers
    }

    private fun startedIntent(): Intent {
        val started = shadowOf(composeRule.activity).nextStartedActivityForResult
        assertNotNull("a picker was started", started)
        return started.intent
    }

    @Test
    fun create_launchesCreateDocument() {
        val pickers = realPickers()
        composeRule.runOnIdle { pickers.createBackupFile(SUGGESTED_NAME) }
        val intent = startedIntent()
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, intent.action)
        assertEquals("application/octet-stream", intent.type)
        assertEquals(SUGGESTED_NAME, intent.getStringExtra(Intent.EXTRA_TITLE))
    }

    @Test
    fun open_launchesOpenDocument() {
        val pickers = realPickers()
        composeRule.runOnIdle { pickers.openBackupFile() }
        val intent = startedIntent()
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        val types = intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES).orEmpty().toList()
        assertTrue("type ${intent.type}, mime types $types", intent.type == "*/*" || "*/*" in types)
    }

    @Test
    fun create_holdsBeforeLaunchReleasesFirstInCallback() {
        val pickers = recordedPickers()
        registry.answer = FakeResultRegistry.Answer.Now(Uri.parse("content://t/1"))
        composeRule.runOnIdle { pickers.createBackupFile(SUGGESTED_NAME) }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "result:content://t/1"), order)

        order.clear()
        registry.answer = FakeResultRegistry.Answer.Now(null)
        composeRule.runOnIdle { pickers.createBackupFile(SUGGESTED_NAME) }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "result:null"), order)
    }

    @Test
    fun open_holdsBeforeLaunchReleasesFirstInCallback() {
        val pickers = recordedPickers()
        registry.answer = FakeResultRegistry.Answer.Now(Uri.parse("content://t/1"))
        composeRule.runOnIdle { pickers.openBackupFile() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "result:content://t/1"), order)

        order.clear()
        registry.answer = FakeResultRegistry.Answer.Now(null)
        composeRule.runOnIdle { pickers.openBackupFile() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "result:null"), order)
    }

    @Test
    fun launchFails_releasesAndReportsUnavailable() {
        val pickers = recordedPickers()
        registry.answer = FakeResultRegistry.Answer.Fail
        composeRule.runOnIdle { pickers.createBackupFile(SUGGESTED_NAME) }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "unavailable"), order)

        order.clear()
        composeRule.runOnIdle { pickers.openBackupFile() }
        composeRule.waitForIdle()
        assertEquals(listOf("hold", "launch", "release", "unavailable"), order)
    }

    private companion object {
        const val SUGGESTED_NAME = "Frameloop-backup-2026-11-21.frameloop"
    }
}
