package com.vgl.draw.animation.feature.export.data

import android.net.Uri
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Copies every file first and only then publishes them, one by one. When a name turns out to be taken by a file this
 * app cannot see, all of them go and the next number is tried, so two exports never mix in one folder. [cacheDir] is
 * where the free space is measured: the public folders cannot be read without a permission on old phones, and are on
 * the same partition nearly everywhere. Logs never hold a name, a path or an address.
 */
internal class DefaultGallerySaver(
    private val store: GalleryStore,
    private val cacheDir: File,
    private val ioDispatcher: CoroutineDispatcher,
    private val logger: AppLogger,
    private val freeBytes: (File) -> Long = File::getUsableSpace,
) : GallerySaver {
    override suspend fun save(project: Project, options: ExportOptions, files: ExportedFiles): GallerySaveResult {
        val entries = mutableListOf<GalleryEntry>()
        return try {
            // A cancel up to the return of withContext throws here, so what was published goes too.
            GallerySaveResult.Saved(withContext(ioDispatcher) { copyAndPublish(project, options, files, entries) })
        } catch (e: Throwable) {
            withContext(NonCancellable + ioDispatcher) { entries.forEach { deleteQuietly(it) } }
            if (e !is IOException && e !is OutOfMemoryError) throw e
            logger.warn(TAG, "Save to gallery failed: ${(e.cause ?: e).javaClass.simpleName}")
            GallerySaveResult.Failed(
                withContext(NonCancellable + ioDispatcher) {
                    exportFailureOf(e, options, files.totalBytes, cacheDir, freeBytes)
                },
            )
        }
    }

    private suspend fun copyAndPublish(
        project: Project,
        options: ExportOptions,
        files: ExportedFiles,
        entries: MutableList<GalleryEntry>,
    ): SavedExport {
        val root = if (options.format == ExportFormat.MP4) GalleryRoot.MOVIES else GalleryRoot.PICTURES
        val mimeType = when (options.format) {
            ExportFormat.MP4 -> "video/mp4"
            ExportFormat.GIF, ExportFormat.TRANSPARENT_GIF -> "image/gif"
            ExportFormat.PNG_SEQUENCE -> "image/png"
        }
        if (files.files.isEmpty()) throw IOException("No file to save")
        store.deleteLeftovers(root)
        val base = GalleryNames.clean(project.name)
        val isSequence = options.format == ExportFormat.PNG_SEQUENCE
        val listed = store.paths(root)
        val names = if (isSequence) {
            GalleryNames.free(base, "", listed.filter { '/' in it }.map { it.substringBefore('/') })
        } else {
            GalleryNames.free(base, if (options.format == ExportFormat.MP4) ".mp4" else ".gif", listed)
        }.toList()
        val count = files.files.size
        var copies = 0
        for (name in names) {
            if (store.exists(root, name)) continue
            val paths = if (isSequence) List(count) { "$name/${GalleryNames.frame(base, it, count)}" } else listOf(name)
            // Not for ever: files under a name nobody asked for are better than none.
            val anyName = copies == MAX_COPIES || name == names.last()
            if (createAndCopy(root, paths, mimeType, files.files, entries, anyName)) {
                copies++
                val uris = publish(paths, entries, anyName)
                if (uris != null) {
                    val path = root.path + if (isSequence) name else entries.single().name
                    return SavedExport(uris, mimeType, path, files.totalBytes)
                }
            }
            deleteAll(entries)
        }
        throw IOException("No free name")
    }

    /** False when a file got another name, because its own is taken by one this app cannot see. */
    private suspend fun createAndCopy(
        root: GalleryRoot,
        paths: List<String>,
        mimeType: String,
        files: List<File>,
        entries: MutableList<GalleryEntry>,
        anyName: Boolean,
    ): Boolean {
        paths.forEachIndexed { index, path ->
            currentCoroutineContext().ensureActive()
            val entry = store.create(root, path, mimeType)
            entries += entry
            if (!anyName && !entry.isNamedAs(path)) return false
            entry.open().use { copy(files[index], it) }
        }
        return true
    }

    /** The addresses in the order of [paths]; null as for [createAndCopy]. */
    private suspend fun publish(paths: List<String>, entries: List<GalleryEntry>, anyName: Boolean): List<Uri>? {
        val uris = entries.mapIndexed { index, entry ->
            currentCoroutineContext().ensureActive()
            val uri = entry.publish()
            if (!anyName && !entry.isNamedAs(paths[index])) return null
            uri
        }
        currentCoroutineContext().ensureActive()
        return uris
    }

    private fun GalleryEntry.isNamedAs(path: String) = name == path.substringAfterLast('/')

    /** Each stays in [entries] until it is gone, so a cancel in between forgets none. */
    private suspend fun deleteAll(entries: MutableList<GalleryEntry>) {
        while (entries.isNotEmpty()) {
            entries.last().delete()
            entries.removeAt(entries.lastIndex)
        }
    }

    private suspend fun copy(file: File, output: OutputStream) {
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_BYTES)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                output.write(buffer, 0, count)
            }
        }
    }

    private suspend fun deleteQuietly(entry: GalleryEntry) {
        try {
            entry.delete()
        } catch (e: IOException) {
            // The others still have to go.
            logger.warn(TAG, "Not deleted from the gallery: ${(e.cause ?: e).javaClass.simpleName}")
        } catch (e: SecurityException) {
            logger.warn(TAG, "Not deleted from the gallery: ${e.javaClass.simpleName}")
        }
    }

    private companion object {
        const val TAG = "Export"
        const val MAX_COPIES = 5
        const val BUFFER_BYTES = 64 * 1024
    }
}
