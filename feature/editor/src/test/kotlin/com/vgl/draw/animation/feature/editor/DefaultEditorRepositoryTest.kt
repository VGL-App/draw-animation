package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.core.project.storage.CorruptReason
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectImport
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.editor.data.DefaultEditorRepository
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * [DefaultEditorRepository] over a store and device settings in memory (plan T-018 and T-019, section 4). The store
 * fails on every call that writes: the drawing screen of this version writes nothing into a project.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultEditorRepositoryTest {
    private val store = ReadOnlyStore()
    private val settings = MemorySettings()
    private val logger = RecordingAppLogger()
    private val repository = DefaultEditorRepository(store, settings, logger)

    @Test
    fun open_onlyReadable() = runTest {
        val project = sampleProject()
        store.result = ProjectReadResult.Ok(project)
        assertEquals(project, repository.open(SAMPLE_PROJECT_ID))
        assertEquals(listOf(SAMPLE_PROJECT_ID), store.reads)

        store.result = ProjectReadResult.NotFound
        assertNull(repository.open(SAMPLE_PROJECT_ID))
        store.result = ProjectReadResult.Corrupt(name = "Bouncing ball", reason = CorruptReason.INVALID_JSON)
        assertNull(repository.open(SAMPLE_PROJECT_ID))
        store.result = ProjectReadResult.NewerVersion(version = 99, name = "Bouncing ball")
        assertNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(4, store.reads.size)
    }

    @Test
    fun loadFrame_cellsAtCanvasSizeWithBackground() = runTest {
        val project = sampleProject()
        val frame = repository.loadFrame(project, frameIndex = 3, edited = emptyMap())
        assertEquals(1080, frame.width)
        assertEquals(1920, frame.height)
        assertEquals(FrameBackground.Solid(ProjectBackgroundColors.WHITE), frame.background)
        assertEquals(
            listOf<ProjectFile>(ProjectFile.Cell(project.frames[3].id, project.layers.single().id)),
            store.fileReads,
        )
        assertTrue(store.reads.isEmpty())
    }

    @Test
    fun loadFrame_editedThenStore_damagedIsEmpty_otherSizeScaled() = runTest {
        val project = sampleProject(layerCount = 4)
        val frameId = project.frames[3].id
        val (fromStore, both, damaged, small) = project.layers.map { it.id }
        store.files[ProjectFile.Cell(frameId, fromStore)] = png(1080, 1920, Color.RED)
        store.files[ProjectFile.Cell(frameId, both)] = png(1080, 1920, Color.RED)
        store.files[ProjectFile.Cell(frameId, damaged)] = byteArrayOf(1, 2, 3)
        store.files[ProjectFile.Cell(frameId, small)] = png(100, 200, Color.RED)

        val frame = repository.loadFrame(project, frameIndex = 3, edited = mapOf(both to png(1080, 1920, Color.BLUE)))
        val cells = frame.layers
        assertEquals(4, cells.size)
        assertEquals(project.layers.map { it.id }, cells.map { it.layerId })
        assertTrue(cells.none { it.edited })

        // The saved cell.
        assertEquals(Color.RED, cells[0].bitmap?.getPixel(540, 960))
        // The strokes not saved yet win over the saved cell, which is not even read.
        assertEquals(Color.BLUE, cells[1].bitmap?.getPixel(540, 960))
        assertFalse(ProjectFile.Cell(frameId, both) in store.fileReads)
        // No image: an empty cell, and a warning without any id.
        assertNull(cells[2].bitmap)
        assertEquals(listOf("Cell image unreadable"), warnings())
        // A cell of another size is brought to the size of the canvas.
        val scaled = cells[3].bitmap
        assertEquals(1080, scaled?.width)
        assertEquals(1920, scaled?.height)
        assertEquals(Color.RED, scaled?.getPixel(1070, 1910))
        // Every cell can be drawn on.
        assertEquals(listOf(true, true, true), listOf(cells[0], cells[1], cells[3]).map { it.bitmap?.isMutable })
        assertEquals(Bitmap.Config.ARGB_8888, scaled?.config)
    }

    @Test
    fun loadFrame_photoBackground_missingIsWhite() = runTest {
        val project = sampleProject(background = Background.Photo("jpg"))
        val missing = repository.loadFrame(project, frameIndex = 0, edited = emptyMap())
        assertEquals(FrameBackground.Solid(ProjectBackgroundColors.WHITE), missing.background)
        assertEquals(listOf("Background image unreadable"), warnings())

        store.files[ProjectFile.Background("jpg")] = png(400, 300, Color.GREEN)
        val background = repository.loadFrame(project, frameIndex = 0, edited = emptyMap()).background
        assertTrue("was $background", background is FrameBackground.Photo)
        background as FrameBackground.Photo
        assertEquals(Color.GREEN, background.photo.getPixel(10, 10))
        assertEquals(ProjectBackgroundColors.WHITE, background.gapArgb)
        assertEquals(1, warnings().size)
    }

    @Test
    fun loadFrame_storeFails_throwsIOException() = runTest {
        val project = sampleProject()
        // Control: the same frame is read while the store works.
        assertEquals(1, repository.loadFrame(project, frameIndex = 0, edited = emptyMap()).layers.size)

        store.failFileReads = true
        val error = runCatching { repository.loadFrame(project, frameIndex = 0, edited = emptyMap()) }.exceptionOrNull()
        assertTrue("was $error", error is IOException)
    }

    @Test
    fun packThenLoad_roundTrips() = runTest {
        val project = sampleProject()
        val layerId = project.layers.single().id
        val frame = repository.loadFrame(project, frameIndex = 0, edited = emptyMap())
        // Nothing drawn: nothing to keep.
        assertTrue(repository.packEdited(frame).isEmpty())

        val brush = EditorBrushDefaults.pencil(project.background)
        val line = Stroke(brush, listOf(StrokePoint(100f, 100f, 1f), StrokePoint(300f, 100f, 1f)))
        assertTrue(frame.commit(layerId, line))
        val packed = repository.packEdited(frame)
        assertEquals(setOf(layerId), packed.keys)
        // Packing leaves the mark: the frame it was asked for is one already left behind.
        assertTrue(frame.layers.single().edited)

        val again = repository.loadFrame(project, frameIndex = 0, edited = packed)
        val image = again.layers.single().bitmap
        assertEquals(brush.argb, image?.getPixel(200, 100))
        assertEquals(Color.TRANSPARENT, image?.getPixel(200, 110))
        assertEquals(true, image?.isMutable)
        assertFalse(again.layers.single().edited)
        // The strokes came from memory, not from the project.
        assertEquals(1, store.fileReads.size)
    }

    @Test
    fun firstStroke_readAndWrittenOnDevice() = runTest {
        assertFalse(repository.firstStrokeDrawn())
        assertTrue(repository.markFirstStrokeDrawn())
        assertTrue(repository.firstStrokeDrawn())
        assertEquals(1, settings.marks)
    }

    private fun warnings(): List<String> = logger.entries.filter { it.level == LogLevel.WARN }.map { it.message }

    private fun png(width: Int, height: Int, color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** The mark in memory; the other settings are not the drawing screen's. */
    private class MemorySettings : DeviceSettingsRepository {
        private val mark = MutableStateFlow(false)
        var marks = 0
            private set

        override val defaultFrameRate: Flow<Int> get() = error("not used by the drawing screen")
        override val defaultAspectRatio: Flow<String> get() = error("not used by the drawing screen")
        override val stylusPressure: Flow<Boolean> get() = error("not used by the drawing screen")
        override val firstStrokeDrawn: Flow<Boolean> = mark

        override suspend fun setDefaultFrameRate(frameRate: Int) {
            error("not used by the drawing screen")
        }

        override suspend fun setDefaultAspectRatio(aspectRatio: String) {
            error("not used by the drawing screen")
        }

        override suspend fun setStylusPressure(enabled: Boolean) {
            error("not used by the drawing screen")
        }

        override suspend fun markFirstStrokeDrawn(): Boolean {
            marks++
            mark.value = true
            return true
        }
    }

    /**
     * Answers [read] with [result] and [readFile] from [files] (an [IOException] while [failFileReads]); any call that
     * writes fails the test.
     */
    private class ReadOnlyStore : ProjectStore {
        var result: ProjectReadResult = ProjectReadResult.NotFound
        val reads = mutableListOf<ProjectId>()
        val files = mutableMapOf<ProjectFile, ByteArray>()
        val fileReads = mutableListOf<ProjectFile>()
        var failFileReads = false

        override suspend fun read(id: ProjectId): ProjectReadResult {
            reads += id
            return result
        }

        override suspend fun ids(): List<ProjectId> = error("not used by the drawing screen")

        override suspend fun write(project: Project) {
            error("the drawing screen never writes")
        }

        override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? {
            fileReads += file
            if (failFileReads) throw IOException("unreadable project folder")
            return files[file]
        }

        override suspend fun writeFile(id: ProjectId, file: ProjectFile, bytes: ByteArray) {
            error("the drawing screen never writes")
        }

        override suspend fun deleteFile(id: ProjectId, file: ProjectFile) {
            error("the drawing screen never writes")
        }

        override suspend fun delete(id: ProjectId) {
            error("the drawing screen never writes")
        }

        override suspend fun deleteIncomplete(): Int = error("the drawing screen never writes")

        override suspend fun beginImport(): ProjectImport = error("the drawing screen never writes")

        override suspend fun deleteAbandonedImports(): Int = error("the drawing screen never writes")
    }
}
