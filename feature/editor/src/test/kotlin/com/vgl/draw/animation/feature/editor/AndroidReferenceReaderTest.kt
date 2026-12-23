package com.vgl.draw.animation.feature.editor

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.data.AndroidReferenceReader
import com.vgl.draw.animation.feature.editor.data.ReferenceMedia
import com.vgl.draw.animation.feature.editor.data.Turn
import com.vgl.draw.animation.feature.editor.data.referenceImageCount
import com.vgl.draw.animation.feature.editor.data.referenceSample
import com.vgl.draw.animation.feature.editor.data.turnOf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

/** [AndroidReferenceReader] over Robolectric's resolver and retriever (plan T-036, section 4). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AndroidReferenceReaderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val logger = RecordingAppLogger()
    private val reader = AndroidReferenceReader(context, logger)
    private val uri = Uri.parse("content://$AUTHORITY/1")
    private val images = mutableListOf<Bitmap>()
    private val told = mutableListOf<Pair<Int, Int>>()

    class MediaProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? = null

        override fun getType(uri: Uri): String? = mimeType

        override fun insert(uri: Uri, values: ContentValues?): Uri? = null

        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        companion object {
            var mimeType: String? = null
        }
    }

    @Before
    fun setUp() {
        Robolectric.setupContentProvider(MediaProvider::class.java, AUTHORITY)
    }

    @After
    fun tearDown() {
        ShadowMediaMetadataRetriever.reset()
    }

    private suspend fun read(fps: Int = 12): ReferenceMedia? = reader.read(uri.toString(), fps) { index, total, jpeg ->
        told += index to total
        images += BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
    }

    private fun photo(bytes: ByteArray) {
        MediaProvider.mimeType = "image/png"
        shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { ByteArrayInputStream(bytes) }
    }

    private fun png(width: Int, height: Int, argb: Int): ByteArray =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).let { bitmap ->
            bitmap.eraseColor(argb)
            ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }

    /** A video [millis] long (null: it does not say) and [width] x [height]; [colors] are its frames by number, at [fps]. */
    private fun video(millis: Long?, width: Int, height: Int, fps: Int, colors: Map<Int, Int>) {
        MediaProvider.mimeType = "video/mp4"
        val source = DataSource.toDataSource(context, uri)
        fun meta(key: Int, value: Any) = ShadowMediaMetadataRetriever.addMetadata(source, key, value.toString())
        millis?.let { meta(MediaMetadataRetriever.METADATA_KEY_DURATION, it) }
        meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH, width)
        meta(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT, height)
        val side = maxOf(width, height).coerceAtMost(1280)
        colors.forEach { (frame, color) ->
            val image = Bitmap.createBitmap(width / 10, height / 10, Bitmap.Config.ARGB_8888)
            image.eraseColor(color)
            ShadowMediaMetadataRetriever.addScaledFrame(source, frame * 1_000_000L / fps, side, side, image)
        }
    }

    private fun assertColor(expected: Int, image: Bitmap) {
        val actual = image.getPixel(image.width / 2, image.height / 2)
        val far = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue)
            .maxOf { abs(it(expected) - it(actual)) }
        assertTrue("expected ${Integer.toHexString(expected)}, was ${Integer.toHexString(actual)}", far <= 4)
    }

    @Test
    fun photo_oneImage_longSide1920() = runTest {
        photo(png(3000, 2000, Color.RED))
        assertEquals(ReferenceMedia(video = false, imageCount = 1), read())
        assertEquals(listOf(0 to 1), told)
        assertEquals(1920, images.single().width)
        assertEquals(1280, images.single().height)
        assertColor(Color.RED, images.single())
    }

    @Test
    fun photo_small_notEnlarged_transparentIsWhite() = runTest {
        photo(png(300, 200, Color.TRANSPARENT))
        read()
        assertEquals(300, images.single().width)
        assertColor(Color.WHITE, images.single())
    }

    @Test
    fun notAnImage_isNull_withoutTheAddressInTheLog() = runTest {
        photo(byteArrayOf(1, 2, 3))
        assertNull(read())
        assertTrue(images.isEmpty())
        assertTrue(logger.toString(), AUTHORITY !in logger.toString())
    }

    @Test
    fun video_oneImageABeat_atTheirTimes() = runTest {
        // 250 ms at 12 fps: beats at 0, 83 and 166 ms.
        video(250, 640, 360, fps = 12, colors = mapOf(0 to Color.RED, 1 to Color.GREEN, 2 to Color.BLUE))
        assertEquals(ReferenceMedia(video = true, imageCount = 3), read())
        assertEquals(listOf(0 to 3, 1 to 3, 2 to 3), told)
        assertColor(Color.RED, images[0])
        assertColor(Color.GREEN, images[1])
        assertColor(Color.BLUE, images[2])
    }

    /** The frames exist at 1280 only: asked for any other side, the decoder gives none. */
    @Test
    fun video_larger_longSide1280() = runTest {
        video(83, 3840, 2160, fps = 12, colors = mapOf(0 to Color.RED))
        assertEquals(ReferenceMedia(video = true, imageCount = 1), read())
        assertColor(Color.RED, images.single())
    }

    @Test
    fun video_frameMissing_keepsTheOneBefore_noFirstFrame_isNull() = runTest {
        video(250, 640, 360, fps = 12, colors = mapOf(0 to Color.RED, 2 to Color.BLUE))
        assertEquals(3, read()?.imageCount)
        assertColor(Color.RED, images[1])
        assertColor(Color.BLUE, images[2])

        ShadowMediaMetadataRetriever.reset()
        video(250, 640, 360, fps = 12, colors = mapOf(2 to Color.BLUE))
        assertNull(read())
    }

    @Test
    fun video_cancelled_stopsBeforeTheNextFrame() = runTest {
        video(1_000, 640, 360, fps = 12, colors = (0 until 12).associateWith { Color.RED })
        var given = 0
        val job = launch {
            reader.read(uri.toString(), 12) { _, _, _ ->
                given++
                if (given == 2) currentCoroutineContext().cancel(CancellationException("left"))
            }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(2, given)
    }

    @Test
    fun video_noDuration_orUnreadable_isNull() = runTest {
        video(null, 640, 360, fps = 12, colors = mapOf(0 to Color.RED))
        assertNull(read())

        ShadowMediaMetadataRetriever.reset()
        video(250, 640, 360, fps = 12, colors = mapOf(0 to Color.RED))
        ShadowMediaMetadataRetriever.addException(
            DataSource.toDataSource(context, uri),
            IllegalArgumentException("bad"),
        )
        assertNull(read())
        assertTrue(images.isEmpty())
    }

    /** From API 29 `release()` may throw: the images are read by then. */
    @Test
    @Config(shadows = [FailingRelease::class])
    fun video_releaseFails_keepsTheResult() = runTest {
        video(83, 640, 360, fps = 12, colors = mapOf(0 to Color.RED))
        assertEquals(ReferenceMedia(video = true, imageCount = 1), read())
        assertTrue(logger.entries.any { "not closed" in it.message })
    }

    @Implements(MediaMetadataRetriever::class)
    class FailingRelease : ShadowMediaMetadataRetriever() {
        @Implementation
        fun release(): Unit = throw IOException("release")
    }

    /** Blue, red at the top right as stored. Turned 90 degrees that corner is bottom right; transposed, bottom left. */
    @Test
    fun photo_turnedByExif_pixelsInPlace() = runTest {
        fun corners(image: Bitmap): List<Boolean> {
            val far = 10
            return listOf(
                far to far,
                image.width - far to far,
                far to image.height - far,
                image.width - far to image.height - far,
            ).map { (x, y) -> image.getPixel(x, y).let { Color.red(it) > 200 && Color.blue(it) < 60 } }
        }
        for ((orientation, red) in listOf(1 to 1, 6 to 3, 5 to 2)) {
            images.clear()
            photo(jpegWithOrientation(orientation))
            read()
            val image = images.single()
            val upright = orientation == 1
            assertEquals("$orientation", if (upright) 200 to 100 else 100 to 200, image.width to image.height)
            assertEquals("$orientation", List(4) { it == red }, corners(image))
        }
    }

    /** 200 x 100, with an EXIF segment that holds only [orientation]. */
    private fun jpegWithOrientation(orientation: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.BLUE)
        for (x in 150 until 200) for (y in 0 until 40) bitmap.setPixel(x, y, Color.RED)
        val jpeg = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
        val tiff = "4D4D002A00000008" + "0001" + "011200030000000100%02X0000".format(orientation) + "00000000"
        val segment = ("FFE10022" + "457869660000" + tiff).chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        return jpeg.copyOfRange(0, 2) + segment + jpeg.copyOfRange(2, jpeg.size)
    }

    @Test
    fun imageCount_tenSecondsAtMost() {
        assertEquals(120, referenceImageCount(10_000, 12))
        assertEquals(120, referenceImageCount(60_000, 12))
        assertEquals(300, referenceImageCount(60_000, 30))
        assertEquals(1, referenceImageCount(1, 12))
        assertEquals(13, referenceImageCount(1_001, 12))
        assertEquals(0, referenceImageCount(0, 12))
    }

    @Test
    fun sample_neverUnderTheKeptSide() {
        assertEquals(1, referenceSample(1920, 1080))
        assertEquals(1, referenceSample(3000, 2000))
        assertEquals(2, referenceSample(4000, 3000))
        assertEquals(4, referenceSample(12000, 9000))
    }

    @Test
    fun turn_ofEveryOrientation() {
        assertEquals(Turn(0, false), turnOf(ExifInterface.ORIENTATION_NORMAL))
        assertEquals(Turn(90, false), turnOf(ExifInterface.ORIENTATION_ROTATE_90))
        assertEquals(Turn(180, false), turnOf(ExifInterface.ORIENTATION_ROTATE_180))
        assertEquals(Turn(270, false), turnOf(ExifInterface.ORIENTATION_ROTATE_270))
        assertEquals(Turn(0, true), turnOf(ExifInterface.ORIENTATION_FLIP_HORIZONTAL))
        assertEquals(Turn(180, true), turnOf(ExifInterface.ORIENTATION_FLIP_VERTICAL))
        assertEquals(Turn(270, true), turnOf(ExifInterface.ORIENTATION_TRANSPOSE))
        assertEquals(Turn(90, true), turnOf(ExifInterface.ORIENTATION_TRANSVERSE))
    }

    private companion object {
        const val AUTHORITY = "reference.test"
    }
}
