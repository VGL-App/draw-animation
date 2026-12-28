package com.vgl.draw.animation.feature.export.data

import android.database.sqlite.SQLiteFullException
import android.system.ErrnoException
import android.system.OsConstants
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.encode.VideoSizeNotSupportedException
import com.vgl.draw.animation.feature.export.model.ExportOptions
import java.io.File

private const val TEN_MEGABYTES = 10_000_000L

/** Causes can be a loop. */
private const val MAX_CAUSES = 10

/**
 * What [error] means for the user. [neededBytes] is the space the work needs and [freeBytes] what is left where
 * [folder] is; call it with the files of the failed work already deleted, so the free space counts what they took.
 */
internal fun exportFailureOf(
    error: Throwable,
    options: ExportOptions,
    neededBytes: Long,
    folder: File,
    freeBytes: (File) -> Long,
): ExportFailure {
    val causes = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList()
    if (causes.any { it is OutOfMemoryError }) return ExportFailure.Other
    if (causes.any { it is VideoSizeNotSupportedException }) {
        // At 720p there is no smaller size to suggest.
        return if (options.resolution > Resolution.P720) ExportFailure.SizeNotSupported else ExportFailure.Other
    }
    // A folder that is gone has no free space.
    val existing = generateSequence(folder) { it.parentFile }.firstOrNull { it.exists() } ?: folder
    val missing = neededBytes - freeBytes(existing)
    // MediaMuxer does not say that the phone is full, so the free space is looked at too.
    val full = causes.any { it is SQLiteFullException || it is ErrnoException && it.errno == OsConstants.ENOSPC }
    return if (full || missing > 0) ExportFailure.LowStorage(megabytesToFree(missing)) else ExportFailure.Other
}

/** [missing] bytes as MB, rounded up to tens, at least 10. */
private fun megabytesToFree(missing: Long): Int {
    val tens = (missing.coerceAtLeast(1) + TEN_MEGABYTES - 1) / TEN_MEGABYTES
    return (tens * 10).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}
