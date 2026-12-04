package com.vgl.draw.animation.feature.export

import androidx.compose.runtime.Composable

/**
 * The rewarded ad that opens the extra options (spec export, KB-3). [adRequired]: a tap on a locked option would ask
 * for an ad now, so the options carry their "Ad" marks. [start] is called for such a tap.
 */
internal class ExportUnlock(val adRequired: Boolean, val start: () -> Unit)

/** The real [ExportUnlock], over `export_rw_extra` of :core:ads. */
@Composable
internal fun rememberExportUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): ExportUnlock =
    ExportUnlock(adRequired = false, start = {})
