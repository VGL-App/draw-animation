package com.vgl.draw.animation.feature.editor

import androidx.compose.runtime.Composable

/**
 * The rewarded ad that opens the effect packs (spec editor, KB-14; plan T-034). [adRequired]: true when a tap on a
 * locked pack would ask for an ad now, false when it would run at once, null while the gate is not known yet (R-08:
 * never guessed). [start] is called by "Watch ad" of the invite card.
 */
internal class SoundPackUnlock(val adRequired: Boolean?, val start: () -> Unit)

/** Skeleton of plan T-034: not built yet. */
@Composable
@Suppress("UNUSED_PARAMETER")
internal fun rememberSoundPackUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): SoundPackUnlock =
    SoundPackUnlock(adRequired = null, start = {})
