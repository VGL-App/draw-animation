package com.vgl.draw.animation

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.net.Uri
import android.provider.MediaStore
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
import com.vgl.draw.animation.core.project.render.FrameRenderer
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.feature.editor.data.createReferenceReader
import com.vgl.draw.animation.feature.export.encode.SoundFiles
import com.vgl.draw.animation.feature.export.encode.WatermarkPainter
import com.vgl.draw.animation.feature.export.encode.createMp4Exporter
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions
import java.io.File
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Reads a real video with the decoder of the device (plan T-069). The decoder of the JVM tests is a fake, so only this
 * shows that frames come in order, with their colours, and upright. The video is the app's own export.
 */
@RunWith(AndroidJUnit4::class)
class ReferenceVideoTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val root = File(context.cacheDir, "reference-video-test")
    private val logger = RecordingAppLogger()
    private val shared = mutableListOf<Uri>()

    @After
    fun deleteFiles() {
        shared.forEach { context.contentResolver.delete(it, null, null) }
        root.deleteRecursively()
    }

    @Test
    fun video_readInOrder_timesAndColors() {
        val images = read(export())

        assertImages(images, blackCorner = 0)
    }

    /** The same samples, in a file that says to turn them. */
    @Test
    fun turnedVideo_standsUpright() {
        val images = read(turned(export(), 90))

        assertImages(images, blackCorner = 1)
    }

    /** One image a colour, in order, none from the slow way; the black corner counted clockwise from the top left. */
    private fun assertImages(images: List<Bitmap>, blackCorner: Int) {
        assertTrue(
            logger.entries.toString(),
            logger.entries.any { it.message == "Reference decoder: ${COLORS.size} of ${COLORS.size} images" },
        )
        assertEquals(COLORS.size, images.size)
        images.forEachIndexed { index, image ->
            assertEquals(720 to 720, image.width to image.height)
            val seen = image.getPixel(360, 360)
            assertEquals("image $index: #%08X".format(seen), COLORS[index], COLORS.minBy { distance(it, seen) })
            val black = listOf(40 to 40, 680 to 40, 680 to 680, 40 to 680)
                .map { (x, y) -> distance(Color.BLACK, image.getPixel(x, y)) < 100 }
            assertEquals("corners of image $index", List(4) { it == blackCorner }, black)
        }
    }

    private fun read(video: File): List<Bitmap> = runBlocking {
        val uri = share(video)
        val images = mutableListOf<Bitmap>()
        withTimeout(TIMEOUT_MILLIS) {
            createReferenceReader(context, logger).read(uri.toString(), FPS) { _, _, jpeg ->
                images += BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
            }
        }
        images
    }

    /** As the photo picker gives it: an address of a provider, which says it is a video. */
    private fun share(video: File): Uri {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "reference-video-test.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)!!
        shared += uri
        context.contentResolver.openOutputStream(uri)!!.use { out -> video.inputStream().use { it.copyTo(out) } }
        return uri
    }

    private fun turned(video: File, degrees: Int): File {
        val file = File(root, "turned.mp4")
        val extractor = MediaExtractor()
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        try {
            extractor.setDataSource(video.path)
            extractor.selectTrack(0)
            val track = muxer.addTrack(extractor.getTrackFormat(0))
            muxer.setOrientationHint(degrees)
            muxer.start()
            val buffer = ByteBuffer.allocate(1 shl 20)
            val info = MediaCodec.BufferInfo()
            while (true) {
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val key = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                info.set(0, size, extractor.sampleTime, if (key) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                muxer.writeSampleData(track, buffer, info)
                extractor.advance()
            }
            muxer.stop()
        } finally {
            muxer.release()
            extractor.release()
        }
        return file
    }

    private fun export(): File = runBlocking {
        val project = Project.create(
            id = ProjectId.random(),
            name = "Test",
            aspectRatio = AspectRatio.SQUARE_1_1,
            resolution = Resolution.P720,
            frameRate = FrameRate.FPS_12,
            background = Background.Solid(BackgroundColor.WHITE),
            firstLayerName = "Layer 1",
            nowMillis = 0L,
        ).copy(frames = List(COLORS.size) { Frame(FrameId.random()) })
        val exporter = createMp4Exporter(
            renderer = ColorRenderer,
            watermark = WatermarkPainter.create(context),
            sounds = object : SoundFiles {
                override suspend fun read(projectId: ProjectId, clip: SoundClip): ByteArray? = null
            },
            logger = logger,
        )
        val options = ExportOptions(ExportFormat.MP4, Resolution.P720, watermark = false)
        withTimeout(TIMEOUT_MILLIS) { exporter.export(project, options, File(root, "work")) { _, _ -> } }.files.single()
    }

    private fun distance(a: Int, b: Int): Int =
        abs(Color.red(a) - Color.red(b)) + abs(Color.green(a) - Color.green(b)) + abs(Color.blue(a) - Color.blue(b))

    /** Fills frame k with the k-th colour, its top left corner black. */
    private object ColorRenderer : FrameRenderer {
        override suspend fun render(
            project: Project,
            frameIndex: Int,
            size: RenderSize,
            includeBackground: Boolean,
        ): Bitmap = throw UnsupportedOperationException()

        override suspend fun renderInto(target: Bitmap, project: Project, frameIndex: Int, includeBackground: Boolean) {
            target.eraseColor(COLORS[frameIndex])
            val side = target.width / 4
            target.setPixels(IntArray(side * side) { Color.BLACK }, 0, side, 0, 0, side, side)
        }
    }

    private companion object {
        const val FPS = 12
        const val TIMEOUT_MILLIS = 60_000L
        val COLORS = listOf(Color.RED, Color.GREEN, Color.BLUE, Color.YELLOW, Color.CYAN, Color.MAGENTA)
    }
}
