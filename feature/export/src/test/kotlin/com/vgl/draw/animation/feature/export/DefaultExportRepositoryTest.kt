package com.vgl.draw.animation.feature.export

import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.storage.CorruptReason
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectImport
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.export.data.DefaultExportRepository
import com.vgl.draw.animation.feature.export.encode.FakeFrameRenderer
import com.vgl.draw.animation.feature.export.encode.RED
import com.vgl.draw.animation.feature.export.encode.RenderCall
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * [DefaultExportRepository] over a store in memory and a renderer that fills frame 0 with red (plan T-042, section
 * 4). The store fails on every call that writes: the Export screen writes nothing into a project.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultExportRepositoryTest {
    private val store = ReadOnlyStore()

    @Test
    fun open_onlyReadable() = runTest {
        val repository = DefaultExportRepository(store, FakeFrameRenderer())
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
    fun preview_firstFrameWithBackground() = runTest {
        val renderer = FakeFrameRenderer()
        val repository = DefaultExportRepository(store, renderer)
        val project = sampleProject()
        val preview = repository.preview(project).asAndroidBitmap()
        // 9:16 inside the 512 px square of a project thumbnail.
        assertEquals(
            listOf(RenderCall(project, frameIndex = 0, includeBackground = true, width = 288, height = 512)),
            renderer.calls,
        )
        assertEquals(288, preview.width)
        assertEquals(512, preview.height)
        assertEquals(RED, preview.getPixel(144, 256))

        val wide = sampleProject(aspectRatio = AspectRatio.LANDSCAPE_16_9)
        val widePreview = repository.preview(wide).asAndroidBitmap()
        assertEquals(512, widePreview.width)
        assertEquals(288, widePreview.height)
        assertEquals(2, renderer.calls.size)
        assertTrue(renderer.calls.all { it.frameIndex == 0 && it.includeBackground })
    }

    @Test
    fun preview_anyFrame() = runTest {
        val renderer = FakeFrameRenderer()
        DefaultExportRepository(store, renderer).preview(sampleProject(), frameIndex = 28)
        assertEquals(listOf(28), renderer.calls.map { it.frameIndex })
        assertTrue(renderer.calls.all { it.includeBackground })
    }

    @Test
    fun preview_unreadableFrame_throwsIOException() = runTest {
        val repository = DefaultExportRepository(store, FakeFrameRenderer(failAt = 0))
        val error = runCatching { repository.preview(sampleProject()) }.exceptionOrNull()
        assertTrue("error: $error", error is IOException)
    }

    /** Answers [read] with [result]; any other call fails the test. */
    private class ReadOnlyStore : ProjectStore {
        var result: ProjectReadResult = ProjectReadResult.NotFound
        val reads = mutableListOf<ProjectId>()

        override suspend fun read(id: ProjectId): ProjectReadResult {
            reads += id
            return result
        }

        override suspend fun ids(): List<ProjectId> = error("not used by the Export screen")

        override suspend fun write(project: Project) = error("the Export screen never writes")

        override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? =
            error("files are read by the renderer")

        override suspend fun writeFile(id: ProjectId, file: ProjectFile, bytes: ByteArray) =
            error("the Export screen never writes")

        override suspend fun deleteFile(id: ProjectId, file: ProjectFile) = error("the Export screen never writes")

        override suspend fun delete(id: ProjectId) = error("the Export screen never writes")

        override suspend fun deleteIncomplete(): Int = error("the Export screen never writes")

        override suspend fun beginImport(): ProjectImport = error("the Export screen never writes")

        override suspend fun deleteAbandonedImports(): Int = error("the Export screen never writes")
    }
}
