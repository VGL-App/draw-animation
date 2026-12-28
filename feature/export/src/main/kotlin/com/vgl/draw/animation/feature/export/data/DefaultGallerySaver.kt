package com.vgl.draw.animation.feature.export.data

import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher

@Suppress("UNUSED_PARAMETER")
internal class DefaultGallerySaver(
    store: GalleryStore,
    cacheDir: File,
    ioDispatcher: CoroutineDispatcher,
    logger: AppLogger,
    freeBytes: (File) -> Long = File::getUsableSpace,
) : GallerySaver {
    override suspend fun save(project: Project, options: ExportOptions, files: ExportedFiles): GallerySaveResult =
        GallerySaveResult.Failed(ExportFailure.Other)
}
