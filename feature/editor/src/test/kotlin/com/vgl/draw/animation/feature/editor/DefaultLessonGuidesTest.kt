package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.content.LessonLoadFailure
import com.vgl.draw.animation.core.lessons.content.LessonPackResult
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.data.DefaultLessonGuides
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** [DefaultLessonGuides] over content and progress in memory, images in real files (plan T-039, section 4). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultLessonGuidesTest {
    @get:Rule
    val tempFolder = TemporaryFolder()

    private val content = MemoryContent()
    private val progress = MemoryProgress()
    private val logger = RecordingAppLogger()
    private val guides = DefaultLessonGuides(content, progress, logger)

    private fun png(file: File, color: Int, width: Int = 4) {
        checkNotNull(file.parentFile).mkdirs()
        val image = Bitmap.createBitmap(width, 4, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }
        file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun attempt_onlyOfThisProject() = runTest {
        val attempt = sampleAttempt(step = 2)
        progress.progress.value = LessonProgress(inProgress = mapOf(SAMPLE_LESSON_ID to attempt))
        assertEquals(attempt, guides.lessonAttempt(sampleLessonProject()).first())
        assertNull("no lesson", guides.lessonAttempt(sampleProject()).first())
        progress.progress.value =
            LessonProgress(inProgress = mapOf(SAMPLE_LESSON_ID to attempt.copy(projectId = "another")))
        assertNull("another project", guides.lessonAttempt(sampleLessonProject()).first())
        progress.progress.value = LessonProgress(inProgress = mapOf("another" to attempt))
        assertNull("another lesson", guides.lessonAttempt(sampleLessonProject()).first())
    }

    @Test
    fun loadLesson_unavailable_null() = runTest {
        content.result = LessonPackResult.Ready(sampleLesson())
        assertEquals(sampleLesson(), guides.loadLesson(SAMPLE_LESSON_ID, "1.0.0"))
        assertEquals("version, then lesson", listOf("1.0.0" to SAMPLE_LESSON_ID), content.asked)
        content.result = LessonPackResult.Unavailable(LessonLoadFailure.NETWORK)
        assertNull(guides.loadLesson(SAMPLE_LESSON_ID, "1.0.0"))
        assertEquals(listOf("Lesson: steps not loaded NETWORK"), logger.entries.map { it.message })
    }

    @Test
    fun images_decoded_brokenIsNull() = runTest {
        val pack = sampleLesson().copy(dir = tempFolder.root)
        png(File(tempFolder.root, "guides/2.png"), Color.RED)
        png(File(tempFolder.root, "demo/2/0.png"), Color.GREEN)
        png(File(tempFolder.root, "demo/2/1.png"), Color.BLUE)
        File(tempFolder.root, "demo/2/2.png").writeText("no image")
        assertEquals(Color.RED, guides.guideImage(pack, 2)?.getPixel(1, 1))
        val first = guides.demoImage(pack, 2, 0, reuse = null)
        assertEquals(Color.GREEN, first?.getPixel(1, 1))
        assertTrue("ready to be used again", first?.isMutable == true)
        val second = guides.demoImage(pack, 2, 1, reuse = first)
        assertSame("decoded into the image given", first, second)
        assertEquals(Color.BLUE, second?.getPixel(1, 1))
        assertEquals(emptyList<String>(), logger.entries.map { it.message })

        // Smaller than the image: it gets one of its own.
        val small = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val other = guides.demoImage(pack, 2, 0, reuse = small)
        assertNotNull(other)
        assertNotSame(small, other)

        assertNull("broken", guides.demoImage(pack, 2, 2, reuse = null))
        assertNull("past the end", guides.demoImage(pack, 2, 3, reuse = null))
        assertNull("this step has no guide", guides.guideImage(pack, 3))
        assertEquals("no path", listOf("Lesson: demo image not read"), logger.entries.map { it.message })
    }

    @Test
    fun setStep_passesOn() = runTest {
        assertTrue(guides.setLessonStep(SAMPLE_LESSON_ID, 3))
        assertEquals(listOf(SAMPLE_LESSON_ID to 3), progress.steps)
        progress.there = false
        assertTrue(!guides.setLessonStep(SAMPLE_LESSON_ID, 4))
        progress.fails = true
        try {
            guides.setLessonStep(SAMPLE_LESSON_ID, 4)
            fail("expected an IOException")
        } catch (e: IOException) {
            // For the view model to try again.
        }
    }

    private class MemoryContent : LessonContent {
        var result: LessonPackResult = LessonPackResult.Unavailable(LessonLoadFailure.OTHER)
        val asked = mutableListOf<Pair<String, String>>()

        override fun library(): Flow<LessonLibraryState> = error("not here")

        override suspend fun thumbnail(version: String, entry: LessonEntry): File? = error("not here")

        override suspend fun loadPack(version: String, lessonId: String): LessonPackResult {
            asked += version to lessonId
            return result
        }
    }

    private class MemoryProgress : LessonProgressStore {
        override val progress = MutableStateFlow(LessonProgress())
        val steps = mutableListOf<Pair<String, Int>>()
        var there = true
        var fails = false

        override suspend fun start(lessonId: String, attempt: LessonAttempt) = error("not here")

        override suspend fun setStep(lessonId: String, step: Int): Boolean {
            if (fails) throw IOException("cannot write")
            if (there) steps += lessonId to step
            return there
        }

        override suspend fun complete(lessonId: String, nowMillis: Long): Long? = error("not here")
    }
}
