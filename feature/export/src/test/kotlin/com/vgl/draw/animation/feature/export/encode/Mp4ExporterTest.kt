package com.vgl.draw.animation.feature.export.encode

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Mp4ExporterTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val watermark: WatermarkPainter by lazy { WatermarkPainter.create(context) }
    private val logger = RecordingAppLogger()
    private val renderer = FakeFrameRenderer()

    @Test
    fun heldFrames_oneImagePerBeat() = runTest {
        val writer = FakeMp4Writer()

        val result = exporter(writer).export(exportTestProject(listOf(1, 3, 2)), options(), workDir()) { _, _ -> }

        assertEquals(
            listOf(0L, 83_333L, 166_666L, 250_000L, 333_333L, 416_666L),
            writer.images.map { it.ptsMicros },
        )
        assertEquals(listOf(RED, GREEN, GREEN, GREEN, BLUE, BLUE).map(::yuvOf), writer.images.map { it.color })
        assertEquals(3, renderer.calls.size)
        assertTrue(renderer.calls.all { it.includeBackground })
        assertEquals(500_000L, writer.finishedAt)
        assertEquals(1, writer.closed)
        assertEquals(listOf("animation.mp4"), result.files.map { it.name })
        assertEquals(result.files.single().length(), result.totalBytes)
    }

    @Test
    fun heldFrame_convertedOnce() = runTest {
        var conversions = 0
        val writer = FakeMp4Writer()

        exporter(writer) { pixels, image ->
            conversions++
            argbToYuv420(pixels, image)
        }.export(exportTestProject(listOf(4, 1)), options(), workDir()) { _, _ -> }

        assertEquals(2, conversions)
        assertEquals(5, writer.images.size)
    }

    @Test
    fun oneBeat_twoImages() = runTest {
        val writer = FakeMp4Writer()

        exporter(writer).export(exportTestProject(listOf(1)), options(), workDir()) { _, _ -> }

        assertEquals(listOf(0L, 41_666L), writer.images.map { it.ptsMicros })
        assertEquals(1, writer.images.map { it.color }.distinct().size)
        assertEquals(83_333L, writer.finishedAt)
    }

    @Test
    fun size_followsRatioAndQuality() = runTest {
        for (ratio in AspectRatio.entries) {
            for (resolution in Resolution.entries) {
                val writer = FakeMp4Writer()
                val project = exportTestProject(listOf(1), aspectRatio = ratio)

                exporter(writer).export(project, options(resolution), workDir()) { _, _ -> }

                val size = RenderSize.forExport(project, resolution)
                assertEquals(Mp4Spec(size.width, size.height, 12, withSound = false), writer.spec)
            }
        }
    }

    @Test
    fun progress_oncePerFrame() = runTest {
        val writer = FakeMp4Writer()
        val progress = mutableListOf<Triple<Int, Int, Int>>()

        exporter(writer).export(exportTestProject(listOf(1, 3, 2)), options(), workDir()) { done, total ->
            progress += Triple(done, total, writer.images.size)
        }

        assertEquals(listOf(Triple(1, 3, 1), Triple(2, 3, 4), Triple(3, 3, 6)), progress)
    }

    @Test
    fun cancel_deletesEverything() = runTest {
        val reached = CompletableDeferred<Unit>()
        val waits: suspend () -> Unit = {
            reached.complete(Unit)
            awaitCancellation()
        }
        val control = workDir()
        exporter(FakeMp4Writer()).export(withSounds(1), options(), control) { _, _ -> }
        assertEquals(listOf("animation.mp4"), control.list()!!.toList())

        lateinit var job: Job
        val secondFrame = FakeMp4Writer()
        val dir = workDir()
        job =
            launch {
                exporter(secondFrame).export(withSounds(1), options(), dir) { done, _ ->
                    if (done ==
                        2
                    ) {
                        job.cancel()
                    }
                }
            }
        job.join()
        assertCancelled(job, dir)
        assertEquals(2, secondFrame.images.size)
        assertEquals(1, secondFrame.closed)

        val waiting = FakeMp4Writer(onImage = { waits() })
        cancelWhen(reached, waiting)
        assertEquals(1, waiting.closed)

        val decoding = CompletableDeferred<Unit>()
        val notOpened = FakeMp4Writer()
        val decoder = FakePcmDecoder(onDecode = { _, _ ->
            decoding.complete(Unit)
            awaitCancellation()
        })
        cancelWhen(decoding, notOpened, decoder)
        assertNull(notOpened.spec)
    }

    /** The file is complete, and the caller has not got it yet. */
    @Test
    fun cancelWhileClosing_deletesFile() = runTest {
        lateinit var job: Job
        val writer = FakeMp4Writer(onClose = { job.cancel() })
        val dir = workDir()

        job = launch { exporter(writer).export(withSounds(1), options(), dir) { _, _ -> } }
        job.join()

        assertEquals(250_000L, writer.finishedAt)
        assertCancelled(job, dir)
        assertTrue(logger.entries.none { it.message.startsWith("Export finished") })
    }

    @Test
    fun cancel_closeThrows_stillCancelled() = runTest {
        val reached = CompletableDeferred<Unit>()
        val writer = FakeMp4Writer(
            onImage = {
                reached.complete(Unit)
                awaitCancellation()
            },
            onClose = { throw IllegalStateException("codec") },
        )

        cancelWhen(reached, writer)

        assertEquals(1, writer.closed)
    }

    @Test
    fun failure_deletesEverything_isIOException() = runTest {
        val cases = listOf(
            "frame" to exporter(FakeMp4Writer(), renderer = FakeFrameRenderer(failAt = 1)),
            "writer" to exporter(FakeMp4Writer(onImage = { if (it == 2) throw IOException("encoder") })),
            "sound file" to exporter(FakeMp4Writer(), FakePcmDecoder(onDecode = { _, _ -> throw IOException("full") })),
        )
        for ((name, exporter) in cases) {
            val dir = workDir().apply { mkdirs() }
            File(dir, "keep.txt").writeText("kept")

            val error = runCatching { exporter.export(withSounds(1), options(), dir) { _, _ -> } }.exceptionOrNull()

            assertTrue("$name: $error", error is IOException)
            assertEquals(name, listOf("keep.txt"), dir.list()!!.toList())
        }
        assertEquals(3, logger.entries.count { it.level == LogLevel.WARN && it.message.startsWith("Export failed: ") })
        assertTrue(logger.entries.all { it.error == null })
    }

    @Test
    fun sizeNotSupported_beforeAnyFrame() = runTest {
        val decoder = FakePcmDecoder()

        val error = runCatching {
            exporter(FakeMp4Writer(unsupported = true), decoder).export(withSounds(1), options(), workDir()) { _, _ -> }
        }.exceptionOrNull()

        assertTrue("$error", error is VideoSizeNotSupportedException)
        assertTrue(renderer.calls.isEmpty())
        assertTrue(decoder.filesSeen.isEmpty())
    }

    @Test
    fun logs_sizeNotSupported_byItsName() = runTest {
        val error = VideoSizeNotSupportedException(720, 720).apply { initCause(IOException("configure")) }

        runCatching {
            exporter(FakeMp4Writer(onImage = { throw error }))
                .export(exportTestProject(listOf(1)), options(), workDir()) { _, _ -> }
        }

        assertEquals("Export failed: VideoSizeNotSupportedException", logger.entries.last().message)
    }

    @Test
    fun watermark_everyFrameOrNone() = runTest {
        val point = pillPoint(watermark.pillBounds(720, 720))
        val project = exportTestProject(listOf(1, 2, 1))
        val on = FakeMp4Writer(point)
        val off = FakeMp4Writer(point)

        exporter(on).export(project, options(watermark = true), workDir()) { _, _ -> }
        exporter(off).export(project, options(watermark = false), workDir()) { _, _ -> }

        val plain = listOf(RED, GREEN, GREEN, BLUE).map(::yuvOf)
        assertEquals(plain, off.images.map { it.color })
        on.images.forEachIndexed { i, image ->
            assertNotEquals("image $i", plain[i], image.color)
            assertTrue("image $i: darker", image.color.y < plain[i].y)
        }
    }

    @Test
    fun project_onlyRead() = runTest {
        val project = withSounds(2)
        val before = project.copy()

        exporter(FakeMp4Writer()).export(project, options(), workDir()) { _, _ -> }

        assertEquals(before, project)
        assertTrue(renderer.calls.isNotEmpty())
        assertTrue(renderer.calls.all { it.project === project })
    }

    @Test
    fun sound_betweenImages_wholeProject() = runTest {
        val writer = FakeMp4Writer()
        val base = exportTestProject(List(6) { 1 })
        val project = base.copy(sounds = listOf(soundClip(base.frames[3].id, durationMillis = 100L)))

        exporter(writer).export(project, options(), workDir()) { _, _ -> }

        assertEquals(true, writer.spec?.withSound)
        val samples = writer.sounds.flatMap { it.samples }
        assertEquals(22_050 * 2, samples.size)
        assertEquals(11_025, samples.indexOfFirst { it != 0.toShort() } / 2)
        assertEquals(11_025 + 4_410 - 1, samples.indexOfLast { it != 0.toShort() } / 2)
        // Never more than about one image ahead of the sound, or the sound of the images.
        assertFalse(writer.order.zipWithNext().any { (a, b) -> a == "image" && b == "image" })
        assertEquals(writer.sounds.map { it.ptsMicros }.sorted(), writer.sounds.map { it.ptsMicros })
    }

    @Test
    fun decoders_oneAtATime() = runTest {
        val decoder = FakePcmDecoder(onDecode = { _, _ -> assertTrue(renderer.calls.isEmpty()) })

        exporter(FakeMp4Writer(), decoder).export(withSounds(3), options(), workDir()) { _, _ -> }

        assertEquals(
            listOf(
                setOf("sound-0.src"),
                setOf("sound-0.pcm", "sound-1.src"),
                setOf("sound-0.pcm", "sound-1.pcm", "sound-2.src"),
            ),
            decoder.filesSeen,
        )
    }

    @Test
    fun brokenSound_leftOut() = runTest {
        val project = withSounds(5)
        val (missing, unreadable, tooLarge, broken) = project.sounds
        val files = FakeSoundFiles { clip ->
            when (clip) {
                missing -> null
                unreadable -> throw IOException("/secret/path")
                tooLarge -> throw OutOfMemoryError()
                broken -> byteArrayOf(1)
                else -> byteArrayOf(2)
            }
        }
        // The broken one fails after part of it was written.
        val decoder = FakePcmDecoder(onDecode = { source, _ ->
            if (source.readBytes().single() == 1.toByte()) throw BrokenSoundException("half", IOException("codec"))
        })
        val writer = FakeMp4Writer()
        val dir = workDir()

        exporter(writer, decoder, files).export(project, options(), dir) { _, _ -> }

        assertEquals(3, writer.images.size)
        assertEquals(true, writer.spec?.withSound)
        assertEquals(1_000, writer.sounds.first().samples.first().toInt())
        assertEquals(listOf("animation.mp4"), dir.list()!!.toList())
        val warnings = logger.entries.filter { it.level == LogLevel.WARN }
        assertEquals(
            listOf("BrokenSoundException", "IOException", "OutOfMemoryError", "IOException").map {
                "Sound left out: $it"
            },
            warnings.map { it.message },
        )
        assertTrue(warnings.all { it.error == null })
    }

    @Test
    fun onlyBrokenSound_noAudioTrack() = runTest {
        val writer = FakeMp4Writer()
        val base = exportTestProject(listOf(1, 1, 1))
        val project = base.copy(sounds = listOf(soundClip(base.frames[1].id)))

        exporter(writer, files = FakeSoundFiles { null }).export(project, options(), workDir()) { _, _ -> }

        assertEquals(false, writer.spec?.withSound)
        assertTrue(writer.sounds.isEmpty())
        assertEquals(3, writer.images.size)
    }

    @Test
    fun noSound_noAudioTrack() = runTest {
        val writer = FakeMp4Writer()

        exporter(writer).export(exportTestProject(listOf(1)), options(), workDir()) { _, _ -> }

        assertEquals(false, writer.spec?.withSound)
    }

    @Test
    fun otherFormats_rejected() = runTest {
        val dir = workDir()
        for (format in ExportFormat.entries - ExportFormat.MP4) {
            val error = runCatching {
                exporter(FakeMp4Writer())
                    .export(exportTestProject(listOf(1)), ExportOptions(format, Resolution.P720, false), dir) { _, _ ->
                    }
            }.exceptionOrNull()
            assertTrue("$format: $error", error is IllegalArgumentException)
        }
        assertFalse(dir.exists())
    }

    @Test
    fun logs_finishWithoutProjectData() = runTest {
        val project = withSounds(1)
        val dir = workDir()

        exporter(FakeMp4Writer()).export(project, options(), dir) { _, _ -> }

        assertEquals(
            listOf("Export finished: format=MP4, frames=3, size=720x720, sounds=1, bytes=3"),
            logger.entries.map { it.message },
        )
    }

    private fun TestScope.exporter(
        writer: FakeMp4Writer,
        decoder: PcmDecoder = FakePcmDecoder(),
        files: SoundFiles = FakeSoundFiles(),
        renderer: FakeFrameRenderer = this@Mp4ExporterTest.renderer,
        convert: (IntArray, Yuv420Image) -> Unit = ::argbToYuv420,
    ): Mp4Exporter = DefaultMp4Exporter(
        renderer,
        watermark,
        files,
        writer,
        decoder,
        StandardTestDispatcher(testScheduler),
        logger,
        convert,
    )

    private suspend fun TestScope.cancelWhen(
        reached: CompletableDeferred<Unit>,
        writer: FakeMp4Writer,
        decoder: PcmDecoder = FakePcmDecoder(),
    ) {
        val dir = workDir()
        val job = launch { exporter(writer, decoder).export(withSounds(1), options(), dir) { _, _ -> } }
        reached.await()
        assertTrue("control: files exist before", dir.list()!!.isNotEmpty())
        job.cancel()
        job.join()
        assertCancelled(job, dir)
    }

    private fun assertCancelled(job: Job, dir: File) {
        assertTrue(job.isCancelled)
        assertEquals(emptyList<String>(), dir.list()!!.toList())
        assertEquals("Export cancelled", logger.entries.last().message)
    }

    private fun options(resolution: Resolution = Resolution.P720, watermark: Boolean = false): ExportOptions =
        ExportOptions(ExportFormat.MP4, resolution, watermark)

    /** Three frames and [count] sounds from the start. */
    private fun withSounds(count: Int): Project =
        exportTestProject(listOf(1, 1, 1)).copy(sounds = List(count) { soundClip(null) })

    private var workDirs = 0

    private fun workDir(): File = File(tmp.root, "work${workDirs++}")
}
