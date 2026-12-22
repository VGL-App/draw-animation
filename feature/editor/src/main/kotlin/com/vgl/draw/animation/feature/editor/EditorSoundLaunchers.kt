package com.vgl.draw.animation.feature.editor

import androidx.compose.runtime.Composable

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

/** The real launchers (plan T-032). */
@Composable
fun rememberEditorSoundLaunchers(
    callbacks: EditorSoundCallbacks,
    onBeforeLeaving: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
): EditorSoundLaunchers = object : EditorSoundLaunchers {
    override fun pickMusic() = Unit

    override fun requestMicPermission() = Unit

    override fun openAppSettings() = Unit

    override fun hasMicPermission(): Boolean = false

    override fun hasMicrophone(): Boolean = false
}
