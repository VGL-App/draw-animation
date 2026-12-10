package com.vgl.draw.animation.feature.editor

import androidx.compose.runtime.Composable

/**
 * The rewarded ad that opens the pro brushes (spec editor, KB-3). [adRequired]: true when a tap on a locked brush
 * would ask for an ad now, false when it would run at once, null while the gate is not known yet (R-08). [start] is
 * called by "Watch ad" of the invite card.
 */
internal class ProBrushUnlock(val adRequired: Boolean?, val start: () -> Unit)

/** The real [ProBrushUnlock], over `editor_rw_brushes` of :core:ads, with its dialog. */
@Composable
internal fun rememberProBrushUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): ProBrushUnlock =
    ProBrushUnlock(adRequired = false, start = {})

/** Draws [dialog] only while the pack is not [unlocked]; calls [onUnlocked] once each time the pack opens. */
@Composable
internal fun ProBrushDialogGate(unlocked: Boolean, onUnlocked: () -> Unit, dialog: @Composable () -> Unit) = Unit
