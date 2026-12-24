package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Strokes and the frame in memory (plan T-019, section 4): a frame of 200 x 400 pixels with two layers over a white
 * background, and a pencil 8 pixels wide. NATIVE graphics: the strokes are drawn into real bitmaps.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrameContentTest {
    private val bottom = LayerId("00000000-0000-0000-0002-000000000001")
    private val top = LayerId("00000000-0000-0000-0002-000000000002")
    private val brush = BrushSpec(BrushKind.PENCIL, sizePx = 8f, argb = INK, opacityPercent = 100)

    private fun frame(bottomBitmap: Bitmap? = null, topBitmap: Bitmap? = null, topVisible: Boolean = true) =
        FrameContent(
            frameId = FrameId("00000000-0000-0000-0001-000000000001"),
            width = WIDTH,
            height = HEIGHT,
            background = FrameBackground.Solid(Color.WHITE),
            layers = listOf(LayerCell(bottom, visible = true, bottomBitmap), LayerCell(top, topVisible, topBitmap)),
        )

    private fun filled(color: Int): Bitmap =
        Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** A horizontal line at y = 100, from x = 20 to x = 180. */
    private fun line() = Stroke(brush, listOf(point(20f, 100f), point(100f, 100f), point(180f, 100f)))

    /** The frame drawn into an image of [width] x [height], transparent where nothing is drawn. */
    private fun drawn(
        frame: FrameContent,
        activeLayer: LayerId,
        live: Stroke?,
        width: Int = WIDTH,
        height: Int = HEIGHT,
    ): Bitmap {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        frame.draw(Canvas(image), activeLayer, live)
        return image
    }

    private fun assertPixel(message: String, expected: Int, image: Bitmap, x: Int, y: Int) {
        assertEquals("$message at ($x, $y)", Integer.toHexString(expected), Integer.toHexString(image.getPixel(x, y)))
    }

    @Test
    fun commit_onlyActiveLayer() {
        val frame = frame()
        assertTrue(frame.commit(top, line()))

        val (bottomCell, topCell) = frame.layers
        assertNull(bottomCell.bitmap)
        assertFalse(bottomCell.edited)
        assertTrue(topCell.edited)
        val image = topCell.bitmap
        assertNotNull(image)
        image!!
        assertEquals(WIDTH, image.width)
        assertEquals(HEIGHT, image.height)
        // On the line, inside its width, and in its round end.
        assertPixel("middle of the line", INK, image, 100, 100)
        assertPixel("inside the width", INK, image, 100, 102)
        assertPixel("round end", INK, image, 18, 100)
        // Beside the width, and past the round end.
        assertPixel("beside the line", Color.TRANSPARENT, image, 100, 106)
        assertPixel("past the end", Color.TRANSPARENT, image, 14, 100)

        // A layer the frame does not have changes nothing.
        assertFalse(frame.commit(LayerId("00000000-0000-0000-0002-000000000009"), line()))
        assertNull(bottomCell.bitmap)
    }

    @Test
    fun commit_besideCanvas_nothing() {
        val frame = frame()
        val beside = listOf(point(-30f, 100f), point(-5f, 300f))
        // 5 pixels left of the edge with a brush reaching 4 pixels: nothing of the stroke is on the canvas.
        assertFalse(Stroke(brush, beside).touches(WIDTH, HEIGHT))
        assertFalse(frame.commit(top, Stroke(brush, beside)))
        assertNull(frame.layers[1].bitmap)
        assertFalse(frame.layers[1].edited)

        // One more point inside: the stroke is drawn.
        val entering = Stroke(brush, beside + point(40f, 300f))
        assertTrue(entering.touches(WIDTH, HEIGHT))
        assertTrue(frame.commit(top, entering))
        assertNotNull(frame.layers[1].bitmap)
        assertTrue(frame.layers[1].edited)
    }

    @Test
    fun draw_liveStrokeBetweenLayers() {
        val frame = frame(bottomBitmap = filled(Color.RED), topBitmap = filled(Color.GREEN))
        // Control: without a stroke the top layer covers everything.
        assertPixel("no stroke", Color.GREEN, drawn(frame, top, live = null), 100, 100)

        // The stroke under the finger lies over the layer it is drawn into, and under the layers above that one.
        assertPixel("stroke on the top layer", INK, drawn(frame, top, line()), 100, 100)
        assertPixel("stroke on the bottom layer", Color.GREEN, drawn(frame, bottom, line()), 100, 100)

        val topHidden = frame(bottomBitmap = filled(Color.RED), topBitmap = filled(Color.GREEN), topVisible = false)
        assertPixel("hidden top layer", Color.RED, drawn(topHidden, bottom, live = null), 100, 100)
        assertPixel("stroke under a hidden layer", INK, drawn(topHidden, bottom, line()), 100, 100)
        assertPixel("stroke on a hidden layer", Color.RED, drawn(topHidden, top, line()), 100, 100)
    }

    @Test
    fun draw_backgroundStaysInside() {
        val image = drawn(frame(), top, live = null, width = 300, height = 500)
        assertPixel("inside the frame", Color.WHITE, image, 199, 399)
        assertPixel("right of the frame", Color.TRANSPARENT, image, 201, 399)
        assertPixel("below the frame", Color.TRANSPARENT, image, 199, 401)
    }

    @Test
    fun dot_opacity() {
        val frame = frame()
        // A tap gives a few points at the same place.
        assertTrue(frame.commit(top, Stroke(brush, listOf(point(50f, 50f), point(50f, 50f)))))
        val image = frame.layers[1].bitmap!!
        assertPixel("the dot", INK, image, 50, 50)
        assertPixel("beside the dot", Color.TRANSPARENT, image, 50, 58)

        val half = frame()
        assertTrue(half.commit(top, Stroke(brush.copy(opacityPercent = 50), listOf(point(50f, 50f)))))
        assertEquals(127, Color.alpha(half.layers[1].bitmap!!.getPixel(50, 50)))
    }

    @Test
    fun liveAndCommitted_samePixels() {
        // A bent stroke of 60 points: a quarter of a circle of radius 120 around (30, 250).
        val bent = Stroke(
            brush,
            (0 until 60).map {
                val angle = Math.toRadians(it * 1.5)
                point(30f + 120f * cos(angle).toFloat(), 250f - 120f * sin(angle).toFloat())
            },
        )
        val empty = drawn(frame(), top, live = null)
        val live = drawn(frame(), top, live = bent)
        // Control: the stroke shows.
        assertFalse("the stroke under the finger changes the image", live.sameAs(empty))

        val done = frame()
        assertTrue(done.commit(top, bent))
        val committed = drawn(done, top, live = null)
        var worst = 0
        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                worst = maxOf(worst, abs(Color.red(live.getPixel(x, y)) - Color.red(committed.getPixel(x, y))))
            }
        }
        assertTrue("red differs by $worst", worst <= 2)
    }

    @Test
    fun takeEdited_copiesAndClears() {
        val frame = frame()
        // Control: nothing drawn, nothing to take.
        assertTrue(frame.takeEdited().isEmpty())

        // Stroke A.
        assertTrue(frame.commit(top, line()))
        val first = frame.takeEdited()
        assertEquals(setOf(top), first.keys)
        val copy = first.getValue(top)
        assertFalse(copy.isMutable)
        assertFalse(frame.layers[1].edited)
        assertPixel("A in the copy", INK, copy, 100, 100)

        // Stroke B, a vertical line at x = 50, goes into the cell and not into the copy already taken.
        assertTrue(frame.commit(top, Stroke(brush, listOf(point(50f, 200f), point(50f, 300f)))))
        assertTrue(frame.layers[1].edited)
        assertPixel("B in the cell", INK, frame.layers[1].bitmap!!, 50, 250)
        assertPixel("B not in the copy", Color.TRANSPARENT, copy, 50, 250)

        // The next copy has both strokes; after it nothing is left to take.
        val second = frame.takeEdited()
        assertEquals(setOf(top), second.keys)
        assertPixel("A in the second copy", INK, second.getValue(top), 100, 100)
        assertPixel("B in the second copy", INK, second.getValue(top), 50, 250)
        assertFalse(frame.layers[1].edited)
        assertTrue(frame.takeEdited().isEmpty())
    }

    /**
     * The onion skin (plan T-029) goes over the background and under every layer, on every way the frame is drawn:
     * plain, with an eraser under the finger, erasing every layer, and with a selection dragged.
     */
    @Test
    fun draw_underlay_betweenBackgroundAndLayers() {
        val green = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawRect(0f, 0f, 10f, 10f, android.graphics.Paint().apply { color = Color.GREEN })
        }
        val frame = frame(bottomBitmap = green)
        val redUnder: (Canvas) -> Unit = { it.drawColor(Color.RED) }
        val eraser = Stroke(EditorBrushDefaults.eraser(8f), listOf(point(150f, 350f), point(160f, 350f)))
        val ways = listOf<Pair<String, (Canvas) -> Unit>>(
            "plain" to { frame.draw(it, top, live = null, underlay = redUnder) },
            "eraser" to { frame.draw(it, top, live = eraser, underlay = redUnder) },
            "erase all" to { frame.draw(it, top, live = eraser, eraseAll = true, underlay = redUnder) },
            "selection" to { frame.draw(it, bottom, live = null, activeOverlay = {}, underlay = redUnder) },
        )
        for ((name, draw) in ways) {
            val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
            draw(Canvas(image))
            assertPixel("$name: the layer over the onion skin", Color.GREEN, image, 5, 5)
            assertPixel("$name: the onion skin over the background", Color.RED, image, 100, 200)
            // Under the eraser too: an eraser clears the layers, never the onion skin.
            assertPixel("$name: the onion skin under the eraser", Color.RED, image, 155, 350)
        }
        // Control: no onion skin, the background shows there.
        assertPixel("without", Color.WHITE, drawn(frame, top, live = null), 100, 200)
    }

    /** Through a camera go the layers and what is under them, not a plain background (plan T-037). */
    @Test
    fun draw_camera_movesLayersAndUnderlay() {
        fun corner(argb: Int, left: Float) = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawRect(left, 0f, left + 10f, 10f, android.graphics.Paint().apply { color = argb })
        }
        val frame = frame(bottomBitmap = corner(Color.GREEN, 0f))
        val under = corner(Color.RED, 20f)
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        frame.draw(
            Canvas(image),
            top,
            live = null,
            underlay = { it.drawBitmap(under, 0f, 0f, null) },
            camera = CameraKey(panX = 0.5f, panY = 0f, zoom = 1f, rotationDegrees = 0f),
        )
        assertPixel("the layer moved", Color.GREEN, image, WIDTH / 2 + 5, 5)
        assertPixel("the underlay with it", Color.RED, image, WIDTH / 2 + 25, 5)
        assertPixel("the background everywhere", Color.WHITE, image, 5, 5)
    }

    @Test
    fun takeEdited_copyFails_keepsMark() {
        val frame = frame()
        assertTrue(frame.commit(top, line()))

        // No memory for the copy: the cell is left out and stays marked.
        assertTrue(frame.takeEdited(copy = { null }).isEmpty())
        assertTrue(frame.layers[1].edited)

        // Control: the next time, with memory, the cell is taken and its mark cleared.
        val taken = frame.takeEdited()
        assertEquals(setOf(top), taken.keys)
        assertPixel("the stroke in the copy", INK, taken.getValue(top), 100, 100)
        assertFalse(frame.layers[1].edited)
    }

    private companion object {
        const val WIDTH = 200
        const val HEIGHT = 400

        /** Opaque, and its red channel is far from the white under it. */
        const val INK = 0xFF2F6FE0.toInt()
    }
}
