package com.vgl.draw.animation.feature.export.data

import android.content.ContentResolver
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import java.io.File
import java.io.IOException
import java.io.OutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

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

@Suppress("UNUSED_PARAMETER")
internal class MediaStoreGalleryStore(storage: File, resolver: ContentResolver) : GalleryStore {
    override fun paths(root: GalleryRoot): List<String> = emptyList()

    override fun exists(root: GalleryRoot, path: String): Boolean = false

    override fun deleteLeftovers(root: GalleryRoot) = Unit

    override fun create(root: GalleryRoot, path: String, mimeType: String): GalleryEntry = EmptyEntry
}

@Suppress("UNUSED_PARAMETER")
internal class LegacyGalleryStore(
    storage: File,
    resolver: ContentResolver,
    scan: suspend (File, mimeType: String) -> Uri?,
) : GalleryStore {
    override fun paths(root: GalleryRoot): List<String> = emptyList()

    override fun exists(root: GalleryRoot, path: String): Boolean = false

    override fun deleteLeftovers(root: GalleryRoot) = Unit

    override fun create(root: GalleryRoot, path: String, mimeType: String): GalleryEntry = EmptyEntry
}

private object EmptyEntry : GalleryEntry {
    override val name = ""

    override fun open(): OutputStream = object : OutputStream() {
        override fun write(b: Int) = Unit
    }

    override suspend fun publish(): Uri = Uri.EMPTY

    override suspend fun delete() = Unit
}

private suspend fun scanFile(context: Context, file: File, mimeType: String): Uri? =
    suspendCancellableCoroutine { continuation ->
        MediaScannerConnection.scanFile(context, arrayOf(file.path), arrayOf(mimeType)) { _, uri ->
            if (continuation.isActive) continuation.resume(uri)
        }
    }
