package com.vgl.draw.animation.feature.settings

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** The privacy policy of Frameloop (spec settings, question 11). */
internal const val PRIVACY_POLICY_URL = "https://studio.vgl.io.vn/privacy-policy"

/** The Google Play page of Frameloop; the production id, never the staging package name (spec question 12). */
internal const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.vgl.draw.animation"

/** The Google Play app, tried first for [PLAY_STORE_URL]. */
internal const val PLAY_STORE_PACKAGE = "com.android.vending"

/**
 * Opens [url] in another app, in [packageName] only when given. False when no app on the device can open it
 * (spec settings, KB-8): the caller shows a message, the app never stops.
 */
internal fun openLink(context: Context, url: String, packageName: String? = null): Boolean {
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
    if (packageName != null) intent.setPackage(packageName)
    return try {
        context.startActivity(intent)
        true
    } catch (e: ActivityNotFoundException) {
        false
    }
}

/** Opens the Google Play page of Frameloop in Google Play, or in any app that opens it when Google Play is missing. */
internal fun openRatePage(context: Context): Boolean =
    openLink(context, PLAY_STORE_URL, PLAY_STORE_PACKAGE) || openLink(context, PLAY_STORE_URL)

/** The version name of the installed app ("1.0.0"); empty when the system does not give it. */
internal fun appVersionName(context: Context): String =
    context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
