package com.vgl.draw.animation.feature.export.data

import android.content.Context
import android.net.Uri
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import kotlinx.coroutines.Dispatchers

/** Puts the files of an export into the gallery of the phone (spec export, KB-5). */
interface GallerySaver {
    /**
     * Copies [files] into the gallery; nothing shows there before every file is copied. Cancelled or failed, it leaves
     * nothing there. Throws only cancellation. [files] stay where they are.
     */
    suspend fun save(project: Project, options: ExportOptions, files: ExportedFiles): GallerySaveResult
}

sealed interface GallerySaveResult {
    data class Saved(val export: SavedExport) : GallerySaveResult

    data class Failed(val reason: ExportFailure) : GallerySaveResult
}

/**
 * An export in the gallery. [uris] are in frame order; [path] is what the screen shows: the file, or the folder of a
 * PNG sequence.
 */
data class SavedExport(val uris: List<Uri>, val mimeType: String, val path: String, val totalBytes: Long)

/** The saver of the app; public so a test on a device can use it. */
fun createGallerySaver(context: Context, logger: AppLogger): GallerySaver =
    DefaultGallerySaver(GalleryStore.create(context), context.cacheDir, Dispatchers.IO, logger)
