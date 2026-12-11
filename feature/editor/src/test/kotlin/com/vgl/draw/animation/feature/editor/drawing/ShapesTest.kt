package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PointF
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The shapes and their step (plan T-025, section 4; spec editor, KB-5): a frame of 200 x 200 pixels with one layer,
 * a line 4 pixels wide. NATIVE graphics: the shapes are drawn into real bitmaps.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ShapesTest {
    private val frameId = FrameId("00000000-0000-0000-0001-000000000001")
    private val layer = LayerId("00000000-0000-0000-0002-000000000001")

    private fun frame(bitmap: Bitmap? = null) = FrameContent(
        frameId = frameId,
        width = SIZE,
        height = SIZE,
        background = FrameBackground.Solid(Color.WHITE),
        layers = listOf(LayerCell(layer, visible = true, bitmap)),
    )

    private fun spec(kind: ShapeKind, filled: Boolean = false) = ShapeSpec(kind, 4f, INK, filled)

    private fun drag(ax: Float, ay: Float, bx: Float, by: Float) = ShapeDrag(PointF(ax, ay), PointF(bx, by))

    /** Draws [spec] for [drag] on an empty frame, through the step; the image of the layer. */
    private fun draw(spec: ShapeSpec, drag: ShapeDrag): Bitmap {
        val frame = frame()
        val box = shapeBounds(spec, drag, SIZE, SIZE)
        assertNotNull(frame.commitPatch(layer, box, "shape") { it.drawShape(spec, drag) })
        return checkNotNull(frame.layers.single().bitmap)
    }

    private fun alpha(image: Bitmap, x: Int, y: Int) = Color.alpha(image.getPixel(x, y))

    /** Pixels with any ink, outside [box]. */
    private fun inkOutside(image: Bitmap, box: Rect): Int {
        var count = 0
        for (y in 0 until image.height) {
            for (x in 0 until image.width) if (!box.contains(x, y) && alpha(image, x, y) > 0) count++
        }
        return count
    }

    @Test
    fun rectangle_dragDrawsOutline_insideEmpty() {
        val image = draw(spec(ShapeKind.RECTANGLE), drag(50f, 60f, 150f, 140f))
        assertEquals("top edge", 255, alpha(image, 100, 60))
        assertEquals("left edge", 255, alpha(image, 50, 100))
        assertEquals("inside stays empty", 0, alpha(image, 100, 100))
        assertEquals("nothing past half the line", 0, inkOutside(image, Rect(47, 57, 154, 144)))
    }

    @Test
    fun filledRectangle_insideHasColor() {
        val image = draw(spec(ShapeKind.RECTANGLE, filled = true), drag(50f, 60f, 150f, 140f))
        assertEquals(INK, image.getPixel(100, 100))
        assertEquals("still nothing outside", 0, inkOutside(image, Rect(47, 57, 154, 144)))
    }

    @Test
    fun ellipse_insideEmpty_cornersEmpty() {
        val image = draw(spec(ShapeKind.ELLIPSE), drag(40f, 40f, 160f, 160f))
        assertEquals("on the curve, top", 255, alpha(image, 100, 40))
        assertEquals("inside", 0, alpha(image, 100, 100))
        assertEquals("corner of the box: not on an ellipse", 0, alpha(image, 42, 42))
        val filled = draw(spec(ShapeKind.ELLIPSE, filled = true), drag(40f, 40f, 160f, 160f))
        assertEquals("filled: inside has the color", INK, filled.getPixel(100, 100))
        assertEquals("filled: the corner stays empty", 0, alpha(filled, 42, 42))
    }

    @Test
    fun line_pixelsOnSegmentOnly_fillIgnored() {
        val image = draw(spec(ShapeKind.LINE, filled = true), drag(20f, 100f, 180f, 100f))
        assertEquals(255, alpha(image, 100, 100))
        assertEquals("a line has no inside", 0, inkOutside(image, Rect(17, 97, 184, 104)))
    }

    @Test
    fun arrow_hasHeadAtEnd() {
        val image = draw(spec(ShapeKind.ARROW), drag(20f, 100f, 160f, 100f))
        // Wings at 30 degrees back from the tip, 16 px long (4 widths of a 4 px line): 8 px across at 14 px back.
        assertTrue("upper wing", alpha(image, 146, 93) > 0)
        assertTrue("lower wing", alpha(image, 146, 107) > 0)
        assertEquals("no wing at the start", 0, alpha(image, 34, 93))
        val line = draw(spec(ShapeKind.LINE), drag(20f, 100f, 160f, 100f))
        assertEquals("control: a line has no wing", 0, alpha(line, 146, 93))
    }

    @Test
    fun shortDrag_tooShort_longDragNot() {
        assertTrue(drag(50f, 50f, 51f, 51.5f).tooShort)
        assertTrue("control", !drag(50f, 50f, 53f, 50f).tooShort)
    }

    @Test
    fun bounds_besideCanvas_empty() {
        val box = shapeBounds(spec(ShapeKind.RECTANGLE), drag(300f, 300f, 400f, 400f), SIZE, SIZE)
        assertTrue(box.isEmpty)
        assertNull(
            frame().commitPatch(layer, box, "shape") {
                it.drawShape(spec(ShapeKind.RECTANGLE), drag(0f, 0f, 1f, 1f))
            },
        )
        // Control: the same shape on the canvas has a box, out to half the line and the margin, cut to the canvas.
        assertEquals(
            Rect(48, 48, 152, 152),
            shapeBounds(spec(ShapeKind.RECTANGLE), drag(52f, 52f, 148f, 148f), SIZE, SIZE),
        )
        assertEquals(
            Rect(146, 146, 200, 200),
            shapeBounds(spec(ShapeKind.RECTANGLE), drag(150f, 150f, 300f, 300f), SIZE, SIZE),
        )
    }

    @Test
    fun patchStep_undoRedo_samePixels_emptyCellBackToNone() {
        val earlier = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888).apply { setPixel(100, 100, INK) }
        val frame = frame(earlier)
        val before = earlier.copy(Bitmap.Config.ARGB_8888, false)
        val spec = spec(ShapeKind.RECTANGLE, filled = true)
        val drag = drag(50f, 60f, 150f, 140f)
        val step = checkNotNull(
            frame.commitPatch(layer, shapeBounds(spec, drag, SIZE, SIZE), "shape") { it.drawShape(spec, drag) },
        )
        val after = checkNotNull(frame.layers.single().bitmap).copy(Bitmap.Config.ARGB_8888, false)
        assertTrue("control: the shape changed the cell", !after.sameAs(before))
        assertTrue(step.undo(frame))
        assertTrue("undo: the pixels before", checkNotNull(frame.layers.single().bitmap).sameAs(before))
        assertTrue(step.redo(frame))
        assertTrue("redo: the pixels after", checkNotNull(frame.layers.single().bitmap).sameAs(after))

        val empty = frame()
        val first = checkNotNull(
            empty.commitPatch(layer, shapeBounds(spec, drag, SIZE, SIZE), "shape") { it.drawShape(spec, drag) },
        )
        assertTrue(first.undo(empty))
        assertNull("a cell that had no image has none again", empty.layers.single().bitmap)
    }

    private companion object {
        const val SIZE = 200
        val INK = 0xFF1E1E24.toInt()
    }
}
