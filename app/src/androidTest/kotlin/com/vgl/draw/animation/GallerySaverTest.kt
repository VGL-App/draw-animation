package com.vgl.draw.animation

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.MediaStore.MediaColumns
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.data.GallerySaveResult
import com.vgl.draw.animation.feature.export.data.SavedExport
import com.vgl.draw.animation.feature.export.data.createGallerySaver
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Saves into the real gallery of the device and reads it back: how it renames a file whose name is taken is known only
 * there. The names hold a random part, and every entry with it is deleted at the end.
 */
@RunWith(AndroidJUnit4::class)
class GallerySaverTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val root = File(context.cacheDir, "gallery-saver-test")
    private val saver = createGallerySaver(context, RecordingAppLogger())
    private val name = "Test ${UUID.randomUUID().toString().take(8)}"

    private class Row(val uri: Uri, val folder: String, val name: String, val pending: Int)

    @After
    fun deleteAll() {
        rows().forEach { context.contentResolver.delete(it.uri, null, null) }
        root.deleteRecursively()
    }

    @Test
    fun mp4_savedTwice() = savedTwice(ExportFormat.MP4, "Movies/Frameloop/", ".mp4")

    @Test
    fun gif_savedTwice() = savedTwice(ExportFormat.GIF, "Pictures/Frameloop/", ".gif")

    private fun savedTwice(format: ExportFormat, folder: String, extension: String) {
        val first = files(1, extension)
        val second = files(1, extension)
        assertEquals("$folder$name$extension", save(format, first).path)
        val saved = save(format, second)

        assertEquals("$folder$name (2)$extension", saved.path)
        val rows = rows().sortedBy { it.name.length }
        assertEquals(listOf("$name$extension", "$name (2)$extension"), rows.map { it.name })
        assertEquals(listOf(folder, folder), rows.map { it.folder })
        assertEquals(listOf(0, 0), rows.map { it.pending })
        assertArrayEquals(first.files.single().readBytes(), read(rows[0].uri))
        assertArrayEquals(second.files.single().readBytes(), read(saved.uris.single()))
    }

    @Test
    fun png_savedTwice() {
        val first = files(3, ".png")
        val saved = save(ExportFormat.PNG_SEQUENCE, first)
        assertEquals("Pictures/Frameloop/$name", saved.path)
        assertEquals("Pictures/Frameloop/$name (2)", save(ExportFormat.PNG_SEQUENCE, files(3, ".png")).path)

        first.files.forEachIndexed { index, file -> assertArrayEquals(file.readBytes(), read(saved.uris[index])) }
        val names = listOf("${name}_001.png", "${name}_002.png", "${name}_003.png")
        val byFolder = rows().groupBy { it.folder }
        assertEquals(setOf("Pictures/Frameloop/$name/", "Pictures/Frameloop/$name (2)/"), byFolder.keys)
        byFolder.values.forEach { rows ->
            assertEquals(names.first(), rows.minOf { it.name })
            assertEquals(3, rows.size)
            assertTrue(rows.all { it.pending == 0 })
        }
        assertEquals(names, byFolder.getValue("Pictures/Frameloop/$name/").map { it.name }.sorted())
    }

    /** A file of another app, or of an earlier installation: this app does not see it, and must not mix with it. */
    @Test
    fun takenByAnotherOwner_nextNumber() {
        shell("mkdir -p /sdcard/Movies/Frameloop '/sdcard/Pictures/Frameloop/$name'")
        shell("cp /system/etc/hosts '/sdcard/Movies/Frameloop/$name.mp4'")
        shell("cp /system/etc/hosts '/sdcard/Pictures/Frameloop/$name/${name}_002.png'")
        try {
            assertEquals("Movies/Frameloop/$name (2).mp4", save(ExportFormat.MP4, files(1, ".mp4")).path)
            assertEquals("Pictures/Frameloop/$name (2)", save(ExportFormat.PNG_SEQUENCE, files(2, ".png")).path)
            assertEquals(
                setOf("$name (2).mp4", "${name}_001.png", "${name}_002.png"),
                rows().filter { "(2)" in it.folder + it.name }.map { it.name }.toSet(),
            )
        } finally {
            shell("rm '/sdcard/Movies/Frameloop/$name.mp4' '/sdcard/Pictures/Frameloop/$name/${name}_002.png'")
        }
    }

    /** As the shell user, which owns what it makes. */
    private fun shell(command: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val (output, input) = automation.executeShellCommandRw("sh")
        ParcelFileDescriptor.AutoCloseOutputStream(input).use { it.write(command.toByteArray()) }
        ParcelFileDescriptor.AutoCloseInputStream(output).use { it.readBytes() }
    }

    @Test
    fun cancel_leavesNothing() = runBlocking {
        val files = files(300, ".png")
        var result: GallerySaveResult? = null
        val job = launch(Dispatchers.Default) {
            result = saver.save(project(), options(ExportFormat.PNG_SEQUENCE), files)
        }
        while (job.isActive && rows().size < 3) delay(5)
        assertTrue("some files are there", rows().isNotEmpty())
        job.cancel()
        job.join()
        assertEquals("cancelled in the middle", null, result)
        assertEquals(emptyList<String>(), rows().map { it.name })

        // Nor an empty folder that takes the name, also when the user deletes the images later.
        repeat(2) {
            assertEquals("Pictures/Frameloop/$name", save(ExportFormat.PNG_SEQUENCE, files(2, ".png")).path)
            rows().forEach { context.contentResolver.delete(it.uri, null, null) }
        }
    }

    private fun save(format: ExportFormat, files: ExportedFiles): SavedExport = runBlocking {
        val result = saver.save(project(), options(format), files)
        assertTrue("$result", result is GallerySaveResult.Saved)
        (result as GallerySaveResult.Saved).export
    }

    private fun options(format: ExportFormat) = ExportOptions(format, Resolution.P720, watermark = false)

    /** Files with contents of their own; the gallery does not look inside. */
    private fun files(count: Int, extension: String): ExportedFiles {
        root.mkdirs()
        val files = List(count) {
            File.createTempFile("source", extension, root).apply { writeBytes(name.toByteArray() + ByteArray(5_000)) }
        }
        return ExportedFiles(files, files.sumOf { it.length() })
    }

    private fun read(uri: Uri): ByteArray = context.contentResolver.openInputStream(uri)!!.use { it.readBytes() }

    /** Everything of this test in the gallery, also what is not published. */
    @Suppress("DEPRECATION")
    private fun rows(): List<Row> = listOf(
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
    ).flatMap { collection ->
        val columns = arrayOf(
            MediaColumns._ID,
            MediaColumns.RELATIVE_PATH,
            MediaColumns.DISPLAY_NAME,
            MediaColumns.IS_PENDING,
        )
        val uri = MediaStore.setIncludePending(collection)
        context.contentResolver.query(uri, columns, "${MediaColumns.DISPLAY_NAME} LIKE ?", arrayOf("$name%"), null)!!
            .use {
                buildList {
                    while (it.moveToNext()) {
                        val row = ContentUris.withAppendedId(collection, it.getLong(0))
                        add(Row(row, it.getString(1), it.getString(2), it.getInt(3)))
                    }
                }
            }
    }

    private fun project(): Project = Project.create(
        id = ProjectId.random(),
        name = name,
        aspectRatio = AspectRatio.SQUARE_1_1,
        resolution = Resolution.P720,
        frameRate = FrameRate.FPS_12,
        background = Background.Solid(BackgroundColor.WHITE),
        firstLayerName = "Layer 1",
        nowMillis = 0L,
    )
}
