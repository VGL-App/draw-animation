package com.vgl.draw.animation.feature.editor.data

import android.content.Context
import android.database.Cursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import com.vgl.draw.animation.core.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The [SoundSource] of the device: the name through [OpenableColumns.DISPLAY_NAME], the duration through
 * [MediaMetadataRetriever], the bytes through the content resolver with [MusicBytes] (one array of the size of
 * [OpenableColumns.SIZE]), at most [MusicFile.MAX_BYTES]. Only the decoding of a real sound is checked by hand on a
 * device (plan T-032, section 4). Logs hold the kind of error only (ADR-0019). The basic set of effects is the one of
 * [effects] (plan T-033).
 */
internal class AndroidSoundSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val logger: AppLogger,
    effects: DefaultSoundEffectLibrary,
) : SoundSource,
    SoundEffectLibrary by effects {
    override suspend fun readMusic(uri: String): MusicFile = withContext(Dispatchers.IO) {
        try {
            read(Uri.parse(uri))
        } catch (e: IOException) {
            logger.warn(TAG, "Music not read: ${e.javaClass.simpleName}")
            MusicFile.Unreadable
        } catch (e: SecurityException) {
            logger.warn(TAG, "Music not read: ${e.javaClass.simpleName}")
            MusicFile.Unreadable
        } catch (e: IllegalArgumentException) {
            logger.warn(TAG, "Music not read: ${e.javaClass.simpleName}")
            MusicFile.Unreadable
        } catch (e: IllegalStateException) {
            // A cursor of the provider that cannot be read.
            logger.warn(TAG, "Music not read: ${e.javaClass.simpleName}")
            MusicFile.Unreadable
        }
    }

    private fun read(uri: Uri): MusicFile {
        val resolver = context.contentResolver
        val info = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { openableInfo(it) }
        val name = info?.name
        val size = info?.size
        // A size over the limit is too large before anything is read (plan T-032, review, point 1).
        if ((size ?: 0L) > MusicFile.MAX_BYTES) return MusicFile.TooLarge
        val duration = durationOf(uri) ?: return MusicFile.NotAudio
        val title = name?.takeIf { it.isNotBlank() } ?: DEFAULT_TITLE
        val bytes = resolver.openInputStream(uri)?.use { input ->
            MusicBytes.read(input, size, MusicFile.MAX_BYTES) ?: return MusicFile.TooLarge
        } ?: return MusicFile.Unreadable
        return MusicFile.Ok(title, musicExtension(title, resolver.getType(uri)), duration, bytes)
    }

    /** The duration in milliseconds, null when the file has none: not a sound. */
    private fun durationOf(uri: Uri): Long? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.takeIf { it > 0 }
        } catch (e: RuntimeException) {
            // setDataSource throws IllegalArgumentException or RuntimeException for what it cannot read.
            null
        } finally {
            retriever.release()
        }
    }

    private companion object {
        const val TAG = "Editor"
        const val DEFAULT_TITLE = "Music"
    }
}

/** What `project.json` accepts as the extension of a sound: 1 to 5 lowercase letters or digits. */
private val SOUND_EXTENSION = Regex("[a-z0-9]{1,5}")

private const val DEFAULT_SOUND_EXTENSION = "m4a"

/**
 * The extension the copy of a picked file gets (plan T-032): the one of [name], else the one of [mimeType], else
 * `m4a`; always one `project.json` accepts.
 */
internal fun musicExtension(name: String, mimeType: String?): String {
    val fromName = name.substringAfterLast('.', "").lowercase(Locale.ROOT)
    if (SOUND_EXTENSION.matches(fromName)) return fromName
    val fromType = mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }?.lowercase(Locale.ROOT)
    return fromType?.takeIf { SOUND_EXTENSION.matches(it) } ?: DEFAULT_SOUND_EXTENSION
}

/** The name and the size of a picked file, null when its provider does not give them. */
internal data class OpenableInfo(val name: String?, val size: Long?)

/**
 * [OpenableInfo] of the first row of [cursor], each value found by the name of its column, never by its place: a
 * provider may give the columns in another order or leave one out (plan T-032, review).
 */
internal fun openableInfo(cursor: Cursor): OpenableInfo {
    if (!cursor.moveToFirst()) return OpenableInfo(null, null)
    val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
    val size = cursor.getColumnIndex(OpenableColumns.SIZE)
    return OpenableInfo(
        name = if (name >= 0 && !cursor.isNull(name)) cursor.getString(name) else null,
        size = if (size >= 0 && !cursor.isNull(size)) cursor.getLong(size) else null,
    )
}
