package com.vgl.draw.animation.feature.editor

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.vgl.draw.animation.core.ads.rememberAdSuppression

/**
 * The screens of the system the "Sound" sheet opens (plan T-032): the picker of audio files, the question of the
 * microphone permission and the settings of the app. The route takes them through a parameter, so tests answer by hand.
 */
interface EditorSoundLaunchers {
    /** Opens the system picker of audio files. */
    fun pickMusic()

    /** Asks the system for the microphone permission. */
    fun requestMicPermission()

    /** Opens the settings of the app, where the microphone can be allowed. */
    fun openAppSettings()

    /** Whether the app may use the microphone now. */
    fun hasMicPermission(): Boolean

    /** Whether the device has a microphone at all. */
    fun hasMicrophone(): Boolean
}

/**
 * Where the answers of [EditorSoundLaunchers] go: the uri of the file picked (null when the picker was closed), the
 * answer of the system about the microphone, the permission found back from the settings, a picker that could not
 * open ([onUnavailable]) and settings that could not open ([onSettingsUnavailable]).
 */
class EditorSoundCallbacks(
    val onMusicPicked: (uri: String?) -> Unit,
    val onMicResult: (granted: Boolean, canAskAgain: Boolean) -> Unit,
    val onSettingsReturn: (hasPermission: Boolean) -> Unit,
    val onUnavailable: () -> Unit,
    val onSettingsUnavailable: () -> Unit,
)

/**
 * The real launchers: the Storage Access Framework for audio files (no permission needed), the system question for
 * `RECORD_AUDIO`, and the details of the app in the settings. The ads that show by themselves are held around each
 * screen of the system (docs/ops/ads-guide.md; null: `rememberAdSuppression`): [onBeforeLeaving] right before it
 * opens, [onBack] on the first line of its answer, also when it could not open; for the settings, which answer
 * nothing, at the first `ON_RESUME` after they opened, with the permission read again for [callbacks]. Whether the
 * system can ask again is `shouldShowRequestPermissionRationale` right after a refusal: false then means refused for
 * good.
 */
@Composable
fun rememberEditorSoundLaunchers(
    callbacks: EditorSoundCallbacks,
    onBeforeLeaving: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
): EditorSoundLaunchers {
    val context = LocalContext.current
    val suppression = rememberAdSuppression()
    val currentBefore by rememberUpdatedState(onBeforeLeaving ?: suppression::hold)
    val currentBack by rememberUpdatedState(onBack ?: suppression::release)
    val currentCallbacks by rememberUpdatedState(callbacks)
    // Saved: the activity may be built again while the settings are open, and the return is still told.
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        currentBack()
        currentCallbacks.onMusicPicked(uri?.toString())
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        currentBack()
        val activity = context.findActivity()
        // Allowed, the question does not matter; refused, no explanation to show next time means refused for good.
        val canAskAgain = granted ||
            activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, Manifest.permission.RECORD_AUDIO)
        currentCallbacks.onMicResult(granted, canAskAgain)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (settingsOpen) {
            settingsOpen = false
            currentBack()
            currentCallbacks.onSettingsReturn(context.hasMic())
        }
    }
    return remember(pick, ask, context) {
        object : EditorSoundLaunchers {
            override fun pickMusic() = launch { pick.launch(arrayOf(AUDIO_TYPE)) }

            override fun requestMicPermission() = launch { ask.launch(Manifest.permission.RECORD_AUDIO) }

            override fun openAppSettings() {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null))
                currentBefore()
                try {
                    context.startActivity(intent)
                    settingsOpen = true
                } catch (e: ActivityNotFoundException) {
                    // Not the message of the picker: the settings are what did not open (plan T-032, review).
                    currentBack()
                    currentCallbacks.onSettingsUnavailable()
                }
            }

            override fun hasMicPermission(): Boolean = context.hasMic()

            override fun hasMicrophone(): Boolean =
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_MICROPHONE)

            private fun launch(start: () -> Unit) {
                currentBefore()
                try {
                    start()
                } catch (e: ActivityNotFoundException) {
                    // Released even when opening failed (docs/ops/ads-guide.md, leaving the app).
                    currentBack()
                    currentCallbacks.onUnavailable()
                }
            }
        }
    }
}

private const val AUDIO_TYPE = "audio/*"

private fun Context.hasMic(): Boolean =
    ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

/** The activity this context belongs to, null when none (a preview). */
internal fun Context.findActivity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
