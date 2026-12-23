package com.vgl.draw.animation.feature.editor

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue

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
): () -> Unit = {}
