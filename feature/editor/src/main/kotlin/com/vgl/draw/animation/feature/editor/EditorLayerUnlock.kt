package com.vgl.draw.animation.feature.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.stringResource
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.LocalAdsController
import com.vgl.draw.animation.core.ads.RewardedAdDialog
import com.vgl.draw.animation.core.ads.rememberRewardedAction
import com.vgl.draw.animation.core.ads.rememberRewardedAdRequired

/**
 * The rewarded ad that opens layers 6 to 10 of the open project (spec editor, KB-7). [start] is called by "Add layer"
 * while the project has its five free layers and is not opened yet: with the placement off (or the consent gate
 * closed) the layers open at once, else the dialog of :core:ads asks to watch an ad. [adRequired]: true when that tap
 * would ask for an ad now, false when it would open at once, null while the gate is not known yet (R-08: never
 * guessed); false by default, as with no ads controller.
 */
internal class LayerUnlock(val adRequired: Boolean? = false, val start: () -> Unit)

/**
 * The real [LayerUnlock], over `editor_rw_layer` of :core:ads, with its dialog. [unlocked]: layers 6 to 10 of the
 * project are open already. [onGranted] gets whether an ad was watched for the grant: :core:ads grants also without an
 * ad (the placement off, or no ad twice in a row), and only a watched ad is counted (as the pro brushes of T-023).
 */
@Composable
internal fun rememberLayerUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): LayerUnlock {
    val ads = LocalAdsController.current
    val action = rememberRewardedAction(
        AdPlacement.EDITOR_RW_LAYER,
        // The reward comes while the ad still covers the screen; a grant without an ad does not.
        onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) },
    )
    // A dialog opened again while the ad was on its way must not ask for a second ad: once the layers open, the dialog
    // goes back to hidden and is not drawn any more (the gate of T-023).
    ProBrushDialogGate(unlocked, onUnlocked = action::dismiss) {
        RewardedAdDialog(action, stringResource(R.string.editor_layer_unlock_title)) { LayerUnlockBody() }
    }
    val adRequired = rememberRewardedAdRequired(AdPlacement.EDITOR_RW_LAYER)
    return remember(action, adRequired) { LayerUnlock(adRequired, action::start) }
}

/** The invite inside the dialog, also drawn by the screenshot tests over the card of :core:ads. */
@Composable
internal fun LayerUnlockBody() {
    Text(
        text = stringResource(R.string.editor_layer_unlock_body),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}
