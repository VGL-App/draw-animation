package com.vgl.draw.animation

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId
import com.vgl.draw.animation.core.project.model.SoundType
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.feature.export.encode.SoundFiles
import com.vgl.draw.animation.feature.export.encode.WatermarkPainter
import com.vgl.draw.animation.feature.export.encode.createMp4Exporter
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Makes real MP4 files with the encoders of the device and reads them back. The encoders of the JVM tests are fakes,
 * so only this shows that a file opens, has every image, and has its sound in the right place.
 */
@RunWith(AndroidJUnit4::class)
class Mp4ExportTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val root = File(context.cacheDir, "mp4-export-test")
    private val logger = RecordingAppLogger()

    @After
    fun deleteFiles() {
        root.deleteRecursively()
    }

    @Test
    fun mp4_readsBack() {
        val project = project(frames = 6).withSoundAt(frame = 3, extension = "wav")

        val file = export(project, tone())

        val video = track(file, "video/")
        assertEquals(MediaFormat.MIMETYPE_VIDEO_AVC, video.getString(MediaFormat.KEY_MIME))
        assertEquals(720, video.getInteger(MediaFormat.KEY_WIDTH))
        assertEquals(720, video.getInteger(MediaFormat.KEY_HEIGHT))
        assertNear("duration", 500_000L, video.getLong(MediaFormat.KEY_DURATION), 20_000L)
        assertEquals(List(6) { it * 1_000_000L / FPS }, sampleTimes(file, "video/").sorted().map(::toBeat))
        assertFrameColors(file, frames = 6)
        assertToneFrom(file, 250_000L)
        val soundTimes = sampleTimes(file, "audio/")
        assertNear("first sound", 0L, soundTimes.first(), 1_000L)
        // The last one starts before the end of the video, and lasts 23 ms.
        assertNear("last sound", 500_000L - 12_000L, soundTimes.last(), 12_000L)
        assertEquals(soundTimes.sorted(), soundTimes)
    }

    /** The sound of the first file, AAC in MP4, is the sound of the second project. */
    @Test
    fun m4aSound_heard() {
        val first = export(project(frames = 6).withSoundAt(frame = 0, extension = "wav"), tone(), "first")

        val second = export(project(frames = 6).withSoundAt(frame = 3, extension = "m4a"), first.readBytes(), "second")

        assertToneFrom(second, 250_000L)
    }

    @Test
    fun oneBeat_hasLength() {
        val file = export(project(frames = 1), sound = null)

        assertNear("duration", 83_333L, track(file, "video/").getLong(MediaFormat.KEY_DURATION), 20_000L)
    }

    /** 1080 is not a multiple of 16, and the width of a portrait frame. */
    @Test
    fun portrait1080p_readsBack() {
        val file = export(project(frames = 4, AspectRatio.PORTRAIT_9_16), sound = null, resolution = Resolution.P1080)

        val video = track(file, "video/")
        assertEquals(1080, video.getInteger(MediaFormat.KEY_WIDTH))
        assertEquals(1920, video.getInteger(MediaFormat.KEY_HEIGHT))
        assertFrameColors(file, frames = 4)
    }

    private fun export(
        project: Project,
        sound: ByteArray?,
        folder: String = "work",
        resolution: Resolution = Resolution.P720,
    ): File = runBlocking {
        val exporter = createMp4Exporter(
            renderer = ColorRenderer,
            watermark = WatermarkPainter.create(context),
            sounds = object : SoundFiles {
                override suspend fun read(projectId: ProjectId, clip: SoundClip): ByteArray? = sound
            },
            logger = logger,
        )
        val work = File(root, folder)
        val result = withTimeout(TIMEOUT_MILLIS) {
            exporter.export(project, ExportOptions(ExportFormat.MP4, resolution, watermark = false), work) { _, _ -> }
        }
        assertEquals(listOf("animation.mp4"), work.list()!!.toList())
        assertTrue(logger.entries.toString(), logger.entries.none { "left out" in it.message })
        result.files.single()
    }

    private fun project(frames: Int, ratio: AspectRatio = AspectRatio.SQUARE_1_1): Project = Project.create(
        id = ProjectId.random(),
        name = "Test",
        aspectRatio = ratio,
        resolution = Resolution.P720,
        frameRate = FrameRate.FPS_12,
        background = Background.Solid(BackgroundColor.WHITE),
        firstLayerName = "Layer 1",
        nowMillis = 0L,
    ).copy(frames = List(frames) { Frame(FrameId.random()) })

    private fun Project.withSoundAt(frame: Int, extension: String): Project = copy(
        sounds = listOf(
            SoundClip(SoundClipId.random(), SoundType.EFFECT, "Tone", extension, frames[frame].id, 200L, null),
        ),
    )

    /** A WAV file, one channel: 200 ms of a loud 440 Hz tone. */
    private fun tone(): ByteArray {
        val samples = SAMPLE_RATE / 5
        val bytes = ByteBuffer.allocate(44 + samples * 2).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray()).putInt(36 + samples * 2).put("WAVEfmt ".toByteArray()).putInt(16)
        bytes.putShort(1).putShort(1).putInt(SAMPLE_RATE).putInt(SAMPLE_RATE * 2).putShort(2).putShort(16)
        bytes.put("data".toByteArray()).putInt(samples * 2)
        repeat(samples) { bytes.putShort((20_000 * sin(2 * PI * 440 * it / SAMPLE_RATE)).toInt().toShort()) }
        return bytes.array()
    }

    private fun <T> withTrack(file: File, type: String, block: (MediaExtractor, MediaFormat) -> T): T {
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(file.path)
            val index = (0 until extractor.trackCount).first {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith(type)
            }
            extractor.selectTrack(index)
            return block(extractor, extractor.getTrackFormat(index))
        } finally {
            extractor.release()
        }
    }

    private fun track(file: File, type: String): MediaFormat = withTrack(file, type) { _, format -> format }

    private fun sampleTimes(file: File, type: String): List<Long> = withTrack(file, type) { extractor, _ ->
        buildList {
            while (extractor.sampleTime >= 0) {
                add(extractor.sampleTime)
                extractor.advance()
            }
        }
    }

    /** The exact time of the beat nearest to [micros]: files keep times in coarser units. */
    private fun toBeat(micros: Long): Long {
        val beat = (micros * FPS + 500_000L) / 1_000_000L
        val exact = beat * 1_000_000L / FPS
        assertNear("time of an image", exact, micros, 1_000L)
        return exact
    }

    /** Every image is nearest to its own colour: decoders differ in how exactly they give colours back. */
    private fun assertFrameColors(file: File, frames: Int) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            for (frame in 0 until frames) {
                val middle = (2 * frame + 1) * 1_000_000L / (2 * FPS)
                val bitmap = retriever.getFrameAtTime(
                    frame * 1_000_000L / FPS + 1_000L,
                    MediaMetadataRetriever.OPTION_CLOSEST,
                )!!
                val seen = bitmap.getPixel(bitmap.width / 2, bitmap.height / 2)
                val nearest = COLORS.minBy { distance(it, seen) }
                assertEquals("frame $frame near $middle: #%08X".format(seen), COLORS[frame], nearest)
            }
        } finally {
            retriever.release()
        }
    }

    private fun distance(a: Int, b: Int): Int =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

    /** Quiet, then loud from [micros] on. */
    private fun assertToneFrom(file: File, micros: Long) {
        val sound = decodeSound(file)
        val start = sound.indexOfFirst { abs(it.toInt()) > LOUD }
        assertTrue("silent", start >= 0)
        val startMicros = start * 1_000_000L / SAMPLE_RATE
        println("Mp4ExportTest: sound expected at $micros, heard at $startMicros")
        assertNear("start of the sound", micros, startMicros, SOUND_TOLERANCE_MICROS)
    }

    /** The left channel of the sound of [file]. */
    private fun decodeSound(file: File): ShortArray = withTrack(file, "audio/") { extractor, format ->
        val decoder = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
        try {
            decoder.configure(format, null, null, 0)
            decoder.start()
            val info = MediaCodec.BufferInfo()
            val left = mutableListOf<Short>()
            val deadline = System.nanoTime() + TIMEOUT_MILLIS * 1_000_000L
            while (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM == 0) {
                assertTrue("decoder stuck", System.nanoTime() < deadline)
                val input = decoder.dequeueInputBuffer(10_000L)
                if (input >= 0) {
                    val size = extractor.readSampleData(decoder.getInputBuffer(input)!!, 0)
                    val flags = if (size < 0) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0
                    decoder.queueInputBuffer(
                        input,
                        0,
                        size.coerceAtLeast(0),
                        extractor.sampleTime.coerceAtLeast(0),
                        flags,
                    )
                    extractor.advance()
                }
                val output = decoder.dequeueOutputBuffer(info, 10_000L)
                if (output >= 0) {
                    val samples = decoder.getOutputBuffer(output)!!.order(ByteOrder.nativeOrder()).asShortBuffer()
                    for (i in 0 until info.size / 2 step 2) left += samples.get(i)
                    decoder.releaseOutputBuffer(output, false)
                }
            }
            left.toShortArray()
        } finally {
            decoder.release()
        }
    }

    private fun assertNear(what: String, expected: Long, actual: Long, tolerance: Long) =
        assertTrue("$what: $actual instead of $expected", abs(actual - expected) <= tolerance)

    /** Fills frame k with the k-th colour. */
    private object ColorRenderer : FrameRenderer {
        override suspend fun render(
            project: Project,
            frameIndex: Int,
            size: RenderSize,
            includeBackground: Boolean,
        ): Bitmap = throw UnsupportedOperationException()

        override suspend fun renderInto(target: Bitmap, project: Project, frameIndex: Int, includeBackground: Boolean) {
            target.eraseColor(COLORS[frameIndex])
        }
    }

    private companion object {
        const val FPS = 12
        const val SAMPLE_RATE = 44_100
        const val LOUD = 3_000
        const val SOUND_TOLERANCE_MICROS = 20_000L
        const val TIMEOUT_MILLIS = 60_000L
        val COLORS = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN, Color.MAGENTA)
    }
}
