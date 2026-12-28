package com.vgl.draw.animation.feature.export.data

import android.system.ErrnoException
import android.system.OsConstants
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.encode.GifPngExporter
import com.vgl.draw.animation.feature.export.encode.Mp4Exporter
import com.vgl.draw.animation.feature.export.encode.VideoSizeNotSupportedException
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
            ExportRunResult.Failed(withContext(NonCancellable + ioDispatcher) { reasonOf(e, project, options) })
        }
    }

    override suspend fun discard() = mutex.withLock { withContext(ioDispatcher) { clear() } }

    private fun clear() {
        root.listFiles()?.forEach { it.deleteRecursively() }
    }

    /** Called with the files of the failed run already deleted, so the free space counts what they took. */
    private fun reasonOf(error: Throwable, project: Project, options: ExportOptions): ExportFailure {
        val causes = generateSequence(error) { it.cause }.take(MAX_CAUSES).toList()
        if (causes.any { it is OutOfMemoryError }) return ExportFailure.Other
        if (causes.any { it is VideoSizeNotSupportedException }) {
            // At 720p there is no smaller size to suggest.
            return if (options.resolution > Resolution.P720) ExportFailure.SizeNotSupported else ExportFailure.Other
        }
        // A folder that is gone has no free space.
        val folder = generateSequence(root) { it.parentFile }.firstOrNull { it.exists() } ?: root
        val missing = ExportSizeEstimate.bytes(project, options) - freeBytes(folder)
        // MediaMuxer does not say that the phone is full, so the free space is looked at too.
        val full = causes.any { it is ErrnoException && it.errno == OsConstants.ENOSPC }
        return if (full || missing > 0) ExportFailure.LowStorage(megabytesToFree(missing)) else ExportFailure.Other
    }

    /** [missing] bytes as MB, rounded up to tens, at least 10. */
    private fun megabytesToFree(missing: Long): Int {
        val tens = (missing.coerceAtLeast(1) + TEN_MEGABYTES - 1) / TEN_MEGABYTES
        return (tens * 10).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    private companion object {
        const val TEN_MEGABYTES = 10_000_000L

        /** Causes can be a loop. */
        const val MAX_CAUSES = 10
    }
}
