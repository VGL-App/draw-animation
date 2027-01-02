package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Rect
import android.media.MediaFormat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.feature.editor.data.YuvImage
import com.vgl.draw.animation.feature.editor.data.YuvPlane
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Decoded frames as RGB (plan T-069, section 4). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class YuvImageTest {
    /** A frame of [width] x [height] with the colour [argb] gives each pixel, laid out as asked. */
    private fun frame(
        width: Int,
        height: Int,
        bt709: Boolean = true,
        full: Boolean = false,
        standard: Int? = if (bt709) MediaFormat.COLOR_STANDARD_BT709 else MediaFormat.COLOR_STANDARD_BT601_PAL,
        pixelStride: Int = 1,
        padding: Int = 0,
        crop: Rect = Rect(0, 0, width, height),
        argb: (x: Int, y: Int) -> Int,
    ): YuvImage {
        val kr = if (bt709) 0.2126 else 0.299
        val kb = if (bt709) 0.0722 else 0.114
        fun light(c: Int) = kr * Color.red(c) + (1 - kr - kb) * Color.green(c) + kb * Color.blue(c)
        fun color(part: Int, c: Int, k: Double) =
            (part - light(c)) / (2 * (1 - k)) * (if (full) 1.0 else 224 / 255.0) + 128
        fun plane(w: Int, h: Int, pixel: Int, value: (Int, Int) -> Double): YuvPlane {
            val rowStride = w * pixel + padding
            // The last row ends with its last pixel.
            val bytes = ByteBuffer.allocateDirect(rowStride * (h - 1) + (w - 1) * pixel + 1)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    bytes.put(y * rowStride + x * pixel, value(x, y).roundToInt().coerceIn(0, 255).toByte())
                }
            }
            return YuvPlane(bytes, rowStride, pixel)
        }
        return YuvImage(
            plane(width, height, 1) { x, y -> light(argb(x, y)).let { if (full) it else it * 219 / 255 + 16 } },
            plane(width / 2, height / 2, pixelStride) { x, y ->
                argb(x * 2, y * 2).let { color(Color.blue(it), it, kb) }
            },
            plane(width / 2, height / 2, pixelStride) { x, y ->
                argb(x * 2, y * 2).let { color(Color.red(it), it, kr) }
            },
            crop,
            standard,
            full,
        )
    }

    private fun far(expected: Int, actual: Int) = listOf<(Int) -> Int>(Color::red, Color::green, Color::blue)
        .maxOf { abs(it(expected) - it(actual)) }

    private fun assertColor(what: String, expected: Int, actual: Int) =
        assertTrue("$what: ${Integer.toHexString(actual)}", far(expected, actual) <= 4)

    private fun Bitmap.middle() = getPixel(width / 2, height / 2)

    @Test
    fun colors_ofBothStandards() {
        for (color in listOf(Color.RED, Color.GREEN, Color.BLUE, Color.WHITE, Color.BLACK)) {
            for (bt709 in listOf(true, false)) {
                for (full in listOf(true, false)) {
                    val image = frame(32, 16, bt709, full) { _, _ -> color }.toBitmap(1280)
                    assertColor("${Integer.toHexString(color)} bt709=$bt709 full=$full", color, image.middle())
                }
            }
        }
    }

    /** The system says 0, or nothing, for a file without a standard. */
    @Test
    fun noStandardGiven_bySize() {
        for (standard in listOf(null, 0)) {
            val hd = frame(1280, 720, bt709 = true, standard = standard) { _, _ -> Color.GREEN }
            assertColor("720 $standard", Color.GREEN, hd.toBitmap(1280).middle())
            val sd = frame(854, 480, bt709 = false, standard = standard) { _, _ -> Color.GREEN }
            assertColor("480 $standard", Color.GREEN, sd.toBitmap(1280).middle())
        }
    }

    @Test
    fun stridesAndCrop() {
        for (pixelStride in 1..2) {
            val image = frame(36, 20, pixelStride = pixelStride, padding = 7, crop = Rect(2, 2, 34, 18)) { x, y ->
                when {
                    x < 2 || y < 2 || x >= 34 || y >= 18 -> Color.BLACK
                    x < 18 -> if (y < 10) Color.RED else Color.GREEN
                    else -> if (y < 10) Color.BLUE else Color.WHITE
                }
            }.toBitmap(1280)
            assertEquals(32 to 16, image.width to image.height)
            assertColor("top left", Color.RED, image.getPixel(0, 0))
            assertColor("top right", Color.BLUE, image.getPixel(31, 0))
            assertColor("bottom left", Color.GREEN, image.getPixel(0, 15))
            assertColor("bottom right", Color.WHITE, image.getPixel(31, 15))
        }
    }

    /** Nothing cut off: the last rows are read, and end with their last pixel. */
    @Test
    fun lastRow_shorterThanTheOthers() {
        val image = frame(32, 16, pixelStride = 2, padding = 5) { _, y -> if (y < 8) Color.RED else Color.BLUE }
            .toBitmap(1280)
        assertEquals(32 to 16, image.width to image.height)
        assertColor("first", Color.RED, image.getPixel(0, 0))
        assertColor("last", Color.BLUE, image.getPixel(31, 15))
    }

    /** Lines one pixel wide become grey, not black or white, when three pixels become one. */
    @Test
    fun large_broughtDown() {
        val large = frame(3840, 2160) { x, y -> if ((x + y) % 2 == 0) Color.WHITE else Color.BLACK }.toBitmap(1280)
        assertEquals(1280 to 720, large.width to large.height)
        val grays = (0 until 20).map { Color.green(large.getPixel(600 + it, 300 + it / 2)) }
        assertTrue("$grays", grays.max() - grays.min() <= 30)
        assertTrue("$grays", grays.all { it in 100..155 })

        val kept = frame(1920, 1080) { _, _ -> Color.RED }.toBitmap(1280)
        assertEquals(1920 to 1080, kept.width to kept.height)
    }
}
