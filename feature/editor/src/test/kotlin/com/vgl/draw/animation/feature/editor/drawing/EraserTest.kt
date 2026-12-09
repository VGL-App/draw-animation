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
 * The eraser with the design's settings, 24 px and hard (plan T-022, section 4; spec editor, KB-2, criterion 7): a
 * frame of 200 x 400 pixels with two layers over white. NATIVE graphics.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EraserTest {
    private val frameId = FrameId("00000000-0000-0000-0001-000000000001")
    private val bottom = LayerId("00000000-0000-0000-0002-000000000001")
    private val top = LayerId("00000000-0000-0000-0002-000000000002")
    private val pencil = BrushSpec(BrushKind.PENCIL, 8f, INK, opacityPercent = 100)
    private val eraser = EditorBrushDefaults.eraser()

    private fun frame() = FrameContent(
        frameId = frameId,
        width = WIDTH,
        height = HEIGHT,
        background = FrameBackground.Solid(Color.WHITE),
        layers = listOf(LayerCell(bottom, visible = true, null), LayerCell(top, visible = true, null)),
    )

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** Both layers hold ink along x = 60, as a frame just read. */
    private fun inked(): FrameContent {
        val frame = frame()
        val line = Stroke(pencil, listOf(point(60f, 20f), point(60f, 380f)))
        assertTrue(frame.commit(bottom, line))
        assertTrue(frame.commit(top, line))
        frame.layers.forEach { it.edited = false }
        return frame
    }

    /** From (20, 100) to (180, 100) through (100, 100). */
    private fun across(brush: BrushSpec) = Stroke(brush, listOf(point(20f, 100f), point(100f, 100f), point(180f, 100f)))

    private fun FrameContent.cell(id: LayerId): LayerCell = layers.first { it.layerId == id }

    private fun copy(cell: LayerCell): Bitmap = checkNotNull(cell.bitmap).copy(Bitmap.Config.ARGB_8888, false)

    private fun hex(color: Int) = Integer.toHexString(color)

    @Test
    fun erase_clearsUnderStrokeOnSelectedLayerOnly() {
        val frame = inked()
        val bottomBefore = copy(frame.cell(bottom))
        assertNotNull(frame.commitStep(top, across(eraser)))

        val topImage = checkNotNull(frame.cell(top).bitmap)
        assertEquals("under the eraser", "0", hex(topImage.getPixel(60, 100)))
        assertEquals("beside the eraser", hex(INK), hex(topImage.getPixel(60, 200)))
        assertTrue("the layer below is as it was", bottomBefore.sameAs(frame.cell(bottom).bitmap))
        assertFalse(frame.cell(bottom).edited)
        assertTrue(frame.cell(top).edited)
    }

    @Test
    fun erase_undoBringsInkBack() {
        val frame = inked()
        val before = copy(frame.cell(top))
        val step = checkNotNull(frame.commitStep(top, across(eraser)))
        assertTrue(step.undo(frame))
        assertTrue("undo gives the ink back", before.sameAs(frame.cell(top).bitmap))
        assertTrue(step.redo(frame))
        assertEquals("redo erases again", "0", hex(checkNotNull(frame.cell(top).bitmap).getPixel(60, 100)))
    }

    @Test
    fun erase_emptyCell_nothing() {
        val frame = frame()
        assertNull(frame.commitStep(top, across(eraser)))
        assertNull("no image made", frame.cell(top).bitmap)
        assertFalse(frame.cell(top).edited)
        // Control: the same stroke with the pencil is a step.
        assertNotNull(frame.commitStep(top, across(pencil)))
    }

    @Test
    fun liveErase_showsLayerBelow() {
        val frame = inked()
        // A red line across the layer below, under where the eraser goes.
        val red = Stroke(pencil.copy(argb = RED, sizePx = 12f), listOf(point(0f, 100f), point(200f, 100f)))
        assertTrue(frame.commit(bottom, red))

        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        frame.draw(Canvas(image), top, live = across(eraser))
        assertEquals("the layer below shows through", hex(RED), hex(image.getPixel(60, 100)))
        assertEquals("red line", hex(RED), hex(image.getPixel(100, 100)))
        assertEquals("ink beside the eraser", hex(INK), hex(image.getPixel(60, 200)))
        assertEquals("background", hex(Color.WHITE), hex(image.getPixel(10, 10)))
        // Control: without the eraser the top layer's ink covers the red line.
        val plain = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        frame.draw(Canvas(plain), top, live = null)
        assertEquals(hex(INK), hex(plain.getPixel(60, 100)))
    }

    private companion object {
        const val WIDTH = 200
        const val HEIGHT = 400
        const val INK = 0xFF2F6FE0.toInt()
        const val RED = 0xFFE5484D.toInt()
    }
}
