package com.vgl.draw.animation.feature.export.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.database.SQLException
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.util.UUID
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/** The two folders of the app in the shared storage (spec export, KB-5). [path] ends with a slash. */
internal enum class GalleryRoot(val path: String) {
    MOVIES("Movies/Frameloop/"),
    PICTURES("Pictures/Frameloop/"),
}

/**
 * The shared storage, as little of it as saving needs. Paths are relative to a [GalleryRoot]: "Ball.gif", or
 * "Ball/Ball_001.png". Everything may fail with an [IOException], and only with that.
 */
internal interface GalleryStore {
    /** The files this app can see under [root], at most one folder deep. */
    fun paths(root: GalleryRoot): List<String>

    /**
     * Whether something has the name [path] (a file, or the folder of a PNG sequence), also when [paths] does not list
     * it: a file of another app, or of an earlier installation of this one. False when the phone does not tell. An
     * empty folder, left when its images were deleted, goes and does not count.
     */
    fun exists(root: GalleryRoot, path: String): Boolean

    /** Deletes what a save left when the system stopped the app in the middle. */
    fun deleteLeftovers(root: GalleryRoot)

    /**
     * A new empty file that no gallery shows yet. The store gives it another name when this one is taken: Android 10
     * here, later versions only when it is published. See [GalleryEntry.name].
     */
    fun create(root: GalleryRoot, path: String, mimeType: String): GalleryEntry

    companion object {
        fun create(context: Context): GalleryStore = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            MediaStoreGalleryStore(Environment.getExternalStorageDirectory(), context.contentResolver)
        } else {
            @Suppress("DEPRECATION")
            LegacyGalleryStore(
                Environment.getExternalStorageDirectory(),
                context.contentResolver,
            ) { file, mimeType -> scanFile(context, file, mimeType) }
        }
    }
}

/** One file being put into the gallery. */
internal interface GalleryEntry {
    /** The file name, without folders. Read it again after [publish]. */
    val name: String

    fun open(): OutputStream

    /** Shows the file in the gallery, and gives its `content://` address. */
    suspend fun publish(): Uri

    /** Removes the file, published or not. */
    suspend fun delete()
}

/**
 * Android 10 and later: no permission needed. An entry is pending until it is published: hidden from the other apps,
 * and deleted by the system after some days when nobody publishes it.
 */
@RequiresApi(Build.VERSION_CODES.Q)
internal class MediaStoreGalleryStore(private val storage: File, private val resolver: ContentResolver) :
    GalleryStore {
    override fun paths(root: GalleryRoot): List<String> = media {
        val columns = arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DISPLAY_NAME)
        // The names are compared in Kotlin: a project name may hold the wildcards of LIKE.
        val cursor = resolver.query(
            root.collection,
            columns,
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf(root.path + "%"),
            null,
        ) ?: throw IOException("The gallery gave no list")
        cursor.use {
            buildList {
                while (it.moveToNext()) {
                    val folder = it.getString(0) ?: continue
                    val name = it.getString(1) ?: continue
                    add(folder.removePrefix(root.path) + name)
                }
            }
        }
    }

    /** Android 10 hides other apps' files here too; there [create] tells. */
    override fun exists(root: GalleryRoot, path: String): Boolean = File(storage, root.path + path).isTaken()

    /** The system deletes them. */
    override fun deleteLeftovers(root: GalleryRoot) = Unit

    override fun create(root: GalleryRoot, path: String, mimeType: String): GalleryEntry = media {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.RELATIVE_PATH, root.path + path.substringBeforeLast('/', "").withSlash())
            put(MediaStore.MediaColumns.DISPLAY_NAME, path.substringAfterLast('/'))
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(root.collection, values) ?: throw IOException("The gallery took no new file")
        try {
            Entry(uri)
        } catch (e: IOException) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    private inner class Entry(private val uri: Uri) : GalleryEntry {
        override var name: String = readName()
            private set

        override fun open(): OutputStream = media {
            resolver.openOutputStream(uri) ?: throw IOException("The gallery opened no file")
        }

        override suspend fun publish(): Uri {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            if (media { resolver.update(uri, values, null, null) } != 1) throw IOException("The file is gone")
            name = readName()
            return uri
        }

        override suspend fun delete() {
            media { resolver.delete(uri, null, null) }
        }

        private fun readName(): String = media {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: throw IOException("The file has no name")
        }
    }

    private val GalleryRoot.collection: Uri
        get() = when (this) {
            GalleryRoot.MOVIES -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            GalleryRoot.PICTURES -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        }

    private fun String.withSlash(): String = if (isEmpty()) this else "$this/"
}

/** Deleting a folder fails when anything is in it, also what this app cannot see; a list would not tell. */
private fun File.isTaken(): Boolean {
    if (isDirectory) delete()
    return exists()
}

/** The provider also reports a full, broken or missing storage with these. */
private inline fun <T> media(block: () -> T): T = try {
    block()
} catch (e: SecurityException) {
    throw IOException("The gallery refused", e)
} catch (e: IllegalArgumentException) {
    throw IOException("The gallery refused", e)
} catch (e: IllegalStateException) {
    throw IOException("The gallery refused", e)
} catch (e: SQLException) {
    throw IOException("The gallery failed", e)
}

/**
 * Android 8 and 9: plain files in the public folders under [storage], which needs the storage permission. A file has
 * a hidden name until it is published; [scan] then tells the gallery of it and gives its address.
 */
internal class LegacyGalleryStore(
    private val storage: File,
    private val resolver: ContentResolver,
    private val scan: suspend (File, mimeType: String) -> Uri?,
) : GalleryStore {
    override fun paths(root: GalleryRoot): List<String> {
        val folder = File(storage, root.path)
        return files(folder).filterNot { it.name.startsWith(".") }.map { it.relativeTo(folder).invariantSeparatorsPath }
    }

    override fun exists(root: GalleryRoot, path: String): Boolean = File(storage, root.path + path).isTaken()

    override fun deleteLeftovers(root: GalleryRoot) {
        val folder = File(storage, root.path)
        files(folder).filter { it.name.startsWith(HIDDEN_PREFIX) }.forEach {
            it.delete()
            it.deleteEmptyFolder(folder)
        }
    }

    override fun create(root: GalleryRoot, path: String, mimeType: String): GalleryEntry {
        val folder = File(storage, root.path)
        val target = File(folder, path)
        val parent = checkNotNull(target.parentFile)
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot create the folder")
        val hidden = File(parent, HIDDEN_PREFIX + UUID.randomUUID())
        if (!hidden.createNewFile()) throw IOException("Cannot create the file")
        return Entry(folder, hidden, target, mimeType)
    }

    private inner class Entry(
        private val folder: File,
        private val hidden: File,
        private val target: File,
        private val mimeType: String,
    ) : GalleryEntry {
        private var moved = false
        private var uri: Uri? = null

        override val name: String get() = target.name

        override fun open(): OutputStream = hidden.outputStream()

        override suspend fun publish(): Uri {
            // Not File.renameTo, which replaces a file of the same name.
            Files.move(hidden.toPath(), target.toPath())
            moved = true
            return (
                withTimeoutOrNull(SCAN_TIMEOUT_MILLIS) { scan(target, mimeType) }
                    ?: throw IOException("Not scanned")
                )
                .also { uri = it }
        }

        override suspend fun delete() {
            if (!moved) {
                hidden.delete()
            } else {
                // The row first: the provider then deletes the file too.
                val row = uri
                try {
                    if (row != null) media { resolver.delete(row, null, null) }
                } finally {
                    target.delete()
                }
                // The scanner may have added a row without having answered: it drops the row of a missing file.
                if (row == null) withTimeoutOrNull(SCAN_TIMEOUT_MILLIS) { scan(target, mimeType) }
            }
            target.deleteEmptyFolder(folder)
        }
    }

    private fun files(folder: File): List<File> =
        folder.listFiles().orEmpty().flatMap { if (it.isDirectory) it.listFiles().orEmpty().toList() else listOf(it) }

    /** The folder of a PNG sequence goes with its last file; [root] stays. */
    private fun File.deleteEmptyFolder(root: File) {
        val parent = parentFile ?: return
        // Fails when something is still in it.
        if (parent != root) parent.delete()
    }

    private companion object {
        const val HIDDEN_PREFIX = ".frameloop-"
        const val SCAN_TIMEOUT_MILLIS = 10_000L
    }
}

private suspend fun scanFile(context: Context, file: File, mimeType: String): Uri? =
    suspendCancellableCoroutine { continuation ->
        MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(mimeType)) { _, uri ->
            if (continuation.isActive) continuation.resume(uri)
        }
    }
