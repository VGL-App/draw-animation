package com.vgl.draw.animation.feature.export

import android.system.ErrnoException
import android.system.OsConstants
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.data.DefaultExportRunner
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.data.ExportRunResult
import com.vgl.draw.animation.feature.export.data.ExportSizeEstimate
import com.vgl.draw.animation.feature.export.encode.GifPngExporter
import com.vgl.draw.animation.feature.export.encode.Mp4Exporter
import com.vgl.draw.animation.feature.export.encode.VideoSizeNotSupportedException
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import com.vgl.draw.animation.feature.export.model.ExportedFiles
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith

/**
 * [DefaultExportRunner] over two fake exporters that write one real file into the folder they are given and then do
 * [afterWrite], and a phone with [free] bytes left (plan T-045, section 4).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class DefaultExportRunnerTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val root: File by lazy { File(tmp.root, "export") }
    private val mp4 = FakeExporter()
    private val gifPng = FakeExporter()
    private var afterWrite: suspend (File) -> Unit = {}
    private var free = Long.MAX_VALUE / 2
    private var measured: File? = null
    private val runner by lazy {
        DefaultExportRunner(root, mp4, gifPng, Dispatchers.Unconfined) {
            measured = it
            free
        }
    }

    private val options = defaultOptions()

    private inner class FakeExporter :
        Mp4Exporter,
        GifPngExporter {
        val formats = mutableListOf<ExportFormat>()
        val folders = mutableListOf<File>()

        override suspend fun export(
            project: Project,
            options: ExportOptions,
            workDir: File,
            onFrameDone: (Int, Int) -> Unit,
        ): ExportedFiles {
            formats += options.format
            folders += workDir
            val file = File(workDir, "file").apply { writeText("data") }
            onFrameDone(1, 1)
            afterWrite(workDir)
            return ExportedFiles(listOf(file), file.length())
        }
    }

    private fun rootFiles(): List<File> = root.listFiles().orEmpty().toList()

    private suspend fun run(options: ExportOptions = this.options): ExportRunResult =
        runner.run(sampleProject(), options) { _, _ -> }

    private suspend fun reasonOf(error: Throwable, options: ExportOptions = this.options): ExportFailure {
        afterWrite = { throw error }
        val result = run(options)
        assertTrue("failed: $result", result is ExportRunResult.Failed)
        assertEquals("nothing left", emptyList<File>(), rootFiles())
        return (result as ExportRunResult.Failed).reason
    }

    /** As many bytes free as an export of [options] needs, less [missing]. */
    private fun missing(missing: Long, options: ExportOptions = this.options) {
        free = ExportSizeEstimate.bytes(sampleProject(), options) - missing
    }

    @Test
    fun format_picksExporter() = runTest {
        ExportFormat.entries.forEach { format ->
            val frames = mutableListOf<Pair<Int, Int>>()
            runner.run(sampleProject(), options.copy(format = format)) { done, total -> frames += done to total }
            assertEquals(listOf(1 to 1), frames)
        }
        assertEquals(listOf(ExportFormat.MP4), mp4.formats)
        assertEquals(
            listOf(ExportFormat.GIF, ExportFormat.PNG_SEQUENCE, ExportFormat.TRANSPARENT_GIF),
            gifPng.formats,
        )
    }

    @Test
    fun done_filesStayUntilDiscard() = runTest {
        val result = run()
        assertTrue("$result", result is ExportRunResult.Done)
        val file = (result as ExportRunResult.Done).files.files.single()
        assertEquals("data", file.readText())
        assertEquals(root, file.parentFile?.parentFile)
        runner.discard()
        assertFalse(file.exists())
        assertEquals(emptyList<File>(), rootFiles())
    }

    @Test
    fun cancel_deletesWorkFolder() = runTest {
        afterWrite = { awaitCancellation() }
        val job = launch { run() }
        runCurrent()
        assertEquals(1, rootFiles().size)
        job.cancel()
        runCurrent()
        assertTrue(job.isCompleted)
        assertEquals(emptyList<File>(), rootFiles())
    }

    @Test
    fun cancel_asItFinishes_deletesWorkFolder() = runTest {
        afterWrite = { currentCoroutineContext().job.cancel() }
        var result: ExportRunResult? = null
        launch { result = run() }.join()
        assertEquals(1, mp4.folders.size)
        assertNull(result)
        assertEquals(emptyList<File>(), rootFiles())
    }

    @Test
    fun oldFolders_deletedBeforeRun() = runTest {
        val old = List(2) { File(root, "old$it").apply { mkdirs() } }
        old.forEach { File(it, "animation.mp4").writeText("half") }
        var seen = emptyList<File>()
        afterWrite = { seen = rootFiles() }
        run()
        assertEquals(mp4.folders, seen)
        assertTrue(old.none { it.exists() })
    }

    @Test
    fun newRun_waitsForCancelledOne() = runTest {
        val closed = CompletableDeferred<Unit>()
        afterWrite = {
            try {
                awaitCancellation()
            } finally {
                withContext(NonCancellable) { closed.await() }
            }
        }
        val first = launch { run() }
        runCurrent()
        first.cancel()
        runCurrent()
        afterWrite = { awaitCancellation() }
        val second = launch { run() }
        runCurrent()
        assertEquals("the second waits", 1, mp4.folders.size)
        assertTrue("the first keeps its folder", mp4.folders.single().isDirectory)

        closed.complete(Unit)
        runCurrent()
        assertEquals(2, mp4.folders.size)
        assertEquals(listOf(mp4.folders.last()), rootFiles())
        second.cancel()
    }

    @Test
    fun lowStorage_byErrno() = runTest {
        val full = IOException("write", ErrnoException("write", OsConstants.ENOSPC))
        assertEquals("space left by the estimate", ExportFailure.LowStorage(10), reasonOf(full))
        missing(43_000_000L)
        assertEquals(ExportFailure.LowStorage(50), reasonOf(full))
        // Control: another error of the system.
        free = Long.MAX_VALUE / 2
        val denied = IOException("write", ErrnoException("write", OsConstants.EACCES))
        assertEquals(ExportFailure.Other, reasonOf(denied))
    }

    @Test
    fun lowStorage_byFreeSpace() = runTest {
        val error = IOException("Media call failed")
        missing(43_000_000L)
        assertEquals(ExportFailure.LowStorage(50), reasonOf(error))
        missing(50_000_000L)
        assertEquals(ExportFailure.LowStorage(50), reasonOf(error))
        missing(1L)
        assertEquals(ExportFailure.LowStorage(10), reasonOf(error))
        missing(0L)
        assertEquals(ExportFailure.Other, reasonOf(error))
    }

    /** The space of a folder that is gone reads as 0, which would say that the phone is full. */
    @Test
    fun rootGone_spaceOfItsParent() = runTest {
        afterWrite = {
            root.deleteRecursively()
            throw IOException("Media call failed")
        }
        assertEquals(ExportRunResult.Failed(ExportFailure.Other), run())
        assertEquals(tmp.root, measured)
    }

    @Test
    fun outOfMemory_isOther() = runTest {
        missing(43_000_000L)
        assertEquals(ExportFailure.Other, reasonOf(OutOfMemoryError("bitmap")))
    }

    @Test
    fun sizeNotSupported_only1080p() = runTest {
        missing(43_000_000L)
        val error = VideoSizeNotSupportedException(1080, 1920)
        assertEquals(ExportFailure.SizeNotSupported, reasonOf(error))
        // Nothing smaller to suggest.
        val small = options.copy(resolution = Resolution.P720)
        missing(43_000_000L, small)
        assertEquals(ExportFailure.Other, reasonOf(VideoSizeNotSupportedException(720, 1280), small))
    }

    /** A mistake in the code is not hidden behind "try again", and still leaves nothing. */
    @Test
    fun otherErrors_thrown() = runTest {
        afterWrite = { error("bug") }
        val thrown = runCatching { run() }.exceptionOrNull()
        assertTrue("$thrown", thrown is IllegalStateException)
        assertEquals(emptyList<File>(), rootFiles())
    }

    @Test
    fun folderNotMade_failed() = runTest {
        root.parentFile?.mkdirs()
        root.writeText("a file where the folder should be")
        assertEquals(ExportRunResult.Failed(ExportFailure.Other), run())
        assertTrue(mp4.folders.isEmpty())
    }
}
