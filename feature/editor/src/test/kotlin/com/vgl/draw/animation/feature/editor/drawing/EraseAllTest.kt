package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The eraser of the "Eraser" sheet and the eyedropper on the frame (plan T-060, section 4; spec editor, KB-2,
 * criteria 8 and 10): softness, "Erase on all layers" and the color seen at a point. A frame of 200 x 400 pixels over
 * white; NATIVE graphics.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EraseAllTest {
    private val frameId = FrameId("00000000-0000-0000-0001-000000000001")
    private val bottom = LayerId("00000000-0000-0000-0002-000000000001")
    private val hidden = LayerId("00000000-0000-0000-0002-000000000002")
    private val top = LayerId("00000000-0000-0000-0002-000000000003")
    private val pencil = BrushSpec(BrushKind.PENCIL, 8f, INK, opacityPercent = 100)
    private val eraser = EditorBrushDefaults.eraser()

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** Bottom, a hidden layer, top; each holds ink along x = 60, as a frame just read. */
    private fun inked(): FrameContent {
        val frame = FrameContent(
            frameId = frameId,
            width = WIDTH,
            height = HEIGHT,
            background = FrameBackground.Solid(Color.WHITE),
            layers = listOf(
                LayerCell(bottom, visible = true, null),
                LayerCell(hidden, visible = false, null),
                LayerCell(top, visible = true, null),
            ),
        )
        val line = Stroke(pencil, listOf(point(60f, 20f), point(60f, 380f)))
        for (cell in frame.layers) assertTrue(frame.commit(cell.layerId, line))
        frame.layers.forEach { it.edited = false }
        return frame
    }

    /** One layer wholly covered with ink. */
    private fun filled(): FrameContent {
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(INK) }
        return FrameContent(
            frameId,
            WIDTH,
            HEIGHT,
            FrameBackground.Solid(Color.WHITE),
            listOf(LayerCell(top, true, image)),
        )
    }

    /** From (20, 100) to (180, 100) through (100, 100). */
    private fun across(brush: BrushSpec) = Stroke(brush, listOf(point(20f, 100f), point(100f, 100f), point(180f, 100f)))

    private fun FrameContent.cell(id: LayerId): LayerCell = layers.first { it.layerId == id }

    private fun FrameContent.image(id: LayerId): Bitmap = checkNotNull(cell(id).bitmap)

    private fun copy(image: Bitmap): Bitmap = image.copy(Bitmap.Config.ARGB_8888, false)

    private fun hex(color: Int) = Integer.toHexString(color)

    @Test
    fun softness_reachesFartherAndAddsToBounds() {
        // Half of 24, plus twice the soft edge: 0.25 x 24 x softness, as the soft brush.
        assertEquals(12f, EditorBrushDefaults.eraser(24f, softnessPercent = 0).reachPx(), 0.01f)
        assertEquals(18f, EditorBrushDefaults.eraser(24f, softnessPercent = 50).reachPx(), 0.01f)
        assertEquals(24f, EditorBrushDefaults.eraser(24f, softnessPercent = 100).reachPx(), 0.01f)
        val dot = Stroke(EditorBrushDefaults.eraser(24f, softnessPercent = 100), listOf(point(100f, 100f)))
        assertEquals(android.graphics.Rect(74, 74, 126, 126), dot.bounds(WIDTH, HEIGHT))
    }

    @Test
    fun softness_softensEdge() {
        val soft = filled()
        assertNotNull(soft.commitStep(top, across(EditorBrushDefaults.eraser(24f, softnessPercent = 100))))
        val image = soft.image(top)
        assertEquals("middle of the eraser", 0, Color.alpha(image.getPixel(100, 100)))
        assertTrue(
            "soft edge: ${Color.alpha(image.getPixel(100, 114))}",
            Color.alpha(image.getPixel(100, 114)) in 1..254,
        )
        assertEquals("far from the eraser", 255, Color.alpha(image.getPixel(100, 140)))

        // Control: at 0 % the edge is hard, the same place keeps all its ink.
        val hard = filled()
        assertNotNull(hard.commitStep(top, across(EditorBrushDefaults.eraser(24f, softnessPercent = 0))))
        assertEquals(255, Color.alpha(hard.image(top).getPixel(100, 114)))
    }

    @Test
    fun softErase_undoRestoresExactly() {
        val frame = filled()
        val before = copy(frame.image(top))
        val stroke =
            Stroke(EditorBrushDefaults.eraser(100f, softnessPercent = 100), listOf(point(60f, 200f), point(140f, 200f)))
        val step = checkNotNull(frame.commitStep(top, stroke))
        val image = frame.image(top)
        assertEquals("erased", 0, Color.alpha(image.getPixel(100, 200)))
        // 6 px past the hard edge of 50: inside the soft edge, part of the ink left.
        val edge = Color.alpha(image.getPixel(100, 256))
        assertTrue("soft edge: $edge", edge in 1..254)
        val bounds = stroke.bounds(WIDTH, HEIGHT)
        var outside = 0
        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                if (!bounds.contains(x, y) && image.getPixel(x, y) != before.getPixel(x, y)) outside++
            }
        }
        assertEquals("pixels changed outside the bounds $bounds", 0, outside)
        assertTrue(step.undo(frame))
        assertTrue("undo gives every pixel back", before.sameAs(frame.image(top)))
    }

    @Test
    fun eraseAll_clearsEveryVisibleLayer_oneStep() {
        val frame = inked()
        val bottomBefore = copy(frame.image(bottom))
        val hiddenBefore = copy(frame.image(hidden))
        val topBefore = copy(frame.image(top))

        val step = checkNotNull(frame.commitEraseAll(across(eraser)))
        assertEquals(listOf(bottom, top), step.steps.map { it.layerId })
        assertEquals("bottom erased", "0", hex(frame.image(bottom).getPixel(60, 100)))
        assertEquals("top erased", "0", hex(frame.image(top).getPixel(60, 100)))
        assertEquals("beside the eraser", hex(INK), hex(frame.image(top).getPixel(60, 200)))
        assertTrue("the hidden layer is as it was", hiddenBefore.sameAs(frame.image(hidden)))
        assertFalse(frame.cell(hidden).edited)
        assertTrue(frame.cell(bottom).edited && frame.cell(top).edited)

        assertTrue(step.undo(frame))
        assertTrue("undo: bottom back", bottomBefore.sameAs(frame.image(bottom)))
        assertTrue("undo: top back", topBefore.sameAs(frame.image(top)))
        assertTrue(step.redo(frame))
        assertEquals("redo erases both again", "0", hex(frame.image(bottom).getPixel(60, 100)))
        assertEquals("0", hex(frame.image(top).getPixel(60, 100)))
    }

    @Test
    fun eraseOne_control_bottomKept() {
        // Control of eraseAll_clearsEveryVisibleLayer_oneStep: the eraser of one layer leaves the others.
        val frame = inked()
        assertNotNull(frame.commitStep(top, across(eraser)))
        assertEquals(hex(INK), hex(frame.image(bottom).getPixel(60, 100)))
    }

    @Test
    fun eraseAll_nothingToErase_null() {
        val frame = FrameContent(
            frameId,
            WIDTH,
            HEIGHT,
            FrameBackground.Solid(Color.WHITE),
            listOf(LayerCell(bottom, true, null), LayerCell(top, true, null)),
        )
        assertNull(frame.commitEraseAll(across(eraser)))
        assertTrue("no image made", frame.layers.all { it.bitmap == null && !it.edited })
        // Control: ink on one layer is one step of that layer.
        assertTrue(frame.commit(top, across(pencil)))
        assertEquals(listOf(top), checkNotNull(frame.commitEraseAll(across(eraser))).steps.map { it.layerId })
    }

    @Test
    fun liveEraseAll_showsBackground() {
        val frame = inked()
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        frame.draw(Canvas(image), top, live = across(eraser), eraseAll = true)
        assertEquals("both layers erased, the background shows", hex(Color.WHITE), hex(image.getPixel(60, 100)))
        assertEquals("ink beside the eraser", hex(INK), hex(image.getPixel(60, 200)))
        // Control: the eraser of one layer shows the ink of the layer below.
        val one = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        frame.draw(Canvas(one), top, live = across(eraser), eraseAll = false)
        assertEquals(hex(INK), hex(one.getPixel(60, 100)))
    }

    @Test
    fun colorAt_seesBackgroundAndVisibleLayers() {
        val frame = inked()
        assertEquals("ink", hex(INK), hex(checkNotNull(frame.colorAt(60, 200))))
        assertEquals("background", hex(Color.WHITE), hex(checkNotNull(frame.colorAt(10, 10))))
        // Red on the hidden layer does not show; red at half opacity on the top layer mixes with white, opaque.
        assertTrue(frame.commit(hidden, Stroke(pencil.copy(argb = RED, sizePx = 12f), listOf(point(150f, 300f)))))
        assertEquals("hidden red", hex(Color.WHITE), hex(checkNotNull(frame.colorAt(150, 300))))
        assertTrue(
            frame.commit(
                top,
                Stroke(pencil.copy(argb = RED, sizePx = 12f, opacityPercent = 50), listOf(point(150f, 350f))),
            ),
        )
        val mixed = checkNotNull(frame.colorAt(150, 350))
        assertEquals("opaque", 255, Color.alpha(mixed))
        assertTrue("between red and white: ${hex(mixed)}", Color.green(mixed) in 0x60..0xC0 && Color.red(mixed) > 0xF0)
        // Outside the canvas: nothing.
        assertNull(frame.colorAt(-1, 5))
        assertNull(frame.colorAt(WIDTH, 5))
        assertNull(frame.colorAt(5, HEIGHT))
    }

    private companion object {
        const val WIDTH = 200
        const val HEIGHT = 400
        const val INK = 0xFF2F6FE0.toInt()
        const val RED = 0xFFE5484D.toInt()
    }
}
