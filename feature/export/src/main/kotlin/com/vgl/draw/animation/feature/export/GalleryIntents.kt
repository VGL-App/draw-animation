package com.vgl.draw.animation.feature.export

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.TransactionTooLargeException
import com.vgl.draw.animation.feature.export.data.SavedExport

/**
 * More images than this are not shared: one share holds about 1 MB of addresses on Android, less when other apps are
 * busy, and fails above it (plan T-046, section 4.1).
 */
internal const val MAX_SHARED_FILES = 500

/** What came of opening an export in another app. */
enum class OpenResult { OPENED, NO_APP, FILE_GONE }

/**
 * Opens the share sheet with every file of [export]. Too many images for one share: opens the first one in the
 * gallery instead, where the user can pick.
 */
internal fun Context.shareExport(export: SavedExport): OpenResult {
    if (export.uris.size > MAX_SHARED_FILES) return openInGallery(export)
    val intent = if (export.uris.size == 1) {
        Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, export.uris.single())
    } else {
        Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(export.uris))
    }
    intent.type = export.mimeType
    // The clip carries the permission to read to the chosen app, also through the chooser.
    intent.clipData = ClipData(null, arrayOf(export.mimeType), ClipData.Item(export.uris.first())).apply {
        export.uris.drop(1).forEach { addItem(ClipData.Item(it)) }
    }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return try {
        start(Intent.createChooser(intent, null))
    } catch (e: RuntimeException) {
        if (e.cause !is TransactionTooLargeException) throw e
        openInGallery(export)
    }
}

/**
 * Opens the first file of [export] in a gallery app, or in the app the user has for it when no gallery takes it. Without
 * naming the gallery, some phones open a video in their music player (Xiaomi, plan T-046, section 4.1).
 */
internal fun Context.openInGallery(export: SavedExport): OpenResult {
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(export.uris.first(), export.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // A refusal of one gallery may be its own: the last start tells a file that is gone.
    val opened = galleryApps().any { start(Intent(view).setPackage(it)) == OpenResult.OPENED }
    return if (opened) OpenResult.OPENED else start(view)
}

/** The gallery apps on this phone, the user's default one first. Needs the `queries` of the manifest. */
private fun Context.galleryApps(): List<String> {
    val gallery = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)
    val apps = packageManager.queryIntentActivities(gallery, 0).map { it.activityInfo.packageName }.distinct()
    // With no default among several, the system answers with its own app to choose one, which is not in the list.
    val default = packageManager.resolveActivity(gallery, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    return apps.sortedByDescending { it == default }
}

private fun Context.start(intent: Intent): OpenResult = try {
    startActivity(intent)
    OpenResult.OPENED
} catch (_: ActivityNotFoundException) {
    OpenResult.NO_APP
} catch (_: SecurityException) {
    // No permission to give: the user has deleted a file of this export in the meantime.
    OpenResult.FILE_GONE
}
