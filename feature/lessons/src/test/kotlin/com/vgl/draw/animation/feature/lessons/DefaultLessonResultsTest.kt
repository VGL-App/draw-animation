package com.vgl.draw.animation.feature.lessons

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.lessons.progress.CompletedLesson
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.core.project.storage.CorruptReason
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.feature.lessons.data.DefaultLessonResults
import java.io.IOException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** [DefaultLessonResults] over a project store and a progress store in memory, and a renderer that fills red. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultLessonResultsTest {
    private val store = FakeProjectStore(CallLog())
    private val progress = FakeLessonProgressStore(CallLog())
    private val renderer = RedRenderer()
    private var now = 0L
    private val results = DefaultLessonResults(store, renderer, progress, clock = { now })

    @Test
    fun project_onlyReadable() = runTest {
        val project = doneProject()
        store.put(project)
        assertEquals(project, results.project(project.id))

        assertNull(results.project(testProjectId(1)))
        store.results[project.id] = ProjectReadResult.Corrupt(name = "Lesson", reason = CorruptReason.INVALID_JSON)
        assertNull(results.project(project.id))
        store.results[project.id] = ProjectReadResult.NewerVersion(version = 99, name = "Lesson")
        assertNull(results.project(project.id))
    }

    @Test
    fun preview_firstFrameAtThumbnailSize() = runTest {
        val preview = results.preview(doneProject(aspectRatio = AspectRatio.LANDSCAPE_16_9))!!.asAndroidBitmap()
        assertEquals(listOf(512, 288), listOf(preview.width, preview.height))
        assertEquals(Color.RED, preview.getPixel(256, 144))
        assertEquals("the first frame, over the background", listOf(0 to true), renderer.calls)
    }

    @Test
    fun preview_notDrawn_isNull() = runTest {
        for (error in listOf(IOException("gone"), OutOfMemoryError("full"))) {
            renderer.error = error
            assertNull("$error", results.preview(doneProject()))
        }
        assertEquals("the renderer was asked", 2, renderer.calls.size)
    }

    @Test
    fun complete_atTheTimeOfTheClock_once() = runTest {
        // Started at 1 000 ms.
        progress.start("bouncing-ball", attempt(step = 5))
        now = 91_000L
        assertEquals(90_000L, results.complete("bouncing-ball"))
        assertEquals(mapOf("bouncing-ball" to CompletedLesson(testProjectId(1).value)), progress.state.value.completed)
        now = 95_000L
        assertNull(results.complete("bouncing-ball"))
    }

    /** [calls] are the frame and `includeBackground` of each call; [error] is thrown when set. */
    private class RedRenderer : FrameRenderer {
        val calls = mutableListOf<Pair<Int, Boolean>>()
        var error: Throwable? = null

        override suspend fun render(
            project: Project,
            frameIndex: Int,
            size: RenderSize,
            includeBackground: Boolean,
        ): Bitmap {
            calls += frameIndex to includeBackground
            error?.let { throw it }
            return Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.RED)
            }
        }

        override suspend fun renderInto(
            target: Bitmap,
            project: Project,
            frameIndex: Int,
            includeBackground: Boolean,
        ) = error("not used")
    }
}
