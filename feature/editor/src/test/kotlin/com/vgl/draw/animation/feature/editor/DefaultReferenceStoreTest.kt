package com.vgl.draw.animation.feature.editor

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.ReferenceType
import com.vgl.draw.animation.core.project.repository.NewProject
import com.vgl.draw.animation.core.project.repository.ProjectFailure
import com.vgl.draw.animation.core.project.repository.ProjectListItem
import com.vgl.draw.animation.core.project.repository.ProjectRepository
import com.vgl.draw.animation.core.project.repository.ProjectResult
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectImport
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.editor.data.DefaultEditorRepository
import com.vgl.draw.animation.feature.editor.data.DefaultReferenceStore
import com.vgl.draw.animation.feature.editor.data.ReferenceFailure
import com.vgl.draw.animation.feature.editor.data.ReferenceImport
import com.vgl.draw.animation.feature.editor.data.ReferenceMedia
import com.vgl.draw.animation.feature.editor.data.ReferenceReader
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** [DefaultReferenceStore] over a project in memory (plan T-036, section 4). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DefaultReferenceStoreTest {
    private val disk = Disk(sampleProject())
    private val reader = StepReader()
    private val logger = RecordingAppLogger()

    // Two objects over one disk, as the view model of a screen left and the one of the project opened again.
    private val references = DefaultReferenceStore(disk, disk, reader, logger)
    private val other = DefaultReferenceStore(disk, disk, reader, logger)
    private val video3 = ReferenceLayer(ReferenceType.VIDEO, "jpg", frameCount = 3)

    private fun images() = disk.files.keys.map { it.relativePath }.sorted()

    @Test
    fun import_filesFirst_projectLast_withProgress() = runTest {
        val progress = mutableListOf<Pair<Int, Int>>()
        val result = references.importReference(SAMPLE_PROJECT_ID, "u", 12) { done, total -> progress += done to total }
        assertEquals(ReferenceImport.Added(video3), result)
        assertEquals(video3, disk.project?.reference)
        assertEquals(40, disk.project?.reference?.opacityPercent)
        assertEquals(listOf("reference/0.jpg", "reference/1.jpg", "reference/2.jpg"), images())
        assertEquals(listOf(1 to 3, 2 to 3, 3 to 3), progress)
        assertEquals(listOf("file", "file", "file", "json"), disk.calls)
    }

    @Test
    fun import_notUsable_afterSomeImages_leavesNothing() = runTest {
        reader.answer = null
        assertEquals(
            ReferenceImport.Failed(ReferenceFailure.NOT_USABLE),
            references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> },
        )
        assertTrue("was ${images()}", images().isEmpty())
        assertNull(disk.project?.reference)
    }

    @Test
    fun import_diskFull_orJsonNotWritten_leavesNothing() = runTest {
        disk.failFileAt = 2
        assertEquals(
            ReferenceImport.Failed(ReferenceFailure.NO_SPACE),
            references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> },
        )
        assertTrue("was ${images()}", images().isEmpty())

        disk.failFileAt = null
        disk.failure = ProjectFailure.WRITE_FAILED
        assertEquals(
            ReferenceImport.Failed(ReferenceFailure.SAVE_FAILED),
            references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> },
        )
        assertTrue("was ${images()}", images().isEmpty())
        assertNull(disk.project?.reference)
    }

    /** The import begun first is still running, given up, when the project opens again and imports: L-030. */
    @Test
    fun import_cancelled_deletesItsFiles_beforeTheNextOneWrites() = runTest {
        reader.gates[0] = CompletableDeferred()
        val first = launch { references.importReference(SAMPLE_PROJECT_ID, "first", 12) { _, _ -> } }
        runCurrent()
        // Condition: the first one has written two images and waits.
        assertEquals(listOf("reference/0.jpg", "reference/1.jpg"), images())

        val second = async { other.importReference(SAMPLE_PROJECT_ID, "second", 12) { _, _ -> } }
        runCurrent()
        assertEquals("the second waits for the first", listOf("first"), reader.reads)

        first.cancel()
        assertEquals(ReferenceImport.Added(video3), second.await())
        assertEquals(listOf("reference/0.jpg", "reference/1.jpg", "reference/2.jpg"), images())
        assertTrue(disk.files.values.all { it.decodeToString().startsWith("second") })
    }

    /** Given up while `project.json` is being written, which nothing stops: the layer is taken back. */
    @Test
    fun import_cancelledWhileProjectIsWritten_leavesNothing_nextOneWorks() = runTest {
        val gate = CompletableDeferred<Unit>()
        disk.saveGate = gate
        val job = launch { references.importReference(SAMPLE_PROJECT_ID, "first", 12) { _, _ -> } }
        runCurrent()
        // Condition: every image is there and the write of the project waits.
        assertEquals(3, images().size)
        assertEquals(1, disk.savesBegun)

        job.cancel()
        gate.complete(Unit)
        job.join()
        assertNull(disk.project?.reference)
        assertTrue("was ${images()}", images().isEmpty())

        assertEquals(
            ReferenceImport.Added(video3),
            other.importReference(SAMPLE_PROJECT_ID, "second", 12) { _, _ -> },
        )
        assertEquals(3, images().size)
    }

    /** The same, and the project cannot be written again: it still names the layer, so the files stay with it. */
    @Test
    fun import_cancelledWhileProjectIsWritten_notTakenBack_keepsItsFiles() = runTest {
        val gate = CompletableDeferred<Unit>()
        disk.saveGate = gate
        val job = launch { references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> } }
        runCurrent()
        job.cancel()
        disk.failFromSave = 2
        gate.complete(Unit)
        job.join()
        assertEquals(video3, disk.project?.reference)
        assertEquals(3, images().size)
    }

    /** The two stores of the drawing screen read and write one `project.json`: neither loses what the other wrote. */
    @Test
    fun frameRateSaved_whileTheLayerIsWritten_bothStay() = runTest {
        val editor = DefaultEditorRepository(
            disk,
            disk,
            DefaultEditorRepositoryTest.CountingThumbnails(),
            DefaultEditorRepositoryTest.MemorySettings(),
            logger,
            NoPreferences,
            references,
            FakeEditorRepository(),
        )
        val gate = CompletableDeferred<Unit>()
        disk.saveGate = gate
        val import = async { references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> } }
        runCurrent()
        assertEquals("the layer is being written", 1, disk.savesBegun)
        val rate = async { editor.saveFrameRate(SAMPLE_PROJECT_ID, FrameRate.FPS_30) }
        runCurrent()

        gate.complete(Unit)
        assertEquals(ReferenceImport.Added(video3), import.await())
        assertEquals(SaveOutcome.SAVED, rate.await())
        assertEquals(video3, disk.project?.reference)
        assertEquals(FrameRate.FPS_30, disk.project?.frameRate)
    }

    private object NoPreferences : DataStore<Preferences> {
        override val data: Flow<Preferences> = emptyFlow()

        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = error("not used")
    }

    @Test
    fun import_whenOneIsThere_changesNothing() = runTest {
        references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> }
        val before = images()
        assertEquals(
            ReferenceImport.Failed(ReferenceFailure.SAVE_FAILED),
            references.importReference(SAMPLE_PROJECT_ID, "v", 12) { _, _ -> },
        )
        assertEquals(before, images())
        assertEquals(listOf("u"), reader.reads)
    }

    @Test
    fun remove_projectFirst_thenFiles_failureKeepsBoth() = runTest {
        references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> }
        disk.failure = ProjectFailure.WRITE_FAILED
        assertEquals(SaveOutcome.FAILED, references.removeReference(SAMPLE_PROJECT_ID))
        assertEquals(3, images().size)
        assertEquals(video3, disk.project?.reference)

        disk.failure = null
        assertEquals(SaveOutcome.SAVED, references.removeReference(SAMPLE_PROJECT_ID))
        assertNull(disk.project?.reference)
        assertTrue(images().isEmpty())
    }

    @Test
    fun save_onlyOpacityAndSwitch_neverBringsALayerBack() = runTest {
        assertEquals(SaveOutcome.SAVED, references.saveReference(SAMPLE_PROJECT_ID, video3.copy(opacityPercent = 70)))
        assertNull(disk.project?.reference)
        references.importReference(SAMPLE_PROJECT_ID, "u", 12) { _, _ -> }
        references.saveReference(SAMPLE_PROJECT_ID, ReferenceLayer(ReferenceType.IMAGE, "png", 9, 70, false))
        assertEquals(video3.copy(opacityPercent = 70, visible = false), disk.project?.reference)
    }

    /** Gives two of three images, waits for the gate of its call when it has one, then the third. */
    private class StepReader : ReferenceReader {
        val reads = mutableListOf<String>()
        val gates = mutableMapOf<Int, CompletableDeferred<Unit>>()
        var answer: ReferenceMedia? = ReferenceMedia(video = true, imageCount = 3)

        override suspend fun read(
            uri: String,
            fps: Int,
            onImage: suspend (index: Int, total: Int, jpeg: ByteArray) -> Unit,
        ): ReferenceMedia? {
            val call = reads.size
            reads += uri
            repeat(2) { onImage(it, 3, "$uri-$it".toByteArray()) }
            gates[call]?.await()
            if (answer != null) onImage(2, 3, "$uri-2".toByteArray())
            return answer
        }
    }

    /** One project, its files and its `project.json`, in memory. */
    private class Disk(var project: Project?) :
        ProjectStore,
        ProjectRepository {
        val files = mutableMapOf<ProjectFile, ByteArray>()
        val calls = mutableListOf<String>()
        var failFileAt: Int? = null
        var failure: ProjectFailure? = null

        /** Every [save] waits for it; the saves from number [failFromSave] on (from 1) fail. */
        var saveGate: CompletableDeferred<Unit>? = null
        var failFromSave: Int? = null
        var savesBegun = 0
            private set

        override suspend fun read(id: ProjectId): ProjectReadResult =
            project?.let { ProjectReadResult.Ok(it) } ?: ProjectReadResult.NotFound

        override suspend fun writeFile(id: ProjectId, file: ProjectFile, bytes: ByteArray) {
            if ((file as ProjectFile.ReferenceImage).index == failFileAt) throw IOException("ENOSPC")
            calls += "file"
            files[file] = bytes
        }

        override suspend fun deleteFile(id: ProjectId, file: ProjectFile) {
            files.remove(file)
        }

        override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? = files[file]

        override suspend fun save(project: Project): ProjectResult<Project> {
            savesBegun++
            saveGate?.await()
            val first = failFromSave
            if (first != null && savesBegun >= first) return ProjectResult.Failure(ProjectFailure.WRITE_FAILED)
            failure?.let { return ProjectResult.Failure(it) }
            calls += "json"
            this.project = project
            return ProjectResult.Success(project)
        }

        override val projects: Flow<List<ProjectListItem>> get() = error("not used")
        override val createdCount: Flow<Int> get() = error("not used")

        override suspend fun ids(): List<ProjectId> = error("not used")

        override suspend fun write(project: Project) = error("not used")

        override suspend fun deleteIncomplete(): Int = error("not used")

        override suspend fun beginImport(): ProjectImport = error("not used")

        override suspend fun deleteAbandonedImports(): Int = error("not used")

        override suspend fun create(request: NewProject): ProjectResult<Project> = error("not used")

        override suspend fun rename(id: ProjectId, name: String): ProjectResult<Project> = error("not used")

        override suspend fun duplicate(id: ProjectId): ProjectResult<Project> = error("not used")

        override suspend fun delete(id: ProjectId): Nothing = error("not used")

        override suspend fun saveCells(
            id: ProjectId,
            cells: Map<ProjectFile.Cell, ByteArray>,
        ): ProjectResult<Project> = error("not used")

        override fun refresh() = error("not used")
    }
}
