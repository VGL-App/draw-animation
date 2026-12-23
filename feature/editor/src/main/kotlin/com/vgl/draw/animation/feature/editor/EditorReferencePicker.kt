package com.vgl.draw.animation.feature.editor

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import com.vgl.draw.animation.core.ads.rememberAdSuppression

/**
 * Opens the system photo picker for one photo or video (spec editor, KB-12; plan T-036): it needs no permission, on any
 * version. [onPicked] gets the uri, null when the picker was closed; [onUnavailable] when none could open. The ads
 * that show by themselves are held around it, as around the file picker of "Sound" ([rememberEditorSoundLaunchers]).
 */
@Composable
fun rememberReferencePicker(
    onPicked: (uri: String?) -> Unit,
    onUnavailable: () -> Unit,
    onBeforeLeaving: (() -> Unit)? = null,
    onBack: (() -> Unit)? = null,
): () -> Unit {
    val suppression = rememberAdSuppression()
    val currentBefore by rememberUpdatedState(onBeforeLeaving ?: suppression::hold)
    val currentBack by rememberUpdatedState(onBack ?: suppression::release)
    val currentPicked by rememberUpdatedState(onPicked)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        currentBack()
        currentPicked(uri?.toString())
    }
    return {
        currentBefore()
        try {
            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
        } catch (e: ActivityNotFoundException) {
            currentBack()
            onUnavailable()
        }
    }
}
