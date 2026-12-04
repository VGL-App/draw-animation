package com.vgl.draw.animation.feature.lessons

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.vgl.draw.animation.core.lessons.content.LessonContent
import com.vgl.draw.animation.core.lessons.content.LessonEntry
import com.vgl.draw.animation.core.lessons.content.LessonLibraryState
import com.vgl.draw.animation.core.lessons.content.LessonLoadFailure
import com.vgl.draw.animation.core.lessons.content.LessonPackResult
import com.vgl.draw.animation.core.lessons.progress.CompletedLesson
import com.vgl.draw.animation.core.lessons.progress.LessonAttempt
import com.vgl.draw.animation.core.lessons.progress.LessonProgress
import com.vgl.draw.animation.core.lessons.progress.LessonProgressStore
import com.vgl.draw.animation.feature.lessons.data.DefaultLessonsRepository
import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * [DefaultLessonsRepository] over a fake [LessonContent]: the card image is read from the file `:core:lessons` keeps,
 * scaled down while decoding. Native graphics, so the files are really written and decoded.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DefaultLessonsRepositoryTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val content = FakeContent()
    private val progressStore = FakeProgressStore()
    private val lesson = testLessons.first()

    private fun repository(scope: TestScope) =
        DefaultLessonsRepository(content, progressStore, UnconfinedTestDispatcher(scope.testScheduler))

    @Suppress("DEPRECATION")
    private fun imageFile(name: String, format: Bitmap.CompressFormat, width: Int, height: Int): File {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val file = folder.newFile(name)
        file.outputStream().use { assertEquals(true, bitmap.compress(format, 90, it)) }
        return file
    }

    @Test
    @Suppress("DEPRECATION")
    fun thumbnail_readsAndShrinks() = runTest {
        val repository = repository(this)
        // 2000 px wide: read at a third, as 2000 / 512 is 3.
        content.file = imageFile("thumb.webp", Bitmap.CompressFormat.WEBP, 2000, 1120)
        val webp = repository.thumbnail(TEST_VERSION, lesson)
        assertNotNull("webp", webp)
        assertEquals(667, webp!!.width)
        assertEquals(listOf("v1/bouncing-ball"), content.thumbnailCalls)

        content.file = imageFile("thumb.png", Bitmap.CompressFormat.PNG, 2000, 1120)
        assertEquals(666, repository.thumbnail(TEST_VERSION, lesson)?.width)

        content.file = imageFile("thumb.jpg", Bitmap.CompressFormat.JPEG, 2000, 1120)
        assertEquals(666, repository.thumbnail(TEST_VERSION, lesson)?.width)

        // An image of the size of a card is read whole.
        content.file = imageFile("small.webp", Bitmap.CompressFormat.WEBP, 504, 282)
        val small = repository.thumbnail(TEST_VERSION, lesson)
        assertEquals(504, small?.width)
        assertEquals(282, small?.height)
    }

    @Test
    @Suppress("DEPRECATION")
    fun thumbnail_brokenOrMissing_isNull() = runTest {
        val repository = repository(this)
        // Control: a good file reads.
        content.file = imageFile("good.webp", Bitmap.CompressFormat.WEBP, 336, 188)
        assertEquals(336, repository.thumbnail(TEST_VERSION, lesson)?.width)

        content.file = folder.newFile("broken.webp").apply { writeText("not an image") }
        assertNull(repository.thumbnail(TEST_VERSION, lesson))

        // The file went away after :core:lessons returned it.
        content.file = File(folder.root, "gone.webp")
        assertNull(repository.thumbnail(TEST_VERSION, lesson))

        // :core:lessons could not load it.
        content.file = null
        assertNull(repository.thumbnail(TEST_VERSION, lesson))
        assertEquals(4, content.thumbnailCalls.size)
    }

    @Test
    fun libraryAndProgress_comeFromCore() = runTest {
        val repository = repository(this)
        val ready = LessonLibraryState.Ready(TEST_VERSION, testIndex())
        content.libraryStates = listOf(LessonLibraryState.Loading, ready)
        repository.library().test {
            assertEquals(LessonLibraryState.Loading, awaitItem())
            assertEquals(ready, awaitItem())
            awaitComplete()
        }
        val progress = LessonProgress(completed = mapOf("bouncing-ball" to CompletedLesson("p1")))
        progressStore.state.value = progress
        repository.progress.test {
            assertEquals(progress, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    private class FakeContent : LessonContent {
        var file: File? = null
        var libraryStates: List<LessonLibraryState> = emptyList()
        val thumbnailCalls = mutableListOf<String>()

        override fun library(): Flow<LessonLibraryState> = flowOf(*libraryStates.toTypedArray())

        override suspend fun thumbnail(version: String, entry: LessonEntry): File? {
            thumbnailCalls += "$version/${entry.id}"
            return file
        }

        override suspend fun loadPack(version: String, lessonId: String): LessonPackResult =
            LessonPackResult.Unavailable(LessonLoadFailure.NOT_FOUND)
    }

    private class FakeProgressStore : LessonProgressStore {
        val state = MutableStateFlow(LessonProgress())
        override val progress: Flow<LessonProgress> get() = state

        override suspend fun start(lessonId: String, attempt: LessonAttempt) = Unit

        override suspend fun setStep(lessonId: String, step: Int): Boolean = false

        override suspend fun complete(lessonId: String, nowMillis: Long): Long? = null
    }
}
