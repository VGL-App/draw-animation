package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** Which frames the onion skin shows, and how it is tinted (plan T-029, section 4; spec editor, KB-8). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class OnionSkinTest {
    private val on = OnionSkinSettings(enabled = true, framesBefore = 2, framesAfter = 1)

    @Test
    fun frames_middle_beforeAndAfter() {
        assertEquals(OnionFrames(before = listOf(4, 3), after = listOf(6)), onionFrames(on, index = 5, count = 10))
    }

    @Test
    fun frames_atStart_noLoop_dropsOutside() {
        assertEquals(OnionFrames(before = emptyList(), after = listOf(1)), onionFrames(on, index = 0, count = 10))
    }

    @Test
    fun frames_atEnd_noLoop() {
        assertEquals(OnionFrames(before = listOf(8, 7), after = emptyList()), onionFrames(on, index = 9, count = 10))
    }

    @Test
    fun frames_atStart_loop_lastIsBefore() {
        val loop = on.copy(loop = true)
        assertEquals(OnionFrames(before = listOf(9, 8), after = listOf(1)), onionFrames(loop, index = 0, count = 10))
    }

    @Test
    fun frames_atEnd_loop_firstIsAfter() {
        val loop = on.copy(loop = true)
        assertEquals(OnionFrames(before = listOf(8, 7), after = listOf(0)), onionFrames(loop, index = 9, count = 10))
    }

    @Test
    fun frames_loop_fewFrames_noCurrentNoDuplicate() {
        val many = on.copy(framesBefore = 5, framesAfter = 5, loop = true)
        assertEquals(OnionFrames(before = listOf(0, 2), after = emptyList()), onionFrames(many, index = 1, count = 3))
    }

    @Test
    fun frames_offOrSingleFrame_empty() {
        assertEquals(OnionFrames.NONE, onionFrames(on.copy(enabled = false), index = 5, count = 10))
        // Control: the same numbers, on, give frames.
        assertTrue(!onionFrames(on, index = 5, count = 10).isEmpty)
        assertEquals(OnionFrames.NONE, onionFrames(on.copy(loop = true), index = 0, count = 1))
        assertEquals(listOf<Int>(), onionFrames(on.copy(framesBefore = 0), index = 5, count = 10).before)
        assertEquals(listOf(6), onionFrames(on.copy(framesBefore = 0), index = 5, count = 10).after)
    }

    @Test
    fun draw_tintsWithColorAndOpacity() {
        val red = 0xFFFF5A5F.toInt()
        val blue = 0xFF3D8BFF.toInt()
        val onlyBefore = OnionImages(before = mask(), after = null)
        val full = white()
        onlyBefore.draw(Canvas(full), beforeArgb = red, afterArgb = blue, opacityPercent = 100)
        assertNear("before at 100 %", red, full.getPixel(2, 2), tolerance = 2)
        assertEquals("outside the drawing", Color.WHITE, full.getPixel(8, 8))

        val faint = white()
        onlyBefore.draw(Canvas(faint), beforeArgb = red, afterArgb = blue, opacityPercent = 45)
        assertNear("before at 45 %", over(red, 0.45f), faint.getPixel(2, 2), tolerance = 3)

        val onlyAfter = OnionImages(before = null, after = mask())
        val after = white()
        onlyAfter.draw(Canvas(after), beforeArgb = red, afterArgb = blue, opacityPercent = 45)
        assertNear("after at 45 %", over(blue, 0.45f), after.getPixel(2, 2), tolerance = 3)
        assertEquals(Color.WHITE, after.getPixel(8, 8))
    }

    /**
     * 10 x 10 alpha only, as the repository makes them (review of plan T-029, "nên sửa" 1): transparent but for an
     * opaque pixel at (2, 2).
     */
    private fun mask(): Bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ALPHA_8).also {
        Canvas(it).drawRect(2f, 2f, 3f, 3f, android.graphics.Paint().apply { color = Color.BLACK })
    }

    private fun white(): Bitmap = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(Color.WHITE)
    }

    /** [argb] at [alpha] over white: each channel 255 + (c - 255) * alpha. */
    private fun over(argb: Int, alpha: Float): Int = Color.rgb(
        (255 + (Color.red(argb) - 255) * alpha).toInt(),
        (255 + (Color.green(argb) - 255) * alpha).toInt(),
        (255 + (Color.blue(argb) - 255) * alpha).toInt(),
    )

    private fun assertNear(message: String, expected: Int, actual: Int, tolerance: Int) {
        val close = abs(Color.red(expected) - Color.red(actual)) <= tolerance &&
            abs(Color.green(expected) - Color.green(actual)) <= tolerance &&
            abs(Color.blue(expected) - Color.blue(actual)) <= tolerance
        assertTrue("%s: expected #%08X, was #%08X".format(message, expected, actual), close)
    }
}
