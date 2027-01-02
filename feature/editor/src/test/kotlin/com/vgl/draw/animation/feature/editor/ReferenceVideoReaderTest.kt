package com.vgl.draw.animation.feature.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.data.AndroidReferenceReader
import com.vgl.draw.animation.feature.editor.data.ReferenceMedia
import com.vgl.draw.animation.feature.editor.data.VideoFrames
import com.vgl.draw.animation.feature.editor.data.VideoStep
import com.vgl.draw.animation.feature.editor.data.isPlain
import com.vgl.draw.animation.feature.editor.data.nearestTimes
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowMediaMetadataRetriever
import org.robolectric.shadows.util.DataSource

/**
 * A video read in one pass, and the slow way taking over (plan T-069, section 4). The fake decoder gives a shade of red
 * by frame number; the slow way gives blue, so the colour of an image tells where it comes from.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReferenceVideoReaderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val logger = RecordingAppLogger()
    private val uri = Uri.parse("content://$AUTHORITY/1")
    private val told = mutableListOf<Pair<Int, Int>>()
    private val images = mutableListOf<Bitmap>()
    private var now = 0L

    private class FakeFrames(
        private val frames: List<Long>,
        private val listed: List<Long> = frames,
        override val degrees: Int = 0,
        private val beforeRead: (next: Int) -> VideoStep? = { null },
        private val beforeImage: (frame: Int) -> Unit = {},
        private val timesFail: Throwable? = null,
        private val picture: (frame: Int) -> Bitmap = { solid(Color.rgb(shade(it), 0, 0)) },
    ) : VideoFrames {
        var at = -1
        var taken = mutableListOf<Int>()
        var closed = 0

        override suspend fun times(untilMicros: Long): List<Long> = timesFail?.let { throw it } ?: listed

        override fun read(): VideoStep {
            beforeRead(at + 1)?.let { return it }
            if (at == frames.lastIndex) return VideoStep.End
            at++
            return VideoStep.Frame(frames[at])
        }

        override fun image(maxSide: Int): Bitmap {
            beforeImage(at)
            taken += at
            return picture(at)
        }

        override fun close() {
            closed++
        }
    }

    @Before
    fun setUp() {
        Robolectric.setupContentProvider(AndroidReferenceReaderTest.MediaProvider::class.java, AUTHORITY)
        AndroidReferenceReaderTest.MediaProvider.mimeType = "video/mp4"
        slowWay(frames = 0 until 6)
    }

    @After
    fun tearDown() = ShadowMediaMetadataRetriever.reset()

    /** 500 ms: six beats at 12 fps, blue at each of [frames]. */
    private fun slowWay(frames: Iterable<Int>) {
        ShadowMediaMetadataRetriever.reset()
        val source = DataSource.toDataSource(context, uri)
        mapOf(
            MediaMetadataRetriever.METADATA_KEY_DURATION to 500,
            MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH to 64,
            MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT to 36,
        ).forEach { (key, value) -> ShadowMediaMetadataRetriever.addMetadata(source, key, value.toString()) }
        frames.forEach {
            ShadowMediaMetadataRetriever.addScaledFrame(source, it * 1_000_000L / 12, 64, 64, solid(Color.BLUE))
        }
    }

    private suspend fun read(onImage: suspend (Int) -> Unit = {}, open: () -> VideoFrames): ReferenceMedia? {
        told.clear()
        images.clear()
        return AndroidReferenceReader(context, logger, {
            open()
        }, { now }).read(uri.toString(), 12) { index, total, jpeg ->
            told += index to total
            images += BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
            onImage(index)
        }
    }

    /** The frame each image comes from; null for the slow way. */
    private fun origins(): List<Int?> = images.map { image ->
        val color = image.getPixel(image.width / 2, image.height / 2)
        if (Color.blue(color) > 200) null else (0..15).minBy { abs(shade(it) - Color.red(color)) }
    }

    private fun assertSix() = assertEquals(List(6) { it to 6 }, told)

    /** Cancelling is no failure of the decoder: the slow way is not asked. */
    private fun assertNotTakenForFailure() =
        assertTrue("${logger.entries}", logger.entries.none { "Reference decoder" in it.message })

    private val warnings get() = logger.entries.filter { it.level == LogLevel.WARN }

    @Test
    fun inOrder_nearestFrames_inOnePass() = runTest {
        val frames = FakeFrames(thirtyFps)
        assertEquals(ReferenceMedia(video = true, imageCount = 6), read { frames })
        assertSix()
        assertEquals(listOf(0, 2, 5, 8, 10, 12), origins())
        assertEquals(6, frames.taken.size)
        assertEquals(1, frames.closed)
        assertTrue(logger.entries.any { it.message == "Reference decoder: 6 of 6 images" })
        assertTrue("$warnings", warnings.isEmpty())
    }

    @Test
    fun nearestTimes_beforeOrAfter_tieIsTheEarlier() {
        // Beats at 0, 100 and 200 ms.
        assertEquals(listOf(0L, 90_000L, 220_000L), nearestTimes(listOf(0L, 90_000L, 120_000L, 220_000L), 10, 3))
        assertEquals(listOf(0L, 50_000L, 150_000L), nearestTimes(listOf(0L, 50_000L, 150_000L, 250_000L), 10, 3))
        assertEquals(listOf(7L, 7L, 7L), nearestTimes(listOf(7L), 10, 3))
        assertEquals(listOf(40_000L, 110_000L, 190_000L), nearestTimes(listOf(40_000L, 110_000L, 190_000L), 10, 3))
    }

    @Test
    fun fewerFramesThanBeats_imageRepeats_encodedOnce() = runTest {
        val frames = FakeFrames(listOf(0L, 166_667L, 333_333L))
        read { frames }
        assertSix()
        assertEquals(listOf(0, 1, 2), frames.taken)
        assertEquals(listOf(0, 0, 1, 1, 2, 2), origins())
    }

    @Test
    fun wantedFrameNeverComes_nextOneTakesItsPlace() = runTest {
        // Frame 5 is never given: the one after it stands in, and the later ones move up by one in the fake.
        read { FakeFrames(thirtyFps - thirtyFps[5], listed = thirtyFps) }
        assertSix()
        assertEquals(listOf(0, 2, 5, 7, 9, 11), origins())
    }

    @Test
    fun failsPartWay_slowWayGoesOn() = runTest {
        val cases = listOf<Pair<String, () -> FakeFrames>>(
            "read" to { FakeFrames(thirtyFps, beforeRead = { if (it == 6) throw IllegalStateException() else null }) },
            "image" to { FakeFrames(thirtyFps, beforeImage = { if (it > 5) throw IOException() }) },
            "memory" to { FakeFrames(thirtyFps, beforeImage = { if (it > 5) throw OutOfMemoryError() }) },
        )
        for ((name, open) in cases) {
            val before = warnings.size
            val frames = open()
            assertEquals(name, 6, read { frames }?.imageCount)
            assertSix()
            assertEquals(name, listOf(0, 2, 5, null, null, null), origins())
            assertEquals(name, 1, frames.closed)
            assertEquals(name, before + 1, warnings.size)
        }
    }

    @Test
    fun openFails_allFromTheSlowWay() = runTest {
        read { FakeFrames(thirtyFps) }
        assertEquals("control", 0, origins().first())
        for (error in listOf(IOException(), IllegalStateException(), OutOfMemoryError())) {
            assertEquals(6, read { throw error }?.imageCount)
            assertSix()
            assertEquals("$error", List(6) { null }, origins())
        }
    }

    @Test
    fun timesFail_allFromTheSlowWay() = runTest {
        read { FakeFrames(thirtyFps) }
        assertEquals("control", 0, origins().first())
        val frames = FakeFrames(thirtyFps, timesFail = IOException())
        read { frames }
        assertSix()
        assertEquals(List(6) { null }, origins())
        assertEquals(1, frames.closed)
    }

    @Test
    fun endsEarly_slowWayGoesOn() = runTest {
        read { FakeFrames(thirtyFps.take(6), listed = thirtyFps) }
        assertSix()
        assertEquals(listOf(0, 2, 5, null, null, null), origins())
    }

    @Test
    fun stuck_slowWayGoesOn() = runTest {
        val frames = FakeFrames(thirtyFps, beforeRead = {
            if (it < 6) null else VideoStep.NotYet.also { now += 1_000_000_000L }
        })
        read { frames }
        assertSix()
        assertEquals(listOf(0, 2, 5, null, null, null), origins())
        assertEquals(6_000_000_000L, now)
    }

    @Test
    fun bothFail_lastImageStays() = runTest {
        slowWay(frames = emptyList())
        read { FakeFrames(thirtyFps.take(6), listed = thirtyFps) }
        assertSix()
        assertEquals(listOf(0, 2, 5, 5, 5, 5), origins())
    }

    @Test
    fun turned_standsUpright() = runTest {
        // Black at the top left as stored: clockwise from there.
        for ((degrees, corner) in listOf(0 to 0, 90 to 1, 180 to 2, 270 to 3)) {
            read {
                FakeFrames(thirtyFps, degrees = degrees, picture = {
                    solid(Color.WHITE).apply { for (x in 0 until 18) for (y in 0 until 10) setPixel(x, y, Color.BLACK) }
                })
            }
            val image = images.first()
            assertEquals("$degrees", if (degrees % 180 == 0) 64 to 36 else 36 to 64, image.width to image.height)
            val right = image.width - 4
            val bottom = image.height - 4
            val dark = listOf(4 to 4, right to 4, right to bottom, 4 to bottom)
                .map { (x, y) -> Color.green(image.getPixel(x, y)) < 60 }
            assertEquals("$degrees", List(4) { it == corner }, dark)
        }
    }

    @Test
    fun large_longSide1280() = runTest {
        read {
            FakeFrames(thirtyFps, picture = { Bitmap.createBitmap(1920, 1080, Bitmap.Config.ARGB_8888) })
        }
        assertEquals(1280 to 720, images.first().width to images.first().height)
    }

    /** A time one microsecond short is still the frame asked for. */
    @Test
    fun roundedTimes_sameFrames() = runTest {
        read { FakeFrames(thirtyFps.map { (it - 1).coerceAtLeast(0) }, listed = thirtyFps) }
        assertEquals(listOf(0, 2, 5, 8, 10, 12), origins())
    }

    @Test
    fun onlyPlainVideos() {
        fun format(vararg values: Pair<String, Int>) = MediaFormat.createVideoFormat("video/avc", 64, 36)
            .apply { values.forEach { (key, value) -> setInteger(key, value) } }
        assertTrue(isPlain(format()))
        assertTrue(isPlain(format(MediaFormat.KEY_COLOR_STANDARD to MediaFormat.COLOR_STANDARD_BT709)))
        assertTrue(isPlain(format(MediaFormat.KEY_COLOR_STANDARD to 0)))
        assertFalse(isPlain(format(MediaFormat.KEY_COLOR_STANDARD to 7)))
        assertTrue(isPlain(format("sar-width" to 1, "sar-height" to 1)))
        assertFalse(isPlain(format(MediaFormat.KEY_COLOR_TRANSFER to MediaFormat.COLOR_TRANSFER_HLG)))
        assertFalse(isPlain(format(MediaFormat.KEY_COLOR_TRANSFER to MediaFormat.COLOR_TRANSFER_ST2084)))
        assertFalse(isPlain(format(MediaFormat.KEY_COLOR_STANDARD to MediaFormat.COLOR_STANDARD_BT2020)))
        assertFalse(isPlain(format("sar-width" to 4, "sar-height" to 3)))
    }

    @Test
    fun writeFails_isRethrown() = runTest {
        val frames = FakeFrames(thirtyFps)
        try {
            read(onImage = { if (it == 2) throw IOException("full") }) { frames }
            fail("not thrown")
        } catch (e: IOException) {
            assertEquals("full", e.message)
        }
        assertEquals(3, told.size)
        assertEquals(1, frames.closed)
    }

    @Test
    fun firstFrameFarTooLate_slowWay() = runTest {
        read { FakeFrames(thirtyFps) }
        assertEquals("control", 0, origins().first())
        val frames = FakeFrames(listOf(11_000_000L), listed = thirtyFps)
        read { frames }
        assertSix()
        assertEquals(List(6) { null }, origins())
        assertTrue(frames.taken.isEmpty())
    }

    @Test
    fun slowWriting_isNotStuck() = runTest {
        var waited = false
        val frames = FakeFrames(thirtyFps, beforeRead = {
            if (it == 6 && !waited) VideoStep.NotYet.also { waited = true } else null
        })
        read(onImage = { now += 6_000_000_000L }) { frames }
        assertEquals(listOf(0, 2, 5, 8, 10, 12), origins())
        assertTrue(waited)
    }

    @Test
    fun cancelled_closes_slowWayDoesNotStart() = runTest {
        val frames = FakeFrames(thirtyFps)
        val job = launch {
            read(onImage = { if (it == 1) currentCoroutineContext().cancel(CancellationException("left")) }) { frames }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(2, told.size)
        assertEquals(1, frames.closed)
        assertNotTakenForFailure()
    }

    @Test
    fun cancelled_whileNothingComes() = runTest {
        lateinit var stop: () -> Unit
        var reads = 0
        val frames = FakeFrames(thirtyFps, beforeRead = {
            if (++reads == 3) stop()
            VideoStep.NotYet
        })
        val job = launch {
            val context = currentCoroutineContext()
            stop = { context.cancel(CancellationException("left")) }
            read { frames }
        }
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(3, reads)
        assertTrue(told.isEmpty())
        assertEquals(1, frames.closed)
        assertNotTakenForFailure()
    }

    private companion object {
        const val AUTHORITY = "reference.video.test"
        val thirtyFps = List(15) { it * 1_000_000L / 30 }

        fun shade(frame: Int) = 10 + frame * 15

        fun solid(argb: Int): Bitmap = Bitmap.createBitmap(64, 36, Bitmap.Config.ARGB_8888).apply { eraseColor(argb) }
    }
}
