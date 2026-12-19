package com.vgl.draw.animation.feature.editor

import androidx.compose.runtime.Composable

/** The rewarded ad that opens layers 6 to 10 of the open project (spec editor, KB-7). */
internal class LayerUnlock(val adRequired: Boolean? = false, val start: () -> Unit)

// Empty frame of step 3 (plan T-028): replaced by the real one at step 4.
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun rememberLayerUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): LayerUnlock =
    LayerUnlock {}

@Composable
internal fun LayerUnlockBody() = Unit
