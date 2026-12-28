package com.vgl.draw.animation.feature.export

import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.export.data.DefaultGallerySaver
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.data.GalleryEntry
import com.vgl.draw.animation.feature.export.data.GalleryRoot
import com.vgl.draw.animation.feature.export.data.GallerySaveResult
import com.vgl.draw.animation.feature.export.data.GalleryStore
import com.vgl.draw.animation.feature.export.data.SavedExport
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.ByteArrayOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/** [DefaultGallerySaver] over a gallery in memory (plan T-046, section 4). */
@RunWith(AndroidJUnit4::class)
class DefaultGallerySaverTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val store = MemoryStore()
    private val logger = RecordingAppLogger()
    private var free = Long.MAX_VALUE / 2
    private val saver by lazy { DefaultGallerySaver(store, tmp.root, Dispatchers.Unconfined, logger) { free } }

    private class Item(val root: GalleryRoot, val path: String, val mimeType: String) {
        val bytes = ByteArrayOutputStream()
        var published = false
    }

    /** [before] is called before each step, as "create 1", "open 1", "write 1", "publish 1", "delete 1". */
    private class MemoryStore : GalleryStore {
        val items = mutableListOf<Item>()
        val steps = mutableListOf<String>()
        var before: (String) -> Unit = {}

        /** Paths of files this app cannot see. The store gives another name to a new file of one of them. */
        val unseen = mutableSetOf<String>()

        /** Android 11 and later give it only when the file is published; Android 10 when it is created. */
        var renamesWhenPublished = false

        /** Whether [exists] tells of [unseen]; not on Android 10. */
        var tellsUnseen = false

        private fun step(name: String) {
            val step = "$name ${steps.count { it.startsWith(name) } + 1}"
            steps += step
            before(step)
        }

        override fun paths(root: GalleryRoot): List<String> = items.filter { it.root == root }.map { it.path }

        override fun exists(root: GalleryRoot, path: String): Boolean =
            tellsUnseen && unseen.any { it == path || it.startsWith("$path/") }

        override fun deleteLeftovers(root: GalleryRoot) {
            steps += "leftovers ${root.name}"
        }

        override fun create(root: GalleryRoot, path: String, mimeType: String): GalleryEntry {
            step("create")
            val item = Item(root, path, mimeType)
            items += item
            return object : GalleryEntry {
                private val given = path.substringAfterLast('/')
                private val changed = if (path in unseen) given.replace(".", " (1).") else given
                override var name = if (renamesWhenPublished) given else changed

                override fun open(): OutputStream {
                    step("open")
                    return object : FilterOutputStream(item.bytes) {
                        override fun write(b: ByteArray, off: Int, len: Int) {
                            step("write")
                            out.write(b, off, len)
                        }
                    }
                }

                override suspend fun publish(): Uri {
                    step("publish")
                    item.published = true
                    name = changed
                    return Uri.parse("content://test/${items.indexOf(item)}")
                }

                override suspend fun delete() {
                    step("delete")
                    items -= item
                }
            }
        }
    }

    private fun files(count: Int = 1) = List(count) { index ->
        tmp.newFile().apply { writeBytes(ByteArray(1_000) { (it + index).toByte() }) }
    }.let { files -> ExportedFiles(files, files.sumOf { it.length() }) }

    private suspend fun save(
        format: ExportFormat = ExportFormat.MP4,
        files: ExportedFiles = files(),
        name: String = "Bouncing ball",
    ): GallerySaveResult = saver.save(sampleProject(name = name), defaultOptions().copy(format = format), files)

    private fun GallerySaveResult.export(): SavedExport {
        assertTrue("expected Saved, was $this", this is GallerySaveResult.Saved)
        return (this as GallerySaveResult.Saved).export
    }

    @Test
    fun folders_byFormat() = runTest {
        val cases = listOf(
            Triple(ExportFormat.MP4, "video/mp4", "Movies/Frameloop/Bouncing ball.mp4"),
            Triple(ExportFormat.GIF, "image/gif", "Pictures/Frameloop/Bouncing ball.gif"),
            Triple(ExportFormat.TRANSPARENT_GIF, "image/gif", "Pictures/Frameloop/Bouncing ball.gif"),
            Triple(ExportFormat.PNG_SEQUENCE, "image/png", "Pictures/Frameloop/Bouncing ball"),
        )
        for ((format, mimeType, path) in cases) {
            store.items.clear()
            store.steps.clear()
            val files = files()
            val export = save(format, files).export()
            assertEquals(path, export.path)
            assertEquals(mimeType, export.mimeType)
            assertEquals(1_000L, export.totalBytes)
            val item = store.items.single()
            assertEquals(if (format == ExportFormat.MP4) GalleryRoot.MOVIES else GalleryRoot.PICTURES, item.root)
            assertEquals(mimeType, item.mimeType)
            assertTrue(item.published)
            assertArrayEquals(files.files.single().readBytes(), item.bytes.toByteArray())
            // What an earlier run left goes first.
            assertEquals("leftovers ${item.root.name}", store.steps.first())
        }
    }

    @Test
    fun png_folderAndNumbers() = runTest {
        val files = files(3)
        val export = save(ExportFormat.PNG_SEQUENCE, files).export()
        assertEquals(
            listOf("Bouncing ball/Bouncing ball_001.png", "Bouncing ball/Bouncing ball_002.png") +
                "Bouncing ball/Bouncing ball_003.png",
            store.items.map { it.path },
        )
        files.files.forEachIndexed { index, file ->
            assertArrayEquals(file.readBytes(), store.items[index].bytes.toByteArray())
        }
        assertEquals(List(3) { Uri.parse("content://test/$it") }, export.uris)
        assertEquals("Pictures/Frameloop/Bouncing ball", export.path)
        assertEquals(3_000L, export.totalBytes)
        // Nothing shows before every file is there.
        assertTrue(store.steps.indexOf("publish 1") > store.steps.indexOf("write 3"))

        // Again: another folder, the same names in it.
        assertEquals("Pictures/Frameloop/Bouncing ball (2)", save(ExportFormat.PNG_SEQUENCE, files(2)).export().path)
        assertEquals("Bouncing ball (2)/Bouncing ball_002.png", store.items.last().path)
        assertEquals(5, store.items.size)
    }

    @Test
    fun sameName_oldFileKept() = runTest {
        val old = files()
        save(files = old)
        val new = ExportedFiles(listOf(tmp.newFile().apply { writeText("new") }), 3L)
        assertEquals("Movies/Frameloop/Bouncing ball (2).mp4", save(files = new).export().path)
        assertArrayEquals(old.files.single().readBytes(), store.items[0].bytes.toByteArray())
        assertEquals("new", store.items[1].bytes.toString())
        // A folder of the same name does not matter for a file, nor a file for a folder.
        assertEquals("Pictures/Frameloop/Bouncing ball.gif", save(ExportFormat.GIF).export().path)
        assertEquals("Pictures/Frameloop/Bouncing ball", save(ExportFormat.PNG_SEQUENCE).export().path)
    }

    /** A name nobody can be sure of must not keep the user from the file: at some point any name is taken. */
    @Test
    fun alwaysRenamed_savedAnyway() = runTest {
        store.renamesWhenPublished = true
        store.unseen += "Bouncing ball.mp4"
        (2..200).forEach { store.unseen += "Bouncing ball ($it).mp4" }
        assertEquals("Movies/Frameloop/Bouncing ball (6) (1).mp4", save().export().path)
        assertEquals("only the last stays", 1, store.items.size)
        assertEquals(6, store.steps.count { it.startsWith("write") })

        // Android 10 says so before anything is copied: every number is tried first.
        store.renamesWhenPublished = false
        store.items.clear()
        store.steps.clear()
        assertEquals("Movies/Frameloop/Bouncing ball (100) (1).mp4", save().export().path)
        assertEquals(1, store.steps.count { it.startsWith("write") })
        assertEquals(100, store.steps.count { it.startsWith("create") })
    }

    /** As Android 10 (at once), as later versions (only when published), and when the phone tells beforehand. */
    @Test
    fun hiddenFile_nextNumber() = runTest {
        for ((renamesWhenPublished, tellsUnseen) in listOf(false to false, true to false, true to true)) {
            val case = "renamesWhenPublished=$renamesWhenPublished, tellsUnseen=$tellsUnseen"
            store.renamesWhenPublished = renamesWhenPublished
            store.tellsUnseen = tellsUnseen
            store.items.clear()
            store.unseen.clear()
            store.unseen += "Bouncing ball.mp4"
            assertEquals(case, "Movies/Frameloop/Bouncing ball (2).mp4", save().export().path)
            assertEquals(case, listOf("Bouncing ball (2).mp4"), store.items.map { it.path })

            // Any image of the folder, not only the first: the whole export goes to another one.
            for (taken in listOf("001", "002")) {
                store.items.clear()
                store.steps.clear()
                store.unseen += "Bouncing ball/Bouncing ball_$taken.png"
                val export = save(ExportFormat.PNG_SEQUENCE, files(2)).export()
                assertEquals(case, "Pictures/Frameloop/Bouncing ball (2)", export.path)
                assertEquals(
                    case,
                    listOf("Bouncing ball (2)/Bouncing ball_001.png", "Bouncing ball (2)/Bouncing ball_002.png"),
                    store.items.map { it.path },
                )
                assertEquals(case, 2, export.uris.size)
                if (tellsUnseen) assertEquals("copied once", 2, store.steps.count { it.startsWith("write") })
                store.unseen -= "Bouncing ball/Bouncing ball_$taken.png"
            }
        }
    }

    @Test
    fun noFreeName_failed() = runTest {
        store.tellsUnseen = true
        store.unseen += "Bouncing ball.mp4"
        (2..200).forEach { store.unseen += "Bouncing ball ($it).mp4" }
        assertEquals(GallerySaveResult.Failed(ExportFailure.Other), save())
        assertTrue(store.items.isEmpty())
        assertEquals(0, store.steps.count { it.startsWith("create") })
        // Control: with one number free, the last that is tried, it is saved.
        store.unseen -= "Bouncing ball (100).mp4"
        assertEquals("Movies/Frameloop/Bouncing ball (100).mp4", save().export().path)
    }

    @Test
    fun strangeName_cleaned() = runTest {
        assertEquals("Movies/Frameloop/a_b.mp4", save(name = "a/b").export().path)
    }

    @Test
    fun cancel_leavesNothing() = runTest {
        for (at in listOf("create 2", "write 2", "publish 1", "publish 2", "publish 3")) {
            store.items.clear()
            store.steps.clear()
            var result: GallerySaveResult? = null
            lateinit var job: Job
            store.before = { if (it == at) job.cancel() }
            job = launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                result = save(ExportFormat.PNG_SEQUENCE, files(3))
            }
            job.join()
            assertTrue("$at reached", at in store.steps)
            assertNull(at, result)
            assertTrue(at, job.isCancelled)
            assertEquals("$at: ${store.steps}", 0, store.items.size)
        }
        // Control: not cancelled, they stay.
        store.before = {}
        save(ExportFormat.PNG_SEQUENCE, files(3)).export()
        assertEquals(3, store.items.count { it.published })
    }

    @Test
    fun fails_leavesNothing() = runTest {
        for (at in listOf("create 1", "create 2", "open 2", "write 1", "write 3", "publish 1", "publish 3")) {
            store.items.clear()
            store.steps.clear()
            store.before = { if (it == at) throw IOException("refused at $at") }
            assertEquals(at, GallerySaveResult.Failed(ExportFailure.Other), save(ExportFormat.PNG_SEQUENCE, files(3)))
            assertTrue("$at reached", at in store.steps)
            assertEquals(at, 0, store.items.size)
        }
        assertEquals(GallerySaveResult.Failed(ExportFailure.Other), save(files = ExportedFiles(emptyList(), 0L)))
        assertTrue(logger.entries.none { "refused at" in it.message || "Bouncing" in it.message })
    }

    @Test
    fun deleteFails_othersStillDeleted() = runTest {
        store.before = { if (it == "publish 3" || it == "delete 1") throw IOException("no") }
        assertEquals(GallerySaveResult.Failed(ExportFailure.Other), save(ExportFormat.PNG_SEQUENCE, files(3)))
        assertEquals(listOf("Bouncing ball/Bouncing ball_001.png"), store.items.map { it.path })
        assertTrue("delete 3" in store.steps)
    }

    @Test
    fun lowStorage_whenSaving() = runTest {
        // Full by what the system says.
        store.before = {
            if (it.startsWith("write")) throw IOException("write failed", ErrnoException("write", OsConstants.ENOSPC))
        }
        assertEquals(GallerySaveResult.Failed(ExportFailure.LowStorage(10)), save())
        // Full by the space left, whatever the error: the files are 25 MB.
        store.before = { if (it == "publish 1") throw IOException("failed", SQLiteFullException()) }
        assertEquals(GallerySaveResult.Failed(ExportFailure.LowStorage(10)), save())
        store.before = { if (it.startsWith("write")) throw IOException("failed") }
        free = 1_000_000L
        val big = ExportedFiles(files().files, 25_000_000L)
        assertEquals(GallerySaveResult.Failed(ExportFailure.LowStorage(30)), save(files = big))
        // Enough space: the permission, or anything else.
        free = 26_000_000L
        assertEquals(GallerySaveResult.Failed(ExportFailure.Other), save(files = big))
        store.before = { throw IOException("The gallery refused", SecurityException("no permission")) }
        assertEquals(GallerySaveResult.Failed(ExportFailure.Other), save(files = big))
    }
}
