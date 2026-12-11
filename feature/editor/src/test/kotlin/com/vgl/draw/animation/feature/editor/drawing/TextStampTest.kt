package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Texts drawn with the font files of the app (plan T-025, section 4; spec editor, KB-5): "BOING!" on an image of
 * 800 x 400 pixels. NATIVE graphics: the fonts are read from the resources and drawn into a real bitmap.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TextStampTest {
    private val rasterizer = AndroidTextRasterizer(ApplicationProvider.getApplicationContext())
    private val center = PointF(400f, 200f)

    private fun spec(font: TextFont, size: Float = 165f) = TextSpec("BOING!", font, size, INK)

    /** The image after [spec] was drawn; [box] its bounds. */
    private fun drawn(spec: TextSpec): Bitmap = Bitmap.createBitmap(800, 400, Bitmap.Config.ARGB_8888).also {
        rasterizer.draw(Canvas(it), spec, center)
    }

    private fun inked(image: Bitmap, inside: Rect?, wantInside: Boolean): Int {
        var count = 0
        for (y in 0 until image.height) {
            for (x in 0 until image.width) {
                val isInside = inside == null || inside.contains(x, y)
                if (isInside == wantInside && Color.alpha(image.getPixel(x, y)) > 0) count++
            }
        }
        return count
    }

    @Test
    fun draw_marksPixelsInsideBoundsOnly_everyFont() {
        TextFont.entries.forEach { font ->
            val spec = spec(font)
            val image = drawn(spec)
            val box = rasterizer.bounds(spec, center)
            assertTrue("$font: ink inside its box", inked(image, box, wantInside = true) > 1_000)
            assertEquals("$font: no ink outside its box", 0, inked(image, box, wantInside = false))
            assertTrue("$font: the box is centered", kotlin.math.abs(box.centerX() - 400) <= 2)
        }
    }

    @Test
    fun fonts_drawDifferently_fromFileNotDefault() {
        val counts = TextFont.entries.associateWith { inked(drawn(spec(it)), null, wantInside = true) }
        assertNotEquals(counts[TextFont.SPACE_GROTESK], counts[TextFont.MARKER])
        assertNotEquals(counts[TextFont.SPACE_GROTESK], counts[TextFont.INTER])
        assertNotEquals(counts[TextFont.INTER], counts[TextFont.MARKER])
    }

    /**
     * Marker lacks most Vietnamese letters with marks (ế, ệ, ơ, ư, đ and more): each still gets ink, from the system's
     * fallback font, never a blank (plan T-025, question 1).
     */
    @Test
    fun marker_vietnameseLetters_eachInked() {
        for (letter in "Tiếng Việt ơi, đường".filter { !it.isWhitespace() && it != ',' }) {
            val ink = inked(drawn(TextSpec(letter.toString(), TextFont.MARKER, 165f, INK)), null, wantInside = true)
            assertTrue("\"$letter\" has ink: $ink", ink > 200)
        }
    }

    @Test
    fun size_doubled_widerBox() {
        val small = rasterizer.bounds(spec(TextFont.SPACE_GROTESK, 80f), center)
        val large = rasterizer.bounds(spec(TextFont.SPACE_GROTESK, 160f), center)
        assertTrue("${small.width()} then ${large.width()}", large.width() > small.width() * 1.8)
    }

    @Test
    fun twoLines_tallerThanOne() {
        val one = rasterizer.bounds(spec(TextFont.INTER, 80f), center)
        val two = rasterizer.bounds(TextSpec("BOING!\nBOING!", TextFont.INTER, 80f, INK), center)
        assertTrue("${one.height()} then ${two.height()}", two.height() > one.height() * 1.5)
    }

    private companion object {
        val INK = 0xFF1A1C22.toInt()
    }
}
