package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.core.project.render.FrameComposer
import com.vgl.draw.animation.core.project.render.ProjectThumbnails
import com.vgl.draw.animation.core.project.render.ThumbnailResult
import com.vgl.draw.animation.core.project.repository.NewProject
import com.vgl.draw.animation.core.project.repository.ProjectFailure
import com.vgl.draw.animation.core.project.repository.ProjectListItem
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.repository.ProjectResult
import com.vgl.draw.animation.core.project.storage.CorruptReason
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectImport
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.editor.data.DefaultEditorRepository
import com.vgl.draw.animation.feature.editor.data.PlaybackFrames
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.LayerCell
import com.vgl.draw.animation.feature.editor.drawing.OnionFrames
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.commitStep
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * [DefaultEditorRepository] over a store and device settings in memory (plan T-018, T-019 and T-020, section 4). The
 * store fails on every call that writes, but for sound files (plan T-032): the drawing screen writes cells only
 * through `ProjectRepository.saveCells` ([MemoryProjects] here, which puts them where the store reads them), never
 * into the store itself.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultEditorRepositoryTest {
    private val store = ReadOnlyStore()
    private val projects = MemoryProjects(store.files)
    private val thumbnails = CountingThumbnails()
    private val settings = MemorySettings()
    private val logger = RecordingAppLogger()

    // The reference layer (plan T-036) has its own test: here it only has to be there.
    private val references = FakeEditorRepository()

    @get:Rule
    val tempFolder = TemporaryFolder()

    /** The DataStore file of the pressure switches; one DataStore at a time per file. */
    private val preferencesFile by lazy { File(tempFolder.newFolder(), "test.preferences_pb") }
    private var dataStoreScope: CoroutineScope? = null
    private val repository by lazy { newRepository() }

    /**
     * Another repository over the same project files and DataStore file, as after the app was opened again. The
     * DataStore of the repository before it is closed first, and waited for: DataStore lets go of its file only once
     * its job has completed, and a second DataStore on a file still held fails ("multiple DataStores active").
     */
    private fun newRepository(): DefaultEditorRepository {
        closeDataStore()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { dataStoreScope = it }
        val dataStore = PreferenceDataStoreFactory.create(scope = scope) { preferencesFile }
        return DefaultEditorRepository(store, projects, thumbnails, settings, logger, dataStore, references, references)
    }

    @After
    fun closeDataStore() {
        val scope = dataStoreScope ?: return
        dataStoreScope = null
        runBlocking { scope.coroutineContext.job.cancelAndJoin() }
    }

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

    @Test
    fun savedCells_comeBackInNewRepository() = runTest {
        val project = sampleProject()
        val layerId = project.layers.single().id
        // Control: before anything is saved, a new repository reads an empty cell.
        assertNull(newRepository().loadFrame(project, frameIndex = 0, edited = emptyMap()).layers.single().bitmap)

        val frame = repository.loadFrame(project, frameIndex = 0, edited = emptyMap())
        val brush = EditorBrushDefaults.pencil(project.background)
        val line = Stroke(brush, listOf(StrokePoint(100f, 100f, 1f), StrokePoint(300f, 100f, 1f)))
        assertTrue(frame.commit(layerId, line))
        val packed = repository.pack(frame.takeEdited())
        assertEquals(setOf(layerId), packed.keys)
        assertEquals(SaveOutcome.SAVED, repository.saveCells(project.id, mapOf(frame.frameId to packed)))

        // The app is opened again: nothing in memory, the stroke comes from the project.
        val again = newRepository().loadFrame(project, frameIndex = 0, edited = emptyMap())
        val image = again.layers.single().bitmap
        assertEquals(brush.argb, image?.getPixel(200, 100))
        assertEquals(Color.TRANSPARENT, image?.getPixel(200, 110))
        assertFalse(again.layers.single().edited)
        assertSame(packed.getValue(layerId), store.files[ProjectFile.Cell(frame.frameId, layerId)])
    }

    @Test
    fun saveCells_passesCellsToProjectRepository() = runTest {
        val first = ByteArray(1)
        val second = ByteArray(2)
        val third = ByteArray(3)
        val cells = mapOf(
            sampleFrameId(1) to mapOf(sampleLayerId(1) to first, sampleLayerId(2) to second),
            sampleFrameId(2) to mapOf(sampleLayerId(1) to third),
        )

        assertEquals(SaveOutcome.SAVED, repository.saveCells(SAMPLE_PROJECT_ID, cells))

        val (id, given) = projects.saved.single()
        assertEquals(SAMPLE_PROJECT_ID, id)
        assertEquals(3, given.size)
        assertSame(first, given[ProjectFile.Cell(sampleFrameId(1), sampleLayerId(1))])
        assertSame(second, given[ProjectFile.Cell(sampleFrameId(1), sampleLayerId(2))])
        assertSame(third, given[ProjectFile.Cell(sampleFrameId(2), sampleLayerId(1))])
    }

    @Test
    fun saveCells_failures_mapToOutcomes() = runTest {
        val cells = mapOf(sampleFrameId(1) to mapOf(sampleLayerId(1) to ByteArray(1)))
        // Control: a write that works.
        assertEquals(SaveOutcome.SAVED, repository.saveCells(SAMPLE_PROJECT_ID, cells))

        val expected = mapOf(
            ProjectFailure.NO_SPACE to SaveOutcome.NO_SPACE,
            ProjectFailure.WRITE_FAILED to SaveOutcome.FAILED,
            ProjectFailure.NOT_FOUND to SaveOutcome.GONE,
            ProjectFailure.UNREADABLE to SaveOutcome.GONE,
        )
        assertEquals(ProjectFailure.entries.toSet(), expected.keys)
        expected.forEach { (failure, outcome) ->
            projects.failure = failure
            assertEquals("$failure", outcome, repository.saveCells(SAMPLE_PROJECT_ID, cells))
        }
        assertTrue(warnings().isEmpty())

        // A layer below that throws is a failed write too, logged without any id.
        projects.failure = null
        projects.throws = true
        assertEquals(SaveOutcome.FAILED, repository.saveCells(SAMPLE_PROJECT_ID, cells))
        assertEquals(listOf("Cells not saved: IOException"), warnings())
        assertEquals(6, projects.saved.size)
    }

    @Test
    fun pack_encodesPngAndRecycles() = runTest {
        val project = sampleProject()
        val layerId = project.layers.single().id
        val frame = repository.loadFrame(project, frameIndex = 0, edited = emptyMap())
        val brush = EditorBrushDefaults.pencil(project.background)
        val line = Stroke(brush, listOf(StrokePoint(100f, 100f, 1f), StrokePoint(300f, 100f, 1f)))
        assertTrue(frame.commit(layerId, line))
        val images = frame.takeEdited()
        assertEquals(setOf(layerId), images.keys)
        assertFalse(images.getValue(layerId).isRecycled)

        val packed = repository.pack(images)

        assertEquals(setOf(layerId), packed.keys)
        assertTrue(images.getValue(layerId).isRecycled)
        val bytes = packed.getValue(layerId)
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals(1080, decoded.width)
        assertEquals(1920, decoded.height)
        assertEquals(brush.argb, decoded.getPixel(200, 100))
        assertEquals(Color.TRANSPARENT, decoded.getPixel(200, 110))
        // The cell on the screen is not the image that was packed.
        assertEquals(false, frame.layers.single().bitmap?.isRecycled)
    }

    @Test
    fun pngNotMade_throwsIOException_neverPartBytes() = runTest {
        val project = sampleProject()
        val layerId = project.layers.single().id
        val brush = EditorBrushDefaults.pencil(project.background)
        val line = Stroke(brush, listOf(StrokePoint(100f, 100f, 1f), StrokePoint(300f, 100f, 1f)))
        // Compress writes a few bytes, then answers false, as a PNG cut short.
        // A DataStore of its own: this repository never reads the pressure switches.
        val prefs = PreferenceDataStoreFactory.create(scope = backgroundScope) {
            File(tempFolder.newFolder(), "unused.preferences_pb")
        }
        val failing = DefaultEditorRepository(
            store,
            projects,
            thumbnails,
            settings,
            logger,
            prefs,
            references,
            references,
        ) { _, out ->
            out.write(byteArrayOf(1, 2, 3))
            false
        }
        val frame = failing.loadFrame(project, frameIndex = 0, edited = emptyMap())
        assertTrue(frame.commit(layerId, line))

        assertTrue(runCatching { failing.packEdited(frame) }.exceptionOrNull() is IOException)
        // Control: the same cell with the real compress gives PNG.
        assertTrue(repository.packEdited(frame).getValue(layerId).isNotEmpty())

        val images = frame.takeEdited()
        assertTrue(runCatching { failing.pack(images) }.exceptionOrNull() is IOException)
        assertTrue("the copies are recycled also when packing fails", images.getValue(layerId).isRecycled)

        val patch = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        assertTrue(runCatching { failing.packPatch(patch) }.exceptionOrNull() is IOException)
        assertTrue(repository.packPatch(patch).isNotEmpty())
    }

    @Test
    fun saveLayers_writesOnlyLayers() = runTest {
        val project = sampleProject(layerCount = 3)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        val (bottom, middle, top) = project.layers
        val layers = listOf(top, bottom.copy(visible = false), middle)

        assertEquals(SaveOutcome.SAVED, repository.saveLayers(SAMPLE_PROJECT_ID, layers))

        // Written, then read back as the next opening would: the new layers, everything else as it was.
        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(layers, reread.layers)
        assertEquals(project.copy(layers = layers), reread)
        assertEquals(1, projects.savedProjects.size)
    }

    @Test
    fun saveLayers_missingProject_gone_failuresMapped() = runTest {
        store.result = ProjectReadResult.NotFound
        assertEquals(SaveOutcome.GONE, repository.saveLayers(SAMPLE_PROJECT_ID, sampleProject().layers))
        assertTrue(projects.savedProjects.isEmpty())

        store.result = ProjectReadResult.Ok(sampleProject())
        projects.failure = ProjectFailure.NO_SPACE
        assertEquals(SaveOutcome.NO_SPACE, repository.saveLayers(SAMPLE_PROJECT_ID, sampleProject().layers))
        projects.failure = null
        projects.throws = true
        assertEquals(SaveOutcome.FAILED, repository.saveLayers(SAMPLE_PROJECT_ID, sampleProject().layers))
        assertEquals(listOf("Layers not saved: IOException"), warnings())
    }

    @Test
    fun saveFrameRate_writesOnlyRate() = runTest {
        val project = sampleProject(layerCount = 2)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }

        assertEquals(SaveOutcome.SAVED, repository.saveFrameRate(SAMPLE_PROJECT_ID, FrameRate.FPS_24))

        // Written, then read back as the next opening would: the new rate, everything else as it was.
        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(project.copy(frameRate = FrameRate.FPS_24), reread)
        assertEquals(1, projects.savedProjects.size)
    }

    @Test
    fun saveFrameRate_missingProject_gone_failuresMapped() = runTest {
        store.result = ProjectReadResult.NotFound
        assertEquals(SaveOutcome.GONE, repository.saveFrameRate(SAMPLE_PROJECT_ID, FrameRate.FPS_6))
        assertTrue(projects.savedProjects.isEmpty())

        store.result = ProjectReadResult.Ok(sampleProject())
        projects.failure = ProjectFailure.NO_SPACE
        assertEquals(SaveOutcome.NO_SPACE, repository.saveFrameRate(SAMPLE_PROJECT_ID, FrameRate.FPS_6))
        projects.failure = null
        projects.throws = true
        assertEquals(SaveOutcome.FAILED, repository.saveFrameRate(SAMPLE_PROJECT_ID, FrameRate.FPS_6))
        assertEquals(listOf("Frame rate not saved: IOException"), warnings())
    }

    @Test
    fun saveCamera_writesOnlySwitch_failuresMapped() = runTest {
        val project = sampleProject(layerCount = 2)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        assertEquals(SaveOutcome.SAVED, repository.saveCamera(SAMPLE_PROJECT_ID, CameraSettings(enabled = true)))
        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(project.copy(camera = CameraSettings(enabled = true)), reread)

        projects.failure = ProjectFailure.NO_SPACE
        assertEquals(SaveOutcome.NO_SPACE, repository.saveCamera(SAMPLE_PROJECT_ID, CameraSettings()))
        projects.failure = null
        projects.throws = true
        assertEquals(SaveOutcome.FAILED, repository.saveCamera(SAMPLE_PROJECT_ID, CameraSettings()))
        assertEquals(listOf("Camera not saved: IOException"), warnings())
        store.result = ProjectReadResult.NotFound
        assertEquals(SaveOutcome.GONE, repository.saveCamera(SAMPLE_PROJECT_ID, CameraSettings()))
    }

    @Test
    fun saveLessonStep_onlyTheStep() = runTest {
        val project = sampleLessonProject(step = 1)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        assertEquals(SaveOutcome.SAVED, repository.saveLessonStep(SAMPLE_PROJECT_ID, 4))
        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(project.copy(kind = ProjectKind.Lesson(SAMPLE_LESSON_ID, step = 4)), reread)

        projects.failure = ProjectFailure.NO_SPACE
        assertEquals(SaveOutcome.NO_SPACE, repository.saveLessonStep(SAMPLE_PROJECT_ID, 5))
        projects.failure = null
        projects.throws = true
        assertEquals(SaveOutcome.FAILED, repository.saveLessonStep(SAMPLE_PROJECT_ID, 5))
        assertEquals(listOf("Lesson step not saved: IOException"), warnings())
        store.result = ProjectReadResult.NotFound
        assertEquals(SaveOutcome.GONE, repository.saveLessonStep(SAMPLE_PROJECT_ID, 5))
    }

    @Test
    fun saveLessonStep_regularProject_writesNothing() = runTest {
        var writes = 0
        store.result = ProjectReadResult.Ok(sampleProject())
        projects.onSave = { writes++ }
        assertEquals(SaveOutcome.SAVED, repository.saveLessonStep(SAMPLE_PROJECT_ID, 4))
        assertEquals(0, writes)
        store.result = ProjectReadResult.Ok(sampleLessonProject())
        repository.saveLessonStep(SAMPLE_PROJECT_ID, 4)
        assertEquals("control: a lesson is written", 1, writes)
    }

    /**
     * Frames 1 and 3 have a key, frame 2 is between: its scene is half way (spec editor, KB-15, criterion 2). Every
     * cell is red on its left half, so the edge of the red says where the scene is.
     */
    @Test
    fun openPlayback_throughTheCamera_offAtTheOrigin() = runTest {
        val plain = sampleProject(frameCount = 3)
        val project = plain.copy(
            camera = CameraSettings(enabled = true),
            frames = plain.frames.mapIndexed { i, frame ->
                when (i) {
                    0 -> frame.copy(cameraKey = CameraKey(0f, 0f, 1f, 0f))
                    2 -> frame.copy(cameraKey = CameraKey(0.4f, 0f, 1f, 0f))
                    else -> frame
                }
            },
        )
        val half = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        Canvas(half).drawRect(0f, 0f, 540f, 1920f, Paint().apply { color = Color.RED })
        val bytes = ByteArrayOutputStream().also { half.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        project.frames.forEach { store.files[ProjectFile.Cell(it.id, project.layers.single().id)] = bytes }

        suspend fun redFrom(shown: Project, index: Int): Int {
            val image = repository.openPlayback(shown, emptyMap(), emptyMap()).frame(index)
            return (0 until image.width).first { image.getPixel(it, 480) == Color.RED }
        }
        assertEquals(listOf(0, 108, 216), listOf(0, 1, 2).map { redFrom(project, it) })
        val off = project.copy(camera = CameraSettings(enabled = false))
        assertEquals(listOf(0, 0, 0), listOf(0, 1, 2).map { redFrom(off, it) })
    }

    @Test
    fun saveLayers_writesExtraUnlocked() = runTest {
        val project = sampleProject(layerCount = 3)
        assertFalse(project.extraLayersUnlocked)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }

        val outcome = repository.saveLayers(SAMPLE_PROJECT_ID, project.layers, extraLayersUnlocked = true)
        assertEquals(SaveOutcome.SAVED, outcome)

        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertTrue(reread.extraLayersUnlocked)
        assertEquals(project.copy(extraLayersUnlocked = true), reread)
    }

    @Test
    fun saveLayers_neverLocksAgain() = runTest {
        val open = sampleProject(layerCount = 3).copy(extraLayersUnlocked = true)
        store.result = ProjectReadResult.Ok(open)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }

        assertEquals(SaveOutcome.SAVED, repository.saveLayers(SAMPLE_PROJECT_ID, open.layers))
        assertTrue(checkNotNull(repository.open(SAMPLE_PROJECT_ID)).extraLayersUnlocked)

        // Control: the same call on a project not opened leaves it closed.
        store.result = ProjectReadResult.Ok(open.copy(extraLayersUnlocked = false))
        assertEquals(SaveOutcome.SAVED, repository.saveLayers(SAMPLE_PROJECT_ID, open.layers))
        assertFalse(checkNotNull(repository.open(SAMPLE_PROJECT_ID)).extraLayersUnlocked)
    }

    @Test
    fun saveFrames_writesFrames_keepsLayersAndName() = runTest {
        val project = sampleProject(frameCount = 4, layerCount = 2)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        val (a, b, c, d) = project.frames
        val frames = listOf(d, a, c.copy(hold = 2))

        assertEquals(SaveOutcome.SAVED, repository.saveFrames(SAMPLE_PROJECT_ID, frames))

        // Written, then read back as the next opening would: the new frames, everything else as it was.
        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(frames, reread.frames)
        assertEquals(project.copy(frames = frames), reread)
        assertEquals(1, projects.savedProjects.size)
        assertFalse(b in reread.frames)
    }

    @Test
    fun saveFrames_projectGone_isGone_failuresMapped() = runTest {
        store.result = ProjectReadResult.NotFound
        assertEquals(SaveOutcome.GONE, repository.saveFrames(SAMPLE_PROJECT_ID, sampleProject().frames))
        assertTrue(projects.savedProjects.isEmpty())

        store.result = ProjectReadResult.Ok(sampleProject())
        projects.failure = ProjectFailure.NO_SPACE
        assertEquals(SaveOutcome.NO_SPACE, repository.saveFrames(SAMPLE_PROJECT_ID, sampleProject().frames))
        projects.failure = ProjectFailure.WRITE_FAILED
        assertEquals(SaveOutcome.FAILED, repository.saveFrames(SAMPLE_PROJECT_ID, sampleProject().frames))
        projects.failure = null
        projects.throws = true
        assertEquals(SaveOutcome.FAILED, repository.saveFrames(SAMPLE_PROJECT_ID, sampleProject().frames))
        assertEquals(listOf("Frames not saved: IOException"), warnings())
    }

    @Test
    fun addSound_writesFile_thenProjectJson() = runTest {
        val project = sampleProject()
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        val voice = sampleVoice()
        val bytes = byteArrayOf(9, 8, 7)

        assertEquals(SaveOutcome.SAVED, repository.addSound(SAMPLE_PROJECT_ID, voice, bytes))

        val file = ProjectFile.Sound(voice.id, "m4a")
        assertEquals(listOf(file), store.soundWrites)
        assertTrue(bytes.contentEquals(store.files[file]))
        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(listOf(voice), reread.sounds)
        assertEquals(project.copy(sounds = listOf(voice)), reread)
    }

    @Test
    fun addSound_projectSaveFails_deletesFile() = runTest {
        store.result = ProjectReadResult.Ok(sampleProject())
        projects.failure = ProjectFailure.WRITE_FAILED
        val music = sampleMusic()

        assertEquals(SaveOutcome.FAILED, repository.addSound(SAMPLE_PROJECT_ID, music, byteArrayOf(1)))

        val file = ProjectFile.Sound(music.id, "mp3")
        assertEquals(listOf(file), store.soundWrites)
        assertEquals(listOf(file), store.soundDeletes)
        assertNull(store.files[file])
        projects.failure = ProjectFailure.NO_SPACE
        assertEquals(SaveOutcome.NO_SPACE, repository.addSound(SAMPLE_PROJECT_ID, music, byteArrayOf(1)))
        assertNull(store.files[file])
    }

    /**
     * The sound file is far larger than `project.json`, so a full device shows here first: it is said to be full, not
     * a plain failure, and nothing of the sound stays (review of RUN-20261221-01, point 3).
     */
    @Test
    fun addSound_deviceFullWhileCopying_isNoSpace_deletesFile() = runTest {
        store.result = ProjectReadResult.Ok(sampleProject())
        val music = sampleMusic()
        val file = ProjectFile.Sound(music.id, "mp3")
        val full = listOf(
            IOException("write failed: ENOSPC (No space left on device)"),
            IOException("cannot write", IOException("No space left on device")),
        )
        full.forEachIndexed { index, error ->
            store.soundWriteError = error
            assertEquals(SaveOutcome.NO_SPACE, repository.addSound(SAMPLE_PROJECT_ID, music, byteArrayOf(1)))
            assertEquals(index + 1, store.soundDeletes.size)
        }
        // Any other error stays a plain failure.
        store.soundWriteError = IOException("cannot write")
        assertEquals(SaveOutcome.FAILED, repository.addSound(SAMPLE_PROJECT_ID, music, byteArrayOf(1)))
        assertEquals(listOf(file, file, file), store.soundDeletes)
        assertTrue(projects.savedProjects.isEmpty())
    }

    @Test
    fun addSound_missingProject_returnsGone() = runTest {
        store.result = ProjectReadResult.NotFound
        assertEquals(SaveOutcome.GONE, repository.addSound(SAMPLE_PROJECT_ID, sampleMusic(), byteArrayOf(1)))
        assertTrue(store.soundWrites.isEmpty())
        assertTrue(projects.savedProjects.isEmpty())
    }

    @Test
    fun addSound_startFrameNotInProjectJson_writesNothing() = runTest {
        store.result = ProjectReadResult.Ok(sampleProject(frameCount = 4))
        // Frame 8 is not in project.json: writing it would make the project unreadable ("sound starts at no frame").
        assertEquals(SaveOutcome.FAILED, repository.addSound(SAMPLE_PROJECT_ID, sampleVoice(8), byteArrayOf(1)))
        assertTrue(store.soundWrites.isEmpty())
        assertTrue(projects.savedProjects.isEmpty())
        // Control: frame 3 is there.
        assertEquals(SaveOutcome.SAVED, repository.addSound(SAMPLE_PROJECT_ID, sampleVoice(3), byteArrayOf(1)))
    }

    @Test
    fun saveLayers_afterAddSound_keepsSounds() = runTest {
        store.result = ProjectReadResult.Ok(sampleProject(layerCount = 2))
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        repository.addSound(SAMPLE_PROJECT_ID, sampleMusic(), byteArrayOf(1))
        val layers = sampleProject(layerCount = 2).layers.reversed()
        assertEquals(SaveOutcome.SAVED, repository.saveLayers(SAMPLE_PROJECT_ID, layers))
        assertEquals(listOf(sampleMusic()), checkNotNull(repository.open(SAMPLE_PROJECT_ID)).sounds)
    }

    @Test
    fun saveFrames_afterAddSound_keepsSounds() = runTest {
        store.result = ProjectReadResult.Ok(sampleProject())
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        repository.addSound(SAMPLE_PROJECT_ID, sampleVoice(8), byteArrayOf(1))
        val frames = sampleProject().frames.reversed()
        assertEquals(SaveOutcome.SAVED, repository.saveFrames(SAMPLE_PROJECT_ID, frames))
        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(listOf(sampleVoice(8)), reread.sounds)
        assertEquals(frames, reread.frames)
    }

    @Test
    fun saveFrames_deletedStartFrame_projectStillReadable() = runTest {
        store.result = ProjectReadResult.Ok(sampleProject(sounds = listOf(sampleMusic(), sampleVoice(8))))
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        val frames = sampleProject().frames.filterNot { it.id == sampleFrameId(8) }

        assertEquals(SaveOutcome.SAVED, repository.saveFrames(SAMPLE_PROJECT_ID, frames))

        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        val ids = reread.frames.map { it.id }.toSet()
        // What ProjectFormat checks on reading: every sound starts at a frame of the project, or at its start.
        assertTrue(reread.sounds.all { it.startFrameId == null || it.startFrameId in ids })
        assertEquals(listOf(null, sampleFrameId(7)), reread.sounds.map { it.startFrameId })
    }

    @Test
    fun addSound_concurrentWithSaveFrames_keepsClip() = runTest {
        repeat(20) { round ->
            store.result = ProjectReadResult.Ok(sampleProject())
            projects.onSave = { store.result = ProjectReadResult.Ok(it) }
            projects.slow = true
            val frames = sampleProject().frames.drop(round % 3)
            val clip = sampleMusic()
            val sound = async { repository.addSound(SAMPLE_PROJECT_ID, clip, byteArrayOf(1)) }
            val saved = async { repository.saveFrames(SAMPLE_PROJECT_ID, frames) }
            assertEquals(SaveOutcome.SAVED, sound.await())
            assertEquals(SaveOutcome.SAVED, saved.await())
            val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
            assertEquals("round $round", listOf(clip), reread.sounds)
            assertEquals("round $round", frames, reread.frames)
        }
    }

    @Test
    fun addSound_otherRepositoryConcurrentWithSaveFrames_keepsClip() = runTest {
        // The view model of a screen left still writes on its own scope while the project opens again with another
        // view model, and another repository object (not a singleton): the lock is per project, not per object.
        val otherScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val other = DefaultEditorRepository(
            store,
            projects,
            thumbnails,
            settings,
            logger,
            PreferenceDataStoreFactory.create(scope = otherScope) {
                File(tempFolder.newFolder(), "other.preferences_pb")
            },
            references,
            references,
        )
        try {
            repeat(20) { round ->
                store.result = ProjectReadResult.Ok(sampleProject())
                projects.onSave = { store.result = ProjectReadResult.Ok(it) }
                projects.slow = true
                val frames = sampleProject().frames.drop(round % 3)
                val clip = sampleMusic()
                val sound = async { repository.addSound(SAMPLE_PROJECT_ID, clip, byteArrayOf(1)) }
                val saved = async { other.saveFrames(SAMPLE_PROJECT_ID, frames) }
                assertEquals(SaveOutcome.SAVED, sound.await())
                assertEquals(SaveOutcome.SAVED, saved.await())
                val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
                assertEquals("round $round", listOf(clip), reread.sounds)
                assertEquals("round $round", frames, reread.frames)
            }
        } finally {
            otherScope.coroutineContext.job.cancelAndJoin()
        }
    }

    @Test
    fun readCells_returnsEditedFirst_thenFiles() = runTest {
        val project = sampleProject(frameCount = 3, layerCount = 2)
        val (bottom, top) = project.layers
        val (one, two, three) = project.frames.map { it.id }
        val onDisk = byteArrayOf(1)
        val otherOnDisk = byteArrayOf(2)
        val edited = byteArrayOf(3)
        store.files[ProjectFile.Cell(one, bottom.id)] = onDisk
        store.files[ProjectFile.Cell(one, top.id)] = otherOnDisk
        store.files[ProjectFile.Cell(two, top.id)] = byteArrayOf(4)

        val cells = repository.readCells(project, listOf(one, three), mapOf(one to mapOf(top.id to edited)))

        assertEquals("a frame without any cell is left out", setOf(one), cells.keys)
        assertSame(onDisk, cells.getValue(one)[bottom.id])
        assertSame("the PNG not written yet wins", edited, cells.getValue(one)[top.id])
        assertFalse("frame 2 was not asked for", ProjectFile.Cell(two, top.id) in store.fileReads)
        assertFalse("a cell in edited is not read", ProjectFile.Cell(one, top.id) in store.fileReads)
    }

    @Test
    fun readCells_unreadable_throws() = runTest {
        store.failFileReads = true
        val project = sampleProject(frameCount = 2)
        val thrown = runCatching { repository.readCells(project, project.frames.map { it.id }, emptyMap()) }
        assertTrue(thrown.exceptionOrNull() is IOException)
        // Control: a frame given whole in edited reads nothing.
        val whole = mapOf(project.frames[0].id to mapOf(project.layers.single().id to byteArrayOf(1)))
        assertEquals(1, repository.readCells(project, listOf(project.frames[0].id), whole).size)
    }

    /**
     * A frame taken out and written, then put back by an undo and written again (plan T-030, section 7): its cells
     * were never deleted (the store throws on any delete), so the frame reads as it was.
     */
    @Test
    fun saveFrames_removedThenRestored_loadFrameReadsOldCells() = runTest {
        val project = sampleProject(frameCount = 3)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        val layer = project.layers.single().id
        val middle = project.frames[1].id
        assertEquals(
            SaveOutcome.SAVED,
            repository.saveCells(SAMPLE_PROJECT_ID, mapOf(middle to mapOf(layer to png(1080, 1920, Color.RED)))),
        )

        assertEquals(SaveOutcome.SAVED, repository.saveFrames(SAMPLE_PROJECT_ID, project.frames - project.frames[1]))
        assertEquals(SaveOutcome.SAVED, repository.saveFrames(SAMPLE_PROJECT_ID, project.frames))

        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(project.frames, reread.frames)
        val frame = repository.loadFrame(reread, frameIndex = 1, edited = emptyMap())
        assertEquals(Color.RED, checkNotNull(frame.layers.single().bitmap).getPixel(540, 960))
    }

    @Test
    fun updateThumbnail_drawsIt() = runTest {
        assertTrue(thumbnails.updated.isEmpty())
        repository.updateThumbnail(SAMPLE_PROJECT_ID)
        assertEquals(listOf(SAMPLE_PROJECT_ID), thumbnails.updated)
    }

    @Test
    fun patch_roundTrip() = runTest {
        // One solid pixel, two of ink that lets the layer under it show, the rest empty.
        val image = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        image.setPixel(3, 4, 0xFF2F6FE0.toInt())
        image.setPixel(20, 30, 0x802F6FE0.toInt())
        image.setPixel(40, 10, 0x2F2F6FE0)

        val unpacked = repository.unpackPatch(repository.packPatch(image))

        assertNotNull(unpacked)
        assertTrue("the same pixels", image.sameAs(unpacked))
        assertFalse(image.isRecycled)
    }

    @Test
    fun unpackPatch_notAnImage_null() = runTest {
        // Control: bytes that are an image are unpacked.
        assertNotNull(repository.unpackPatch(png(4, 4, Color.RED)))

        assertNull(repository.unpackPatch(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun undo_onFrameReadAgain_restoresExactly() = runTest {
        val project = sampleProject()
        val layerId = project.layers.single().id
        val brush = EditorBrushDefaults.pencil(project.background)
        val frame = repository.loadFrame(project, frameIndex = 0, edited = emptyMap())
        val vertical = Stroke(brush, listOf(StrokePoint(200f, 50f, 1f), StrokePoint(200f, 400f, 1f)))
        assertTrue(frame.commit(layerId, vertical))
        val beforeStep = copyOf(frame.layers.single().bitmap)

        val horizontal = Stroke(brush, listOf(StrokePoint(100f, 100f, 1f), StrokePoint(300f, 100f, 1f)))
        val step = frame.commitStep(layerId, horizontal)
        assertNotNull(step)
        step!!
        val afterStep = copyOf(frame.layers.single().bitmap)
        assertFalse("the stroke changed the cell", afterStep.sameAs(beforeStep))
        step.pack(repository)

        // The frame left and opened again before anything was saved: another object, from the PNG kept in memory.
        val readAgain = repository.loadFrame(project, frameIndex = 0, edited = repository.packEdited(frame))
        // The frame after the app was opened again: from the project, by another repository.
        val packed = repository.pack(frame.takeEdited())
        assertEquals(SaveOutcome.SAVED, repository.saveCells(project.id, mapOf(frame.frameId to packed)))
        val fromProject = newRepository().loadFrame(project, frameIndex = 0, edited = emptyMap())

        listOf("read again" to readAgain, "from the project" to fromProject).forEach { (name, other) ->
            assertNotSame(name, frame, other)
            val cell = other.layers.single()
            assertFalse(name, cell.edited)
            assertTrue("$name: the cell shows the stroke", afterStep.sameAs(cell.bitmap))

            assertTrue("$name: prepare", step.prepare(repository))
            assertTrue("$name: undo", step.undo(other))
            assertTrue("$name: the pixels before the stroke", beforeStep.sameAs(cell.bitmap))
            assertTrue("$name: marked for saving", cell.edited)

            assertTrue("$name: redo", step.redo(other))
            assertTrue("$name: the pixels after the stroke", afterStep.sameAs(cell.bitmap))
            // Packed again, as the screen does after each undo: the next frame has to unpack too.
            step.pack(repository)
        }
    }

    private fun copyOf(image: Bitmap?): Bitmap = checkNotNull(image).copy(Bitmap.Config.ARGB_8888, false)

    private fun warnings(): List<String> = logger.entries.filter { it.level == LogLevel.WARN }.map { it.message }

    private fun png(width: Int, height: Int, color: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        return ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    /** A cell of the 1080 x 1920 canvas, transparent but for one opaque pixel at ([x], [y]). */
    private fun dotImage(x: Int, y: Int): Bitmap =
        Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).apply { setPixel(x, y, Color.BLACK) }

    private fun dotPng(x: Int, y: Int): ByteArray =
        ByteArrayOutputStream().also { dotImage(x, y).compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

    private fun alphaAt(image: Bitmap?, x: Int, y: Int): Int = Color.alpha(checkNotNull(image).getPixel(x, y))

    /** Three frames, layers A (bottom) and B; B hidden unless [bVisible]. */
    private fun onionProject(bVisible: Boolean = false): Project {
        val project = sampleProject(frameCount = 3, layerCount = 2)
        val (a, b) = project.layers
        return project.copy(layers = listOf(a, b.copy(visible = bVisible)))
    }

    @Test
    fun loadOnionSkin_drawsVisibleLayersOfFrames() = runTest {
        val project = onionProject()
        val (a, b) = project.layers.map { it.id }
        store.files[ProjectFile.Cell(project.frames[0].id, a)] = dotPng(1, 1)
        store.files[ProjectFile.Cell(project.frames[2].id, b)] = dotPng(3, 3)
        val frames = OnionFrames(before = listOf(0), after = listOf(2))

        val images = repository.loadOnionSkin(project, frames, edited = emptyMap(), inMemory = emptyMap())
        assertEquals(255, alphaAt(images.before, 1, 1))
        assertEquals(1080, images.before?.width)
        assertEquals(1920, images.before?.height)
        // Only the alpha is kept: a quarter of the memory of a cell (2 MB at 1080p).
        assertEquals(Bitmap.Config.ALPHA_8, images.before?.config)
        assertEquals(Bitmap.Config.ALPHA_8, images.after?.config)
        assertEquals(1080 * 1920, images.before?.byteCount)
        // Layer B is hidden: its drawing is no onion skin.
        assertEquals(0, alphaAt(images.after, 3, 3))
        assertFalse(ProjectFile.Cell(project.frames[2].id, b) in store.fileReads)

        // Control: B shown.
        val shown = repository.loadOnionSkin(onionProject(bVisible = true), frames, emptyMap(), emptyMap())
        assertEquals(255, alphaAt(shown.after, 3, 3))
        assertEquals(0, alphaAt(shown.before, 3, 3))
    }

    @Test
    fun loadOnionSkin_prefersEditedAndInMemory() = runTest {
        val project = onionProject()
        val a = project.layers.first().id
        // The saved cells hold nothing at (2, 2) nor (4, 4).
        store.files[ProjectFile.Cell(project.frames[0].id, a)] = dotPng(9, 9)
        store.files[ProjectFile.Cell(project.frames[2].id, a)] = dotPng(9, 9)
        val kept = sampleFrameContent(project, frameIndex = 2).apply { layers.first().bitmap = dotImage(4, 4) }

        val images = repository.loadOnionSkin(
            project,
            OnionFrames(before = listOf(0), after = listOf(2)),
            edited = mapOf(project.frames[0].id to mapOf(a to dotPng(2, 2))),
            inMemory = mapOf(project.frames[2].id to kept),
        )
        // The strokes not saved yet, packed: not the saved cell, which is not even read.
        assertEquals(255, alphaAt(images.before, 2, 2))
        assertEquals(0, alphaAt(images.before, 9, 9))
        // The frame kept in memory, its strokes not packed (plan T-061).
        assertEquals(255, alphaAt(images.after, 4, 4))
        assertEquals(0, alphaAt(images.after, 9, 9))
        assertTrue("was ${store.fileReads}", store.fileReads.isEmpty())
        // The image of the frame kept in memory is still its own.
        assertFalse(checkNotNull(kept.layers.first().bitmap).isRecycled)
    }

    @Test
    fun loadOnionSkin_emptyLists_nullImages() = runTest {
        val project = onionProject()
        store.files[ProjectFile.Cell(project.frames[0].id, project.layers.first().id)] = dotPng(1, 1)
        val none = repository.loadOnionSkin(project, OnionFrames.NONE, emptyMap(), emptyMap())
        assertNull(none.before)
        assertNull(none.after)
        assertTrue(store.fileReads.isEmpty())

        // Control: one frame before gives its image.
        val one = repository.loadOnionSkin(project, OnionFrames(listOf(0), emptyList()), emptyMap(), emptyMap())
        assertNotNull(one.before)
        assertNull(one.after)
    }

    @Test
    fun loadOnionSkin_storeFails_throwsIOException() = runTest {
        val project = onionProject()
        store.failFileReads = true
        val error = runCatching {
            repository.loadOnionSkin(project, OnionFrames(listOf(0), listOf(2)), emptyMap(), emptyMap())
        }.exceptionOrNull()
        assertTrue("was $error", error is IOException)
    }

    @Test
    fun loadOnionSkin_cancelled_stopsDecoding() = runTest {
        val project = onionProject(bVisible = true)
        val frames = OnionFrames(before = listOf(0, 1, 2), after = emptyList())
        lateinit var job: kotlinx.coroutines.Job
        // The first read cancels the job; the store itself never suspends, so only the job's own checks stop it.
        store.onFileRead = { if (store.fileReads.size == 1) job.cancel() }
        job = launch { repository.loadOnionSkin(project, frames, emptyMap(), emptyMap()) }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, store.fileReads.size)

        // Control: not cancelled, every cell of the three frames is read.
        store.onFileRead = {}
        store.fileReads.clear()
        repository.loadOnionSkin(project, frames, emptyMap(), emptyMap())
        assertEquals(6, store.fileReads.size)
    }

    @Test
    fun saveOnionSkin_writesOnlyOnionSkin() = runTest {
        val project = sampleProject(layerCount = 3)
        store.result = ProjectReadResult.Ok(project)
        projects.onSave = { store.result = ProjectReadResult.Ok(it) }
        val settings = OnionSkinSettings(enabled = true, framesBefore = 3, framesAfter = 0, opacityPercent = 60)

        assertEquals(SaveOutcome.SAVED, repository.saveOnionSkin(SAMPLE_PROJECT_ID, settings))

        val reread = checkNotNull(repository.open(SAMPLE_PROJECT_ID))
        assertEquals(settings, reread.onionSkin)
        assertEquals(project.copy(onionSkin = settings), reread)
        assertEquals(1, projects.savedProjects.size)
    }

    @Test
    fun saveOnionSkin_missingProject_gone_failuresMapped() = runTest {
        val settings = OnionSkinSettings(enabled = true)
        store.result = ProjectReadResult.NotFound
        assertEquals(SaveOutcome.GONE, repository.saveOnionSkin(SAMPLE_PROJECT_ID, settings))
        assertTrue(projects.savedProjects.isEmpty())

        store.result = ProjectReadResult.Ok(sampleProject())
        projects.failure = ProjectFailure.NO_SPACE
        assertEquals(SaveOutcome.NO_SPACE, repository.saveOnionSkin(SAMPLE_PROJECT_ID, settings))
        projects.failure = null
        projects.throws = true
        assertEquals(SaveOutcome.FAILED, repository.saveOnionSkin(SAMPLE_PROJECT_ID, settings))
        assertEquals(listOf("Onion skin not saved: IOException"), warnings())
    }

    @Test
    fun brushPressure_readsBackInNewRepository() = runTest {
        // Control: nothing kept yet, no brush in the map.
        assertEquals(emptyMap<BrushKind, Boolean>(), repository.brushPressure.first())

        repository.setBrushPressure(BrushKind.INK, false)
        repository.setBrushPressure(BrushKind.CHALK, true)
        assertEquals(mapOf(BrushKind.INK to false, BrushKind.CHALK to true), repository.brushPressure.first())

        // Another repository over the same file, as after the app was opened again.
        val again = newRepository()
        assertEquals(mapOf(BrushKind.INK to false, BrushKind.CHALK to true), again.brushPressure.first())
        val file = preferencesFile.readBytes().decodeToString()
        assertTrue("key in the file", file.contains("editor_brush_pressure_ink"))
    }

    @Test
    fun brushPackUnlockedAt_readsBackInNewRepository() = runTest {
        // Control: never opened.
        assertNull(repository.brushPackUnlockedAt.first())

        repository.setBrushPackUnlockedAt(1_234L)
        assertEquals(1_234L, repository.brushPackUnlockedAt.first())

        // Another repository over the same file, as after the app was opened again.
        val again = newRepository()
        assertEquals(1_234L, again.brushPackUnlockedAt.first())
        val file = preferencesFile.readBytes().decodeToString()
        assertTrue("key in the file", file.contains("editor_brush_pack_unlocked_at"))
    }

    /** The mark of the tour (plan T-038; spec editor, section 6): kept on the device. */
    @Test
    fun tourSeen_readsBackInNewRepository() = runTest {
        assertFalse("control: never seen", repository.tourSeen())
        repository.markTourSeen()
        assertTrue(repository.tourSeen())
        assertTrue("after the app was opened again", newRepository().tourSeen())
        assertTrue("key in the file", preferencesFile.readBytes().decodeToString().contains("editor_tour_seen"))
    }

    /** A read that fails counts as seen, so nobody is stopped by a tour already done; its kind is logged. */
    @Test
    fun tourSeen_readError_countsAsSeen() = runTest {
        val failing = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk") }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                error("not used by this test")
        }
        val reading =
            DefaultEditorRepository(store, projects, thumbnails, settings, logger, failing, references, references)
        assertTrue(reading.tourSeen())
        assertEquals(listOf("Tour not read: IOException"), warnings().filter { "Tour" in it })
    }

    /** The effect packs keep their own time (plan T-034), not the one of the pro brushes. */
    @Test
    fun soundPacksUnlockedAt_readsBackInNewRepository_apartFromBrushes() = runTest {
        // Control: never opened.
        assertNull(repository.soundPacksUnlockedAt.first())

        repository.setSoundPacksUnlockedAt(5_678L)
        assertEquals(5_678L, repository.soundPacksUnlockedAt.first())
        assertNull("the pro brushes stay closed", repository.brushPackUnlockedAt.first())

        // Another repository over the same file, as after the app was opened again.
        val again = newRepository()
        assertEquals(5_678L, again.soundPacksUnlockedAt.first())
        again.setBrushPackUnlockedAt(1_234L)
        assertEquals(5_678L, again.soundPacksUnlockedAt.first())
        val file = preferencesFile.readBytes().decodeToString()
        assertTrue("key in the file", file.contains("editor_sound_packs_unlocked_at"))
    }

    @Test
    fun nowMillis_isWallClock() {
        assertTrue(abs(repository.nowMillis() - System.currentTimeMillis()) < 5_000)
    }

    @Test
    fun brushPackUnlockedAt_readError_nullThenRetries() = runTest {
        var reads = 0
        val failingOnce = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow {
                if (reads++ == 0) {
                    throw IOException("disk")
                } else {
                    emit(preferencesOf(longPreferencesKey("editor_brush_pack_unlocked_at") to 1_000L))
                }
            }

            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences =
                error("not used by this test")
        }
        val reading =
            DefaultEditorRepository(store, projects, thumbnails, settings, logger, failingOnce, references, references)

        // The second read comes after the wait of the retry, in virtual time.
        assertEquals(listOf(null, 1_000L), reading.brushPackUnlockedAt.take(2).toList())
        val warnings = warnings()
        assertEquals("warnings: $warnings", 1, warnings.count { "IOException" in it })
        assertTrue("warnings: $warnings", warnings.none { "disk" in it })
    }

    @Test
    fun stylusPressureDefault_followsSettings() = runTest {
        // Control: the settings start on.
        assertTrue(repository.stylusPressureDefault.first())
        settings.setStylusPressure(false)
        assertFalse(repository.stylusPressureDefault.first())
    }

    /** A frame drawn by [PlaybackFrames] into a new image of its size. */
    private suspend fun PlaybackFrames.frame(index: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { drawInto(it, index) }

    @Test
    fun playbackSampleSize_halfFor1080p_wholeFor720p() {
        assertEquals(2, PlaybackFrames.sampleSize(1920))
        assertEquals(1, PlaybackFrames.sampleSize(1280))
        assertEquals(1, PlaybackFrames.sampleSize(1080))
        assertEquals(4, PlaybackFrames.sampleSize(3840))
    }

    @Test
    fun openPlayback_1080p_halfSize_visibleLayersOverBackground() = runTest {
        // Layer A (bottom) red, layer B (top) blue but hidden; frame 2 has no cell.
        val project = onionProject()
        val (a, b) = project.layers.map { it.id }
        store.files[ProjectFile.Cell(project.frames[0].id, a)] = png(1080, 1920, Color.RED)
        store.files[ProjectFile.Cell(project.frames[0].id, b)] = png(1080, 1920, Color.BLUE)

        val frames = repository.openPlayback(project, edited = emptyMap(), inMemory = emptyMap())
        assertEquals(540, frames.width)
        assertEquals(960, frames.height)
        assertEquals(Color.RED, frames.frame(0).getPixel(270, 480))
        assertFalse(ProjectFile.Cell(project.frames[0].id, b) in store.fileReads)
        assertEquals(ProjectBackgroundColors.WHITE, frames.frame(1).getPixel(270, 480))

        // Control: B shown, it lies over A.
        val shown = repository.openPlayback(onionProject(bVisible = true), emptyMap(), emptyMap())
        assertEquals(Color.BLUE, shown.frame(0).getPixel(270, 480))
    }

    @Test
    fun openPlayback_720p_wholeSize() = runTest {
        val project = sampleProject().copy(resolution = Resolution.P720)
        store.files[ProjectFile.Cell(project.frames[0].id, project.layers.single().id)] = png(720, 1280, Color.RED)
        val frames = repository.openPlayback(project, emptyMap(), emptyMap())
        assertEquals(720, frames.width)
        assertEquals(1280, frames.height)
        assertEquals(Color.RED, frames.frame(0).getPixel(719, 1279))
    }

    @Test
    fun openPlayback_prefersEditedAndInMemory() = runTest {
        val project = onionProject()
        val a = project.layers.first().id
        store.files[ProjectFile.Cell(project.frames[0].id, a)] = png(1080, 1920, Color.RED)
        store.files[ProjectFile.Cell(project.frames[2].id, a)] = png(1080, 1920, Color.RED)
        val kept = sampleFrameContent(project, frameIndex = 2).apply {
            layers.first().bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.BLUE)
            }
        }

        val frames = repository.openPlayback(
            project,
            edited = mapOf(project.frames[0].id to mapOf(a to png(1080, 1920, Color.GREEN))),
            inMemory = mapOf(project.frames[2].id to kept),
        )
        // The strokes not saved yet, packed, then the frame in memory: the saved cells are not even read.
        assertEquals(Color.GREEN, frames.frame(0).getPixel(270, 480))
        assertEquals(Color.BLUE, frames.frame(2).getPixel(270, 480))
        assertTrue("was ${store.fileReads}", store.fileReads.isEmpty())
        assertFalse(checkNotNull(kept.layers.first().bitmap).isRecycled)
    }

    @Test
    fun openPlayback_photo_readOnce_missingIsWhite() = runTest {
        val project = sampleProject(background = Background.Photo("jpg"))
        store.files[ProjectFile.Background("jpg")] = png(400, 300, Color.GREEN)
        val frames = repository.openPlayback(project, emptyMap(), emptyMap())
        assertEquals(Color.GREEN, frames.frame(0).getPixel(270, 480))
        assertEquals(Color.GREEN, frames.frame(1).getPixel(270, 480))
        assertEquals(1, store.fileReads.count { it is ProjectFile.Background })

        store.files.remove(ProjectFile.Background("jpg"))
        val missing = repository.openPlayback(project, emptyMap(), emptyMap())
        assertEquals(ProjectBackgroundColors.WHITE, missing.frame(0).getPixel(270, 480))
    }

    @Test
    fun openPlayback_drawsOverWhatTheImageHeld() = runTest {
        val project = sampleProject()
        val frames = repository.openPlayback(project, emptyMap(), emptyMap())
        val image = Bitmap.createBitmap(frames.width, frames.height, Bitmap.Config.ARGB_8888)
        image.eraseColor(Color.MAGENTA)
        frames.drawInto(image, 0)
        assertEquals(ProjectBackgroundColors.WHITE, image.getPixel(10, 10))
    }

    @Test
    fun openPlayback_storeFails_throwsIOException() = runTest {
        val project = sampleProject()
        val frames = repository.openPlayback(project, emptyMap(), emptyMap())
        store.failFileReads = true
        val error = runCatching { frames.frame(0) }.exceptionOrNull()
        assertTrue("was $error", error is IOException)
    }

    /** The thumbnail of frame [index] of [project], its visible layers from [edited] and [inMemory] first. */
    private suspend fun thumbnail(
        project: Project,
        index: Int = 0,
        edited: Map<LayerId, ByteArray> = emptyMap(),
        inMemory: FrameContent? = null,
    ): Bitmap = repository.openThumbnails(project).draw(project.frames[index].id, project.layers, edited, inMemory)

    private fun filled(color: Int): Bitmap =
        Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    @Test
    fun thumbnail_size() = runTest {
        val sizes = mapOf(
            AspectRatio.PORTRAIT_9_16 to (144 to 256),
            AspectRatio.SQUARE_1_1 to (256 to 256),
            AspectRatio.LANDSCAPE_16_9 to (256 to 144),
        )
        assertEquals(AspectRatio.entries.toSet(), sizes.keys)
        for ((ratio, size) in sizes) {
            for (resolution in Resolution.entries) {
                val image = thumbnail(sampleProject(aspectRatio = ratio).copy(resolution = resolution))
                assertEquals("$ratio $resolution", size, image.width to image.height)
                assertEquals(ProjectBackgroundColors.WHITE, image.getPixel(image.width - 1, image.height - 1))
            }
        }
    }

    @Test
    fun thumbnail_visibleLayersOverBackground() = runTest {
        // Layer A (bottom) red in the upper half, layer B (top) blue in the left half.
        val project = onionProject(bVisible = true)
        val (a, b) = project.layers.map { it.id }
        val frame = project.frames[0].id
        store.files[ProjectFile.Cell(frame, a)] = partPng(Rect(0, 0, 1080, 960), Color.RED)
        store.files[ProjectFile.Cell(frame, b)] = partPng(Rect(0, 0, 540, 1920), Color.BLUE)

        val image = thumbnail(project)
        assertEquals("B over A", Color.BLUE, image.getPixel(36, 64))
        assertEquals("A", Color.RED, image.getPixel(108, 64))
        assertEquals("B", Color.BLUE, image.getPixel(36, 192))
        assertEquals("neither", ProjectBackgroundColors.WHITE, image.getPixel(108, 192))

        // B hidden: not drawn, not even read.
        store.fileReads.clear()
        val hidden = thumbnail(onionProject())
        assertEquals(Color.RED, hidden.getPixel(36, 64))
        assertEquals(ProjectBackgroundColors.WHITE, hidden.getPixel(36, 192))
        assertEquals(listOf<ProjectFile>(ProjectFile.Cell(frame, a)), store.fileReads)
    }

    private fun partPng(part: Rect, color: Int): ByteArray {
        val image = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
        Canvas(image).drawRect(part, Paint().apply { this.color = color })
        return ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
    }

    @Test
    fun thumbnail_prefersMemoryThenEditedThenStore() = runTest {
        val project = sampleProject(frameCount = 1, layerCount = 2)
        val (a, b) = project.layers.map { it.id }
        val frame = project.frames[0].id
        store.files[ProjectFile.Cell(frame, a)] = png(1080, 1920, Color.RED)
        store.files[ProjectFile.Cell(frame, b)] = partPng(Rect(0, 0, 540, 1920), Color.RED)
        assertEquals("control: the saved cells", Color.RED, thumbnail(project).getPixel(36, 128))

        store.fileReads.clear()
        val edited = mapOf(b to partPng(Rect(0, 0, 540, 1920), Color.GREEN))
        val packed = thumbnail(project, edited = edited)
        assertEquals("the strokes not saved yet", Color.GREEN, packed.getPixel(36, 128))
        assertEquals("a layer without any: the saved cell", Color.RED, packed.getPixel(108, 128))
        assertEquals(listOf<ProjectFile>(ProjectFile.Cell(frame, a)), store.fileReads)

        store.fileReads.clear()
        val kept = sampleFrameContent(project, frameIndex = 0).apply {
            layers[1].bitmap = filled(Color.TRANSPARENT).also {
                Canvas(it).drawRect(Rect(0, 0, 540, 1920), Paint().apply { color = Color.BLUE })
            }
        }
        val open = thumbnail(project, edited = edited, inMemory = kept)
        assertEquals("the frame in memory", Color.BLUE, open.getPixel(36, 128))
        assertEquals("its empty cell stays empty", ProjectBackgroundColors.WHITE, open.getPixel(108, 128))
        assertTrue("was ${store.fileReads}", store.fileReads.isEmpty())
        assertFalse(checkNotNull(kept.layers[1].bitmap).isRecycled)
    }

    @Test
    fun thumbnail_photoReadOnce() = runTest {
        // 4:3 in a 9:16 frame: its sides, red, are outside the frame.
        val project = sampleProject(background = Background.Photo("jpg"))
        val photo = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        Canvas(photo).drawRect(Rect(440, 0, 1160, 1200), Paint().apply { color = Color.GREEN })
        store.files[ProjectFile.Background("jpg")] =
            ByteArrayOutputStream().also { photo.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

        val source = repository.openThumbnails(project)
        for (index in 0..1) {
            val image = source.draw(project.frames[index].id, project.layers, emptyMap(), null)
            listOf(0 to 0, 143 to 0, 0 to 255, 143 to 255, 72 to 128).forEach { (x, y) ->
                assertEquals("frame $index at $x, $y", Color.GREEN, image.getPixel(x, y))
            }
        }
        assertEquals(1, store.fileReads.count { it is ProjectFile.Background })
        // What is kept as long as the project is open is no larger than the image the layers are drawn into.
        val background = (source as DefaultEditorRepository.StoreFrameThumbnails).background
        assertTrue("was $background", background is FrameBackground.Photo)
        val kept = (background as FrameBackground.Photo).photo
        assertEquals(540 to 960, kept.width to kept.height)
    }

    @Test
    fun thumbnail_ignoresCamera() = runTest {
        val plain = sampleProject(frameCount = 1)
        val key = CameraKey(zoom = 2f, rotationDegrees = 0f, panX = 0f, panY = 0f)
        val project = plain.copy(
            frames = plain.frames.map { it.copy(cameraKey = key) },
            camera = CameraSettings(enabled = true),
        )
        // The upper eighth: twice as large, it would be out of sight.
        store.files[ProjectFile.Cell(project.frames[0].id, project.layers[0].id)] =
            partPng(Rect(0, 0, 1080, 240), Color.RED)
        val played = repository.openPlayback(project, emptyMap(), emptyMap()).frame(0)
        assertEquals("control: playback goes through it", ProjectBackgroundColors.WHITE, played.getPixel(270, 60))
        assertEquals(Color.RED, thumbnail(project).getPixel(72, 16))
    }

    @Test
    fun thumbnail_brokenCell_leftOut() = runTest {
        val project = onionProject(bVisible = true)
        val (a, b) = project.layers.map { it.id }
        store.files[ProjectFile.Cell(project.frames[0].id, a)] = png(1080, 1920, Color.RED)
        store.files[ProjectFile.Cell(project.frames[0].id, b)] = byteArrayOf(1, 2, 3)
        assertEquals(Color.RED, thumbnail(project).getPixel(72, 128))
        assertEquals(listOf("Cell image unreadable"), warnings())
    }

    @Test
    fun thumbnail_storeFails_throwsIOException() = runTest {
        val project = sampleProject()
        val source = repository.openThumbnails(project)
        store.failFileReads = true
        val cell = runCatching { source.draw(project.frames[0].id, project.layers, emptyMap(), null) }
        assertTrue("was ${cell.exceptionOrNull()}", cell.exceptionOrNull() is IOException)
        val photo = runCatching { repository.openThumbnails(sampleProject(background = Background.Photo("jpg"))) }
        assertTrue("was ${photo.exceptionOrNull()}", photo.exceptionOrNull() is IOException)
    }

    @Test
    fun thumbnail_cancelled_stopsDecoding() = runTest {
        val project = sampleProject(layerCount = 3)
        val source = repository.openThumbnails(project)
        lateinit var job: kotlinx.coroutines.Job
        store.onFileRead = { if (store.fileReads.size == 1) job.cancel() }
        job = launch { source.draw(project.frames[0].id, project.layers, emptyMap(), null) }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, store.fileReads.size)
    }

    /** How many of the columns 20 to 125 of [image] have no pixel of a line in the rows 30 to 50. */
    private fun gaps(image: Bitmap): Int =
        (20..125).count { x -> (30..50).none { y -> Color.red(image.getPixel(x, y)) < 250 } }

    /** A line 4 px wide, nearly level, across a canvas 7.5 times as wide as the thumbnail. */
    @Test
    fun thumbnail_thinLineWhole() = runTest {
        val project = sampleProject(frameCount = 1)
        val layerId = project.layers[0].id
        val brush = EditorBrushDefaults.pencil(project.background).copy(sizePx = 4f)
        val frame = sampleFrameContent(project, frameIndex = 0)
        assertTrue(
            frame.commit(layerId, Stroke(brush, listOf(StrokePoint(100f, 301f, 1f), StrokePoint(980f, 310f, 1f)))),
        )

        // Control: scaled down in one step, as FrameComposer alone would, the line has gaps.
        val direct = Bitmap.createBitmap(144, 256, Bitmap.Config.ARGB_8888)
        val cells = listOf(frame.layers[0].bitmap)
        FrameComposer.compose(Canvas(direct), 144, 256, frame.background, cells, CAMERA_ORIGIN)
        assertTrue("control: was ${gaps(direct)}", gaps(direct) > 0)

        assertEquals("from memory", 0, gaps(thumbnail(project, inMemory = frame)))
        store.files[ProjectFile.Cell(project.frames[0].id, layerId)] =
            repository.packEdited(frame).getValue(layerId)
        assertEquals("from the saved cell", 0, gaps(thumbnail(project)))
    }

    /**
     * The open frame is read off the main thread while the user may be drawing into the same images: nothing fails, and
     * the drawing made once the strokes are done is the one of the finished frame.
     */
    @Test
    fun thumbnail_strokesWhileDrawing_nextDrawIsRight() = runBlocking {
        val project = sampleProject(frameCount = 1, layerCount = 5)
        val frame = sampleFrameContent(project, frameIndex = 0)
        val brush = EditorBrushDefaults.pencil(project.background)
        var strokes = 0
        fun stroke() {
            val y = 40f + strokes * 37 % 1800
            val points = listOf(StrokePoint(60f, y, 1f), StrokePoint(1000f, (y + 300) % 1900, 1f))
            assertTrue(frame.commit(project.layers[strokes % 5].id, Stroke(brush, points)))
            strokes++
        }
        // Every layer has its image before the first drawing lists them.
        repeat(5) { stroke() }
        val source = repository.openThumbnails(project)
        val id = project.frames[0].id
        var during = 0
        repeat(40) {
            val drawing =
                async(start = CoroutineStart.UNDISPATCHED) { source.draw(id, project.layers, emptyMap(), frame) }
            while (!drawing.isCompleted) {
                stroke()
                during++
                yield()
            }
            drawing.await()
        }
        assertTrue("strokes drawn meanwhile: $during", during > 0)

        val copies = frame.layers.map { LayerCell(it.layerId, visible = true, bitmap = copyOf(it.bitmap)) }
        val still = FrameContent(id, frame.width, frame.height, frame.background, copies)
        val last = source.draw(id, project.layers, emptyMap(), frame)
        assertTrue(last.sameAs(source.draw(id, project.layers, emptyMap(), still)))
        assertFalse("control: something is drawn", last.sameAs(source.draw(id, project.layers, emptyMap(), null)))
    }

    /** The mark and "Stylus pressure" in memory; the other settings are not the drawing screen's. */
    internal class MemorySettings : DeviceSettingsRepository {
        private val mark = MutableStateFlow(false)
        private val stylus = MutableStateFlow(true)
        var marks = 0
            private set

        override val defaultFrameRate: Flow<Int> get() = error("not used by the drawing screen")
        override val defaultAspectRatio: Flow<String> get() = error("not used by the drawing screen")
        override val stylusPressure: Flow<Boolean> = stylus
        override val firstStrokeDrawn: Flow<Boolean> = mark

        override suspend fun setDefaultFrameRate(frameRate: Int) {
            error("not used by the drawing screen")
        }

        override suspend fun setDefaultAspectRatio(aspectRatio: String) {
            error("not used by the drawing screen")
        }

        override suspend fun setStylusPressure(enabled: Boolean) {
            stylus.value = enabled
        }

        override suspend fun markFirstStrokeDrawn(): Boolean {
            marks++
            mark.value = true
            return true
        }
    }

    /**
     * The project repository of the drawing screen: only [saveCells] is used. It lists what it was given in [saved];
     * a call that works puts the cells into [files], the map the store reads from. [failure] is the failure it
     * answers with instead, and while [throws] it throws an [IOException].
     */
    private class MemoryProjects(private val files: MutableMap<ProjectFile, ByteArray>) : ProjectRepository {
        val saved = mutableListOf<Pair<ProjectId, Map<ProjectFile.Cell, ByteArray>>>()
        var failure: ProjectFailure? = null
        var throws = false

        override val projects: Flow<List<ProjectListItem>> get() = error("not used by the drawing screen")
        override val createdCount: Flow<Int> get() = error("not used by the drawing screen")

        override suspend fun create(request: NewProject): ProjectResult<Project> =
            error("not used by the drawing screen")

        /** Every project [save] was given (plan T-027: the layers); [onSave] gets the ones written. */
        val savedProjects = mutableListOf<Project>()
        var onSave: (Project) -> Unit = {}

        /** While set, every [save] lets other coroutines run before it writes, as a slow disk (plan T-032). */
        var slow = false

        override suspend fun save(project: Project): ProjectResult<Project> {
            savedProjects += project
            if (slow) yield()
            if (throws) throw IOException("write failed below the repository")
            failure?.let { return ProjectResult.Failure(it) }
            onSave(project)
            return ProjectResult.Success(project)
        }

        override suspend fun rename(id: ProjectId, name: String): ProjectResult<Project> =
            error("not used by the drawing screen")

        override suspend fun duplicate(id: ProjectId): ProjectResult<Project> = error("not used by the drawing screen")

        override suspend fun delete(id: ProjectId): ProjectResult<Unit> = error("not used by the drawing screen")

        override suspend fun saveCells(
            id: ProjectId,
            cells: Map<ProjectFile.Cell, ByteArray>,
        ): ProjectResult<Project> {
            saved += id to cells
            if (throws) throw IOException("write failed below the repository")
            failure?.let { return ProjectResult.Failure(it) }
            files.putAll(cells)
            return ProjectResult.Success(sampleProject())
        }

        override fun refresh() {
            error("not used by the drawing screen")
        }
    }

    /** Lists the projects whose thumbnail was asked for. */
    internal class CountingThumbnails : ProjectThumbnails {
        val updated = mutableListOf<ProjectId>()

        override suspend fun update(id: ProjectId): ThumbnailResult {
            updated += id
            return ThumbnailResult.WRITTEN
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

        /** Called at each [readFile], once it is listed in [fileReads] (plan T-029). */
        var onFileRead: (ProjectFile) -> Unit = {}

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
            onFileRead(file)
            if (failFileReads) throw IOException("unreadable project folder")
            return files[file]
        }

        /** The sound files written and deleted, in order (plan T-032): the only files the drawing screen writes here. */
        val soundWrites = mutableListOf<ProjectFile.Sound>()
        val soundDeletes = mutableListOf<ProjectFile.Sound>()

        /** Thrown by [writeFile] once the write is listed, as a device that fails half way. */
        var soundWriteError: IOException? = null

        override suspend fun writeFile(id: ProjectId, file: ProjectFile, bytes: ByteArray) {
            check(file is ProjectFile.Sound) { "the drawing screen writes only sounds into the store" }
            soundWrites += file
            soundWriteError?.let { throw it }
            files[file] = bytes
        }

        override suspend fun deleteFile(id: ProjectId, file: ProjectFile) {
            check(file is ProjectFile.Sound) { "the drawing screen deletes only sounds from the store" }
            soundDeletes += file
            files.remove(file)
        }

        override suspend fun delete(id: ProjectId) {
            error("the drawing screen never writes")
        }

        override suspend fun deleteIncomplete(): Int = error("the drawing screen never writes")

        override suspend fun beginImport(): ProjectImport = error("the drawing screen never writes")

        override suspend fun deleteAbandonedImports(): Int = error("the drawing screen never writes")
    }
}
