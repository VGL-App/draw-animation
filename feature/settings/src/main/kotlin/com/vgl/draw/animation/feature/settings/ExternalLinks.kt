package com.vgl.draw.animation.feature.settings

import android.content.Context

/** The privacy policy of Frameloop (spec settings, question 11). */
internal const val PRIVACY_POLICY_URL = "https://studio.vgl.io.vn/privacy-policy"

/** The Google Play page of Frameloop; the production id, never the staging package name (spec question 12). */
internal const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.vgl.draw.animation"

/** The Google Play app, tried first for [PLAY_STORE_URL]. */
internal const val PLAY_STORE_PACKAGE = "com.android.vending"

// Skeleton for the tests written first (plan T-016, step 3).
internal fun openLink(context: Context, url: String, packageName: String? = null): Boolean = false

internal fun openRatePage(context: Context): Boolean = false

internal fun appVersionName(context: Context): String = ""
