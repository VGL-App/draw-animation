package com.vgl.draw.animation.core.ads

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.StateFlow

/**
 * The action that opens the privacy options form again (S-14), for a row of the app's settings: null where the form
 * is not required, and in tests and previews (no ads controller), so the screen shows no entry then. Follows the
 * requirement while in the composition. [PrivacyOptionsButton] is the same entry as a text button.
 */
@Composable
fun rememberPrivacyOptions(): (() -> Unit)? {
    val ads = LocalAdsController.current ?: return null
    val activity = LocalActivity.current ?: return null
    return rememberPrivacyOptions(ads.privacyOptionsRequired) { ads.showPrivacyOptionsForm(activity) }
}

/** [rememberPrivacyOptions] without the controller: [open] while [required] is true, null otherwise. */
@Composable
internal fun rememberPrivacyOptions(required: StateFlow<Boolean>, open: () -> Unit): (() -> Unit)? {
    val isRequired by required.collectAsStateWithLifecycle()
    val currentOpen by rememberUpdatedState(open)
    val action = remember { { currentOpen() } }
    return if (isRequired) action else null
}
