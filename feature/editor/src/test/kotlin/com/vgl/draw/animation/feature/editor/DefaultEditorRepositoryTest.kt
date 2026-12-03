package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.core.project.storage.CorruptReason
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectImport
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.editor.data.DefaultEditorRepository
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * [DefaultEditorRepository] over a store and a renderer in memory (plan T-018, section 4). The store fails on every
 * call that writes: the drawing screen of this version only reads.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultEditorRepositoryTest {
    private val store = ReadOnlyStore()
    private val renderer = RecordingRenderer()
    private val repository = DefaultEditorRepository(store, renderer)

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
    fun frameImage_projectSizeWithBackground() = runTest {
        val project = sampleProject()
        val image = repository.frameImage(project, frameIndex = 3)
        assertEquals(1080, image.width)
        assertEquals(1920, image.height)
        assertEquals(
            listOf(RenderCall(frameIndex = 3, size = RenderSize(1080, 1920), includeBackground = true)),
            renderer.calls,
        )
        assertTrue(store.reads.isEmpty())
    }

    private data class RenderCall(val frameIndex: Int, val size: RenderSize, val includeBackground: Boolean)

    private class RecordingRenderer : FrameRenderer {
        val calls = mutableListOf<RenderCall>()

        override suspend fun render(
            project: Project,
            frameIndex: Int,
            size: RenderSize,
            includeBackground: Boolean,
        ): Bitmap {
            calls += RenderCall(frameIndex, size, includeBackground)
            return Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        }

        override suspend fun renderInto(target: Bitmap, project: Project, frameIndex: Int, includeBackground: Boolean) {
            error("not used by the drawing screen")
        }
    }

    /** Answers [read] with [result]; any other call fails the test. */
    private class ReadOnlyStore : ProjectStore {
        var result: ProjectReadResult = ProjectReadResult.NotFound
        val reads = mutableListOf<ProjectId>()

        override suspend fun read(id: ProjectId): ProjectReadResult {
            reads += id
            return result
        }

        override suspend fun ids(): List<ProjectId> = error("not used by the drawing screen")

        override suspend fun write(project: Project) {
            error("the drawing screen never writes")
        }

        override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? =
            error("not used by the drawing screen")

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
