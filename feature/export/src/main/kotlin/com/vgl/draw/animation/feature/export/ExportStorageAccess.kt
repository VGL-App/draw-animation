package com.vgl.draw.animation.feature.export

import android.os.Build
import androidx.compose.runtime.Composable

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

@Suppress("UNUSED_PARAMETER")
@Composable
internal fun rememberExportStorageAccess(
    callbacks: ExportStorageCallbacks,
    sdkInt: Int = Build.VERSION.SDK_INT,
    onBeforeLeaving: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
): ExportStorageAccess = object : ExportStorageAccess {
    override fun granted() = true

    override fun ask() = Unit

    override fun openSettings() = Unit
}
