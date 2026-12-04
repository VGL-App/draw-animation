package com.vgl.draw.animation.feature.export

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
 * The rewarded ad that opens the extra options (spec export, KB-3). [adRequired]: a tap on a locked option would ask
 * for an ad now, so the options carry their "Ad" marks. [start] is called for such a tap.
 */
internal class ExportUnlock(val adRequired: Boolean, val start: () -> Unit)

/**
 * The real [ExportUnlock], over `export_rw_extra` of :core:ads, with its dialog. [unlocked]: the extras are already
 * open. [onGranted] gets whether an ad was watched for the grant: :core:ads grants also without an ad (the placement
 * off, or no ad twice in a row), and only a watched ad is counted (plan T-042, question 2).
 */
@Composable
internal fun rememberExportUnlock(unlocked: Boolean, onGranted: (adWatched: Boolean) -> Unit): ExportUnlock {
    val ads = LocalAdsController.current
    val action = rememberRewardedAction(
        AdPlacement.EXPORT_RW_EXTRA,
        // The reward comes while the ad still covers the screen; a grant without an ad does not.
        onGranted = { onGranted(ads?.fullScreenAdShowing?.value == true) },
    )
    val adRequired = rememberRewardedAdRequired(AdPlacement.EXPORT_RW_EXTRA) == true
    // A dialog opened again while the ad was on its way must not ask for a second ad.
    if (!unlocked) {
        RewardedAdDialog(action, stringResource(R.string.export_unlock_title)) {
            Text(
                text = stringResource(R.string.export_unlock_body),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    return ExportUnlock(adRequired, action::start)
}
