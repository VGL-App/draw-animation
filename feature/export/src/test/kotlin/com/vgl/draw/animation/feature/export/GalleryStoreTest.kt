package com.vgl.draw.animation.feature.export

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore.MediaColumns
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.feature.export.data.GalleryRoot
import com.vgl.draw.animation.feature.export.data.LegacyGalleryStore
import com.vgl.draw.animation.feature.export.data.MediaStoreGalleryStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric

/** The two [com.vgl.draw.animation.feature.export.data.GalleryStore]s, over a fake media provider and real files. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class GalleryStoreTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
    private lateinit var provider: FakeMediaProvider
    private val scanned = mutableListOf<Pair<File, String>>()
    private var scan: suspend (File) -> Uri? = { SCANNED }
    private val legacy by lazy {
        LegacyGalleryStore(tmp.root, resolver) { file, mimeType ->
            scanned += file to mimeType
            scan(file)
        }
    }

    /** Rows with their values, each with a file in [folder]. */
    class FakeMediaProvider : ContentProvider() {
        lateinit var folder: File
        val rows = linkedMapOf<Long, ContentValues>()
        val collections = mutableListOf<String>()
        val deleted = mutableListOf<Uri>()
        var insertError: RuntimeException? = null
        var deleteError: RuntimeException? = null
        var insertGivesNull = false
        var opens = true
        var nameless = false
        var onInsert: (ContentValues) -> Unit = {}

        override fun onCreate() = true

        override fun getType(uri: Uri): String? = null

        override fun insert(uri: Uri, values: ContentValues?): Uri? {
            insertError?.let { throw it }
            if (insertGivesNull) return null
            collections += uri.path!!
            val id = rows.size + 1L
            rows[id] = ContentValues(values).also(onInsert)
            return ContentUris.withAppendedId(uri, id)
        }

        override fun query(
            uri: Uri,
            projection: Array<String>?,
            selection: String?,
            selectionArgs: Array<String>?,
            sortOrder: String?,
        ): Cursor {
            val cursor = MatrixCursor(projection!!)
            val id = uri.lastPathSegment!!.toLongOrNull()
            val prefix = selectionArgs?.single()?.removeSuffix("%")
            rows.filter { (key, row) ->
                !nameless &&
                    (id == null || id == key) &&
                    (prefix == null || row.getAsString(MediaColumns.RELATIVE_PATH).startsWith(prefix))
            }.forEach { (_, row) -> cursor.addRow(projection.map { row[it] }) }
            return cursor
        }

        override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<String>?): Int {
            val row = rows[ContentUris.parseId(uri)] ?: return 0
            row.putAll(values)
            return 1
        }

        override fun delete(uri: Uri, selection: String?, args: Array<String>?): Int {
            deleteError?.let { throw it }
            deleted += uri
            return if (rows.remove(uri.lastPathSegment?.toLongOrNull()) != null) 1 else 0
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? = if (opens) {
            ParcelFileDescriptor.open(File(folder, uri.lastPathSegment!!), ParcelFileDescriptor.parseMode("rwt"))
        } else {
            null
        }
    }

    @Before
    fun registerProvider() {
        val info = ProviderInfo().apply { authority = "media" }
        provider = Robolectric.buildContentProvider(FakeMediaProvider::class.java).create(info).get()
        provider.folder = tmp.newFolder("provider")
    }

    private val mediaStore get() = MediaStoreGalleryStore(tmp.root, resolver)

    private suspend fun assertIo(what: String, block: suspend () -> Unit) {
        val error = runCatching { block() }.exceptionOrNull()
        assertTrue("$what: $error", error is IOException)
    }

    @Test
    fun mediaStore_pendingUntilPublished() = runTest {
        val entry = mediaStore.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        val row = provider.rows.values.single()
        assertEquals("Movies/Frameloop/", row.getAsString(MediaColumns.RELATIVE_PATH))
        assertEquals("Ball.mp4", row.getAsString(MediaColumns.DISPLAY_NAME))
        assertEquals("video/mp4", row.getAsString(MediaColumns.MIME_TYPE))
        assertEquals("/external_primary/video/media", provider.collections.last())
        entry.open().use { it.write("data".toByteArray()) }
        assertEquals("data", File(provider.folder, "1").readText())
        assertEquals("while copying", 1, row.getAsInteger(MediaColumns.IS_PENDING))
        val uri = entry.publish()
        assertEquals("published", 0, row.getAsInteger(MediaColumns.IS_PENDING))
        assertEquals(1L, ContentUris.parseId(uri))

        mediaStore.create(GalleryRoot.PICTURES, "Ball/Ball_001.png", "image/png")
        assertEquals("/external_primary/images/media", provider.collections.last())
        assertEquals("Pictures/Frameloop/Ball/", provider.rows[2]!!.getAsString(MediaColumns.RELATIVE_PATH))
        assertEquals(listOf("Ball/Ball_001.png"), mediaStore.paths(GalleryRoot.PICTURES))
        assertEquals(listOf("Ball.mp4"), mediaStore.paths(GalleryRoot.MOVIES))

        entry.delete()
        assertEquals(setOf(2L), provider.rows.keys)
    }

    /** The provider gives another name when a file of another app is there. */
    @Test
    fun mediaStore_nameReadBack() = runTest {
        provider.onInsert = { it.put(MediaColumns.DISPLAY_NAME, "Ball (1).mp4") }
        val entry = mediaStore.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        assertEquals("Ball (1).mp4", entry.name)
        provider.rows.values.single().put(MediaColumns.DISPLAY_NAME, "Ball (7).mp4")
        entry.publish()
        assertEquals("Ball (7).mp4", entry.name)
    }

    /** The provider answers some failures with nothing instead of an error. */
    @Test
    fun mediaStore_publishNoRow_throws() = runTest {
        val entry = mediaStore.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        provider.opens = false
        assertIo("no stream") { entry.open() }
        provider.rows.clear()
        assertIo("no row") { entry.publish() }
        provider.insertGivesNull = true
        assertIo("no uri") { mediaStore.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4") }
        provider.insertGivesNull = false
        for (error in listOf(
            SecurityException(),
            IllegalArgumentException(),
            IllegalStateException(),
            SQLiteFullException(),
        )) {
            provider.insertError = error
            assertIo("$error") { mediaStore.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4") }
        }
        // A row whose name cannot be read does not stay.
        provider.insertError = null
        provider.nameless = true
        assertIo("no name") { mediaStore.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4") }
        assertTrue(provider.rows.isEmpty())
    }

    private val movies get() = File(tmp.root, "Movies/Frameloop")
    private val pictures get() = File(tmp.root, "Pictures/Frameloop")

    @Test
    fun legacy_hiddenUntilPublished() = runTest {
        val entry = legacy.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        entry.open().use { it.write("data".toByteArray()) }
        assertTrue(movies.list()!!.single().startsWith("."))
        assertTrue("not counted as taken", legacy.paths(GalleryRoot.MOVIES).isEmpty())
        assertTrue(scanned.isEmpty())
        assertEquals(SCANNED, entry.publish())
        assertEquals("data", File(movies, "Ball.mp4").readText())
        assertEquals(listOf("Ball.mp4"), movies.list()!!.toList())
        assertEquals(listOf(File(movies, "Ball.mp4") to "video/mp4"), scanned)
        assertEquals("Ball.mp4", entry.name)

        legacy.create(GalleryRoot.PICTURES, "Ball/Ball_001.png", "image/png").publish()
        assertEquals(listOf("Ball/Ball_001.png"), legacy.paths(GalleryRoot.PICTURES))
        assertEquals(listOf("Ball.mp4"), legacy.paths(GalleryRoot.MOVIES))
    }

    @Test
    fun legacy_neverOverwrites() = runTest {
        val entry = legacy.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        File(movies, "Ball.mp4").writeText("old")
        assertIo("taken meanwhile") { entry.publish() }
        entry.delete()
        assertEquals(listOf("Ball.mp4"), movies.list()!!.toList())
        assertEquals("old", File(movies, "Ball.mp4").readText())
    }

    @Test
    fun legacy_scanNullOrSilent_throws() = runTest {
        scan = { null }
        val first = legacy.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        assertIo("null") { first.publish() }
        first.delete()
        assertFalse(File(movies, "Ball.mp4").exists())
        assertEquals("scanned again, for the row it may have", 2, scanned.size)

        scan = { awaitCancellation() }
        val second = legacy.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        val start = currentTime
        assertIo("silent") { second.publish() }
        assertEquals(10_000L, currentTime - start)
        second.delete()
        assertTrue(movies.list()!!.isEmpty())
    }

    @Test
    fun legacy_delete_removesRowAndFile() = runTest {
        val first = legacy.create(GalleryRoot.PICTURES, "Ball/Ball_001.png", "image/png")
        val second = legacy.create(GalleryRoot.PICTURES, "Ball/Ball_002.png", "image/png")
        first.publish()
        first.delete()
        assertEquals(listOf(SCANNED), provider.deleted)
        assertEquals("the hidden one stays", 1, File(pictures, "Ball").list()!!.size)
        second.delete()
        assertEquals("not published: no row", 1, provider.deleted.size)
        assertFalse("the empty folder goes", File(pictures, "Ball").exists())
        assertTrue(pictures.exists())
    }

    /** The file goes also when its row cannot be deleted, and the failure is one the saver knows. */
    @Test
    fun legacy_deleteRowFails_fileGone() = runTest {
        val entry = legacy.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4")
        entry.publish()
        provider.deleteError = SQLiteFullException()
        assertIo("delete") { entry.delete() }
        assertFalse(File(movies, "Ball.mp4").exists())
    }

    /** Also what the gallery does not list for this app. */
    @Test
    fun exists_fileOrFolder() {
        for (store in listOf(mediaStore, legacy)) {
            assertFalse(store.exists(GalleryRoot.PICTURES, "Ball"))
            assertFalse(store.exists(GalleryRoot.PICTURES, "Ball.gif"))
        }
        File(pictures, "Ball").mkdirs()
        File(pictures, "Ball/Ball_001.png").writeText("x")
        File(pictures, "Ball.gif").writeText("x")
        for (store in listOf(mediaStore, legacy)) {
            assertTrue(store.exists(GalleryRoot.PICTURES, "Ball"))
            assertTrue(store.exists(GalleryRoot.PICTURES, "Ball.gif"))
            assertFalse(store.exists(GalleryRoot.MOVIES, "Ball.gif"))
            // A cancelled export, or images deleted in the gallery.
            File(pictures, "Empty").mkdirs()
            assertFalse(store.exists(GalleryRoot.PICTURES, "Empty"))
        }
    }

    @Test
    fun legacy_oldTempFiles_deleted() = runTest {
        File(pictures, "Old").mkdirs()
        File(pictures, "Kept").mkdirs()
        listOf(".frameloop-1", ".other", "Ball.gif", "Old/.frameloop-2", "Kept/.frameloop-3", "Kept/Kept_001.png")
            .forEach { File(pictures, it).writeText("x") }
        legacy.deleteLeftovers(GalleryRoot.PICTURES)
        assertEquals(
            setOf(".other", "Ball.gif", "Kept", "Kept/Kept_001.png"),
            pictures.walk().filter { it != pictures }.map { it.relativeTo(pictures).path }.toSet(),
        )
        // Nothing there yet.
        legacy.deleteLeftovers(GalleryRoot.MOVIES)
    }

    @Test
    fun legacy_noPermission_throws() = runTest {
        // A file where the folder should be, as a storage that takes no folder.
        File(tmp.root, "Movies").writeText("x")
        assertIo("no folder") { legacy.create(GalleryRoot.MOVIES, "Ball.mp4", "video/mp4") }
    }

    private companion object {
        val SCANNED: Uri = Uri.parse("content://media/external/video/media/77")
    }
}
