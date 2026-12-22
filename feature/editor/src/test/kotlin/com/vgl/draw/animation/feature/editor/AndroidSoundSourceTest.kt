package com.vgl.draw.animation.feature.editor

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.data.AndroidSoundSource
import com.vgl.draw.animation.feature.editor.data.DefaultSoundEffectLibrary
import com.vgl.draw.animation.feature.editor.data.FakeRemoteAssets
import com.vgl.draw.animation.feature.editor.data.MusicFile
import com.vgl.draw.animation.feature.editor.data.musicExtension
import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

/**
 * [AndroidSoundSource] over a content provider of the test and Robolectric's [ShadowMediaMetadataRetriever] (plan
 * T-032, review): too large before anything is read, no duration is no sound, the errors of a provider are
 * "unreadable", and the extension the copy gets.
 */
@RunWith(AndroidJUnit4::class)
class AndroidSoundSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val logger = RecordingAppLogger()

    // The basic set of effects (plan T-033) is not read here: a RemoteAssets that is never asked.
    private val source = AndroidSoundSource(context, logger, DefaultSoundEffectLibrary(FakeRemoteAssets(), logger))
    private val uri = Uri.parse("content://$AUTHORITY/music/1")

    /** The provider of the test: one row of [name] and [size], or [error] thrown by its query. */
    class MusicProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor {
            error?.let { throw it }
            return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
                addRow(arrayOf<Any?>(name, size))
            }
        }

        override fun getType(uri: Uri): String? = mimeType

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        companion object {
            var name: String? = "Lofi beat.mp3"
            var size: Long? = 3L
            var mimeType: String? = "audio/mpeg"
            var error: RuntimeException? = null
        }
    }

    /** A stream that counts what was read from it. */
    private class Counting(data: ByteArray) : InputStream() {
        private val inner = ByteArrayInputStream(data)
        var read = 0

        override fun read(): Int = inner.read().also { if (it >= 0) read++ }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = inner.read(b, off, len)
            if (count > 0) read += count
            return count
        }
    }

    private val stream = Counting(byteArrayOf(1, 2, 3))

    @Before
    fun setUp() {
        MusicProvider.name = "Lofi beat.mp3"
        MusicProvider.size = 3L
        MusicProvider.mimeType = "audio/mpeg"
        MusicProvider.error = null
        Robolectric.setupContentProvider(MusicProvider::class.java, AUTHORITY)
        shadowOf(context.contentResolver).registerInputStream(uri, stream)
    }

    private fun withDuration(millis: Long) {
        ShadowMediaMetadataRetriever.addMetadata(
            DataSource.toDataSource(context, uri),
            MediaMetadataRetriever.METADATA_KEY_DURATION,
            millis.toString(),
        )
    }

    @Test
    fun sound_readsNameDurationBytes() = runTest {
        withDuration(4_000L)
        val music = source.readMusic(uri.toString())
        assertTrue("was $music", music is MusicFile.Ok)
        music as MusicFile.Ok
        assertEquals("Lofi beat.mp3", music.title)
        assertEquals("mp3", music.extension)
        assertEquals(4_000L, music.durationMillis)
        assertArrayEquals(byteArrayOf(1, 2, 3), music.bytes)
    }

    @Test
    fun sizeOverLimit_isTooLarge_readsNothing() = runTest {
        withDuration(4_000L)
        MusicProvider.size = MusicFile.MAX_BYTES + 1
        assertEquals(MusicFile.TooLarge, source.readMusic(uri.toString()))
        assertEquals(0, stream.read)
    }

    @Test
    fun noDuration_isNotAudio() = runTest {
        // Control of sound_readsNameDurationBytes: the same file without a duration.
        assertEquals(MusicFile.NotAudio, source.readMusic(uri.toString()))
        assertEquals(0, stream.read)
    }

    @Test
    fun providerErrors_areUnreadable_logTheKindOnly() = runTest {
        withDuration(4_000L)
        for (error in listOf(
            SecurityException("no grant"),
            IllegalStateException("cursor"),
            IllegalArgumentException("x"),
        )) {
            MusicProvider.error = error
            assertEquals(error.javaClass.simpleName, MusicFile.Unreadable, source.readMusic(uri.toString()))
        }
        assertEquals(
            listOf("SecurityException", "IllegalStateException", "IllegalArgumentException").map {
                "Music not read: $it"
            },
            logger.entries.map { it.message },
        )
        assertFalse(logger.entries.any { "Lofi" in it.message || AUTHORITY in it.message })
    }

    @Test
    fun extension_fromName_thenType_thenM4a() {
        // The platform's own table (not a shadow on this SDK) maps audio/ogg to "oga".
        assertEquals("oga", MimeTypeMap.getSingleton().getExtensionFromMimeType("audio/ogg"))
        assertEquals("mp3", musicExtension("Lofi beat.MP3", "audio/ogg"))
        // Not one project.json takes (1 to 5 letters or digits): from the type.
        assertEquals("oga", musicExtension("Voice note", "audio/ogg"))
        assertEquals("oga", musicExtension("song.verylongext", "audio/ogg"))
        assertEquals("oga", musicExtension("song.mp-3", "audio/ogg"))
        // Neither: m4a.
        assertEquals("m4a", musicExtension("Voice note", null))
        assertEquals("m4a", musicExtension("Voice note", "audio/unknown"))
    }

    private companion object {
        const val AUTHORITY = "com.vgl.test.music"
    }
}
