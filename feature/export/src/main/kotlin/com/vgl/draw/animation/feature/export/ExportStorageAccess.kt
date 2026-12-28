package com.vgl.draw.animation.feature.export

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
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

/** The permission to save to the gallery, which only Android 8 and 9 need (spec export, KB-8). */
internal interface ExportStorageAccess {
    /** Whether an export can be saved now. */
    fun granted(): Boolean

    /** Opens the question of the system; the answer goes to [ExportStorageCallbacks.onAnswer]. */
    fun ask()

    /** Opens the page of the app in the settings; the return goes to [ExportStorageCallbacks.onSettingsReturn]. */
    fun openSettings()
}

internal class ExportStorageCallbacks(
    val onAnswer: (granted: Boolean, canAskAgain: Boolean) -> Unit,
    val onSettingsReturn: (granted: Boolean) -> Unit,
)

/**
 * The real [ExportStorageAccess]. The ads that show by themselves are held around each screen of the system
 * (docs/ops/ads-guide.md; null: `rememberAdSuppression`): [onBeforeLeaving] right before it opens, [onBack] first when
 * it is over. [sdkInt] is the version of Android, given by tests.
 */
@Composable
internal fun rememberExportStorageAccess(
    callbacks: ExportStorageCallbacks,
    sdkInt: Int = Build.VERSION.SDK_INT,
    onBeforeLeaving: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
): ExportStorageAccess {
    val context = LocalContext.current
    val activity = LocalActivity.current
    val suppression = rememberAdSuppression()
    val currentBefore by rememberUpdatedState(onBeforeLeaving ?: suppression::hold)
    val currentBack by rememberUpdatedState(onBack ?: suppression::release)
    val currentCallbacks by rememberUpdatedState(callbacks)
    // Saved: the activity may be built again while the settings are open, and the return is still told.
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    // Not saved: a second tap before the question covers the screen would be answered at once, as refused for good.
    var asking by remember { mutableStateOf(false) }
    val question = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        currentBack()
        asking = false
        // Refused, no explanation to show next time means refused for good.
        val canAskAgain = granted ||
            activity != null &&
            ActivityCompat.shouldShowRequestPermissionRationale(activity, PERMISSION)
        currentCallbacks.onAnswer(granted, canAskAgain)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (settingsOpen) {
            settingsOpen = false
            currentBack()
            currentCallbacks.onSettingsReturn(context.canSave(sdkInt))
        }
    }
    return remember(question, context, sdkInt) {
        object : ExportStorageAccess {
            override fun granted() = context.canSave(sdkInt)

            override fun ask() {
                if (asking) return
                asking = true
                currentBefore()
                try {
                    question.launch(PERMISSION)
                } catch (_: ActivityNotFoundException) {
                    // No screen for the question: the settings are the only way left.
                    currentBack()
                    asking = false
                    currentCallbacks.onAnswer(false, false)
                }
            }

            override fun openSettings() {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                    .setData(Uri.fromParts("package", context.packageName, null))
                currentBefore()
                try {
                    context.startActivity(intent)
                    settingsOpen = true
                } catch (_: ActivityNotFoundException) {
                    // Every phone has this page; without it "Export" still asks, and the message comes back.
                    currentBack()
                }
            }
        }
    }
}

private const val PERMISSION = Manifest.permission.WRITE_EXTERNAL_STORAGE

private fun Context.canSave(sdkInt: Int): Boolean = sdkInt >= Build.VERSION_CODES.Q ||
    ContextCompat.checkSelfPermission(this, PERMISSION) == PackageManager.PERMISSION_GRANTED
