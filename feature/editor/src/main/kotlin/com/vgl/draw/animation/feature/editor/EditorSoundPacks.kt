package com.vgl.draw.animation.feature.editor

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.LocalAdsController
import com.vgl.draw.animation.core.ads.RewardedAdDialog
import com.vgl.draw.animation.core.ads.rememberRewardedAction
import com.vgl.draw.animation.core.ads.rememberRewardedAdRequired

/**
 * The rewarded ad that opens the effect packs (spec editor, KB-14; plan T-034). [adRequired]: true when a tap on a
 * locked pack would ask for an ad now, false when it would run at once, null while the gate is not known yet (R-08:
 * never guessed). [start] is called by "Watch ad" of the invite card.
 */
internal class SoundPackUnlock(val adRequired: Boolean?, val start: () -> Unit)

/**
 * The real [SoundPackUnlock], over `editor_rw_sounds` of :core:ads, with its dialog, as [rememberProBrushUnlock].
 * [unlocked]: the packs are already open. [onGranted] gets whether an ad was watched for the grant: :core:ads grants
 * also without an ad (the placement off, or no ad twice in a row), and only a watched ad is counted.
 */
@Composable
internal fun rememberSoundPackUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): SoundPackUnlock {
    val ads = LocalAdsController.current
    val action = rememberRewardedAction(
        AdPlacement.EDITOR_RW_SOUNDS,
        // The reward comes while the ad still covers the screen; a grant without an ad does not.
        onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) },
    )
    val adRequired = rememberRewardedAdRequired(AdPlacement.EDITOR_RW_SOUNDS)
    // As the pro brushes: a dialog opened again while the ad was on its way asks for no second ad, and the dialog does
    // not show by itself when the packs lock again after 24 hours.
    ProBrushDialogGate(unlocked, onUnlocked = action::dismiss) {
        RewardedAdDialog(action, stringResource(R.string.editor_packs_invite_title)) {
            Text(
                text = stringResource(R.string.editor_packs_invite_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    return SoundPackUnlock(adRequired, action::start)
}
