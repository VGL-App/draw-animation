package com.vgl.draw.animation.feature.export.data

import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.encode.GifPngExporter
import com.vgl.draw.animation.feature.export.encode.Mp4Exporter
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import java.io.File
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Gives each run a new folder in [root], which holds nothing else. [mutex] covers a whole run with its cleaning, so a
 * new run never deletes the folder of a cancelled one that is still closing its files. There must be one runner for
 * [root]. [freeBytes] is the space left where a file is.
 */
internal class DefaultExportRunner(
    private val root: File,
    private val mp4: Mp4Exporter,
    private val gifPng: GifPngExporter,
    private val ioDispatcher: CoroutineDispatcher,
    private val freeBytes: (File) -> Long = File::getUsableSpace,
) : ExportRunner {
    override val turn = Mutex()

    private val mutex = Mutex()

    override suspend fun run(
        project: Project,
        options: ExportOptions,
        onFrameDone: (done: Int, total: Int) -> Unit,
    ): ExportRunResult = mutex.withLock {
        val workDir = File(root, UUID.randomUUID().toString())
        try {
            withContext(ioDispatcher) {
                clear()
                if (!workDir.mkdirs()) throw IOException("Cannot create the work directory")
            }
            val files = when (options.format) {
                ExportFormat.MP4 -> mp4.export(project, options, workDir, onFrameDone)
                ExportFormat.GIF, ExportFormat.PNG_SEQUENCE, ExportFormat.TRANSPARENT_GIF ->
                    gifPng.export(project, options, workDir, onFrameDone)
            }
            // Cancelled just as the last file was finished: the files go too.
            currentCoroutineContext().ensureActive()
            ExportRunResult.Done(files)
        } catch (e: Throwable) {
            withContext(NonCancellable + ioDispatcher) { workDir.deleteRecursively() }
            // An image of 1080p may not fit in the memory of the app.
            if (e !is IOException && e !is OutOfMemoryError) throw e
            ExportRunResult.Failed(
                withContext(NonCancellable + ioDispatcher) {
                    exportFailureOf(e, options, ExportSizeEstimate.bytes(project, options), root, freeBytes)
                },
            )
        }
    }

    override suspend fun discard() = mutex.withLock { withContext(ioDispatcher) { clear() } }

    private fun clear() {
        root.listFiles()?.forEach { it.deleteRecursively() }
    }
}
