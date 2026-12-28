package com.vgl.draw.animation.feature.export

import android.content.Context
import com.vgl.draw.animation.feature.export.data.SavedExport

internal const val MAX_SHARED_FILES = 500

/** What came of opening an export in another app. */
enum class OpenResult { OPENED, NO_APP, FILE_GONE }

@Suppress("UnusedReceiverParameter", "UNUSED_PARAMETER")
internal fun Context.shareExport(export: SavedExport): OpenResult = OpenResult.OPENED

@Suppress("UnusedReceiverParameter", "UNUSED_PARAMETER")
internal fun Context.openInGallery(export: SavedExport): OpenResult = OpenResult.OPENED
