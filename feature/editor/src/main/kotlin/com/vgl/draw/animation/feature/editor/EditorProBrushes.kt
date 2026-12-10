package com.vgl.draw.animation.feature.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.res.stringResource
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.LocalAdsController
import com.vgl.draw.animation.core.ads.RewardedAdDialog
import com.vgl.draw.animation.core.ads.rememberRewardedAction
import com.vgl.draw.animation.core.ads.rememberRewardedAdRequired

/**
 * The rewarded ad that opens the pro brushes (spec editor, KB-3). [adRequired]: true when a tap on a locked brush
 * would ask for an ad now, false when it would run at once, null while the gate is not known yet (R-08: never
 * guessed). [start] is called by "Watch ad" of the invite card.
 */
internal class ProBrushUnlock(val adRequired: Boolean?, val start: () -> Unit)

/**
 * The real [ProBrushUnlock], over `editor_rw_brushes` of :core:ads, with its dialog. [unlocked]: the pack is already
 * open. [onGranted] gets whether an ad was watched for the grant: :core:ads grants also without an ad (the placement
 * off, or no ad twice in a row), and only a watched ad is counted (as the export of T-042).
 */
@Composable
internal fun rememberProBrushUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): ProBrushUnlock {
    val ads = LocalAdsController.current
    val action = rememberRewardedAction(
        AdPlacement.EDITOR_RW_BRUSHES,
        // The reward comes while the ad still covers the screen; a grant without an ad does not.
        onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) },
    )
    val adRequired = rememberRewardedAdRequired(AdPlacement.EDITOR_RW_BRUSHES)
    // A dialog opened again while the ad was on its way must not ask for a second ad; once the pack opens, the dialog
    // goes back to hidden, so it does not show by itself when the pack locks again after 24 hours.
    ProBrushDialogGate(unlocked, onUnlocked = action::dismiss) {
        RewardedAdDialog(action, stringResource(R.string.editor_pro_title)) {
            Text(
                text = stringResource(R.string.editor_pro_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    return ProBrushUnlock(adRequired, action::start)
}

/** Draws [dialog] only while the pack is not [unlocked]; calls [onUnlocked] once each time the pack opens. */
@Composable
internal fun ProBrushDialogGate(unlocked: Boolean, onUnlocked: () -> Unit, dialog: @Composable () -> Unit) {
    val latest by rememberUpdatedState(onUnlocked)
    LaunchedEffect(unlocked) {
        if (unlocked) latest()
    }
    if (!unlocked) dialog()
}
