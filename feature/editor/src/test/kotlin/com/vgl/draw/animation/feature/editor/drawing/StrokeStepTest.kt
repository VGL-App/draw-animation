package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import java.io.ByteArrayOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The step of a stroke (plan T-021, section 4; spec editor, KB-11): a frame of 200 x 400 pixels with two layers and a
 * pencil 8 pixels wide, as `FrameContentTest`. NATIVE graphics: the strokes are drawn into real bitmaps, and "the same
 * pixels" is [Bitmap.sameAs] with a copy taken before.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class StrokeStepTest {
    private val frameId = FrameId("00000000-0000-0000-0001-000000000001")
    private val bottom = LayerId("00000000-0000-0000-0002-000000000001")
    private val top = LayerId("00000000-0000-0000-0002-000000000002")
    private val brush = BrushSpec(BrushKind.PENCIL, sizePx = 8f, argb = INK, opacityPercent = 100)

    private fun frame(bottomBitmap: Bitmap? = null, topBitmap: Bitmap? = null) = FrameContent(
        frameId = frameId,
        width = WIDTH,
        height = HEIGHT,
        background = FrameBackground.Solid(Color.WHITE),
        layers = listOf(LayerCell(bottom, visible = true, bottomBitmap), LayerCell(top, visible = true, topBitmap)),
    )

    /**
     * A frame whose top layer already holds a stroke of ink at 50 % along x = 60 and one of solid ink, 12 wide, along
     * x = 120. No layer is marked, as on a frame just read.
     */
    private fun drawnFrame(): FrameContent {
        val frame = frame()
        val half = Stroke(brush.copy(opacityPercent = 50), listOf(point(60f, 20f), point(60f, 380f)))
        val solid = Stroke(brush.copy(sizePx = 12f), listOf(point(120f, 20f), point(120f, 380f)))
        assertTrue(frame.commit(top, half))
        assertTrue(frame.commit(top, solid))
        frame.layers.forEach { it.edited = false }
        return frame
    }

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** A horizontal line at y = 100, from x = 20 to x = 180. */
    private fun line() = Stroke(brush, listOf(point(20f, 100f), point(100f, 100f), point(180f, 100f)))

    /** 30 wide, ink with an alpha of its own at 37 %: it crosses both strokes of [drawnFrame]. */
    private fun crossing() = Stroke(
        BrushSpec(BrushKind.PENCIL, sizePx = 30f, argb = 0x802F6FE0.toInt(), opacityPercent = 37),
        listOf(point(20f, 100f), point(100f, 120f), point(180f, 90f)),
    )

    private fun FrameContent.topCell(): LayerCell = layers.first { it.layerId == top }

    /** The pixels of the top layer right now. */
    private fun FrameContent.topCopy(): Bitmap = copyOf(checkNotNull(topCell().bitmap))

    private fun copyOf(image: Bitmap): Bitmap = image.copy(Bitmap.Config.ARGB_8888, false)

    private fun assertSamePixels(message: String, expected: Bitmap, cell: LayerCell) {
        val image = cell.bitmap
        assertNotNull("$message: the cell has an image", image)
        assertTrue(message, expected.sameAs(image))
    }

    /** Real PNG, counted; [unreadable]: unpacking answers null. */
    private class PngCodec : PatchCodec {
        var packs = 0
        var unpacks = 0
        var unreadable = false

        override suspend fun packPatch(image: Bitmap): ByteArray {
            packs++
            return ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()
        }

        override suspend fun unpackPatch(bytes: ByteArray): Bitmap? {
            unpacks++
            if (unreadable) return null
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
            return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }
    }

    @Test
    fun undo_restoresExactPixels_redoRepeats() {
        val frame = drawnFrame()
        val before = frame.topCopy()

        val step = frame.commitStep(top, crossing())
        assertNotNull(step)
        step!!
        val after = frame.topCopy()
        assertFalse("the stroke changed the cell", after.sameAs(before))

        assertTrue(step.undo(frame))
        assertSamePixels("after undo", before, frame.topCell())

        assertTrue(step.redo(frame))
        assertSamePixels("after redo", after, frame.topCell())
    }

    @Test
    fun undo_afterPack_restoresExactPixels() = runTest {
        val frame = drawnFrame()
        val before = frame.topCopy()
        val step = frame.commitStep(top, crossing())
        assertNotNull(step)
        step!!
        val after = frame.topCopy()
        assertFalse("the stroke changed the cell", after.sameAs(before))

        val codec = PngCodec()
        step.pack(codec)
        assertEquals(1, codec.packs)

        // Packed and not unpacked yet: nothing to put back, nothing changes.
        assertFalse(step.undo(frame))
        assertSamePixels("undo before prepare", after, frame.topCell())

        assertTrue(step.prepare(codec))
        assertEquals(1, codec.unpacks)
        assertTrue(step.undo(frame))
        assertSamePixels("after undo", before, frame.topCell())

        // The PNG is kept: packing again only lets the raw pixels go.
        step.pack(codec)
        assertEquals(1, codec.packs)
    }

    @Test
    fun prepare_unreadablePng_false() = runTest {
        val frame = drawnFrame()
        val step = frame.commitStep(top, crossing())
        assertNotNull(step)
        step!!
        val codec = PngCodec()
        step.pack(codec)
        // Control: a packed step whose PNG can be read gets ready.
        assertTrue(step.prepare(codec))

        step.pack(codec)
        codec.unreadable = true
        assertFalse(step.prepare(codec))
        assertFalse(step.undo(frame))
    }

    @Test
    fun undo_emptyCell_clearsStroke_marksEdited() {
        val frame = frame()
        assertNull(frame.topCell().bitmap)
        val step = frame.commitStep(top, line())
        assertNotNull(step)
        step!!
        // Control: the stroke is in the cell.
        assertEquals(Integer.toHexString(INK), Integer.toHexString(frame.topCell().bitmap!!.getPixel(100, 100)))

        // The cell is taken for saving (plan T-061: before, its mark was cleared by hand).
        frame.takeEdited().values.forEach { it.recycle() }
        assertFalse(frame.topCell().edited)
        assertTrue(step.undo(frame))
        assertSamePixels("after undo", Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888), frame.topCell())
        assertTrue(frame.topCell().edited)
    }

    @Test
    fun undo_emptyCell_neverStored_dropsImage() {
        val frame = frame()
        val step = frame.commitStep(top, line())
        assertNotNull(step)
        step!!
        assertTrue(frame.topCell().edited)
        assertFalse(frame.topCell().stored)

        // Nothing of the cell left this memory: it is back to no image, and nothing has to be saved.
        assertTrue(step.undo(frame))
        assertNull(frame.topCell().bitmap)
        assertFalse(frame.topCell().edited)

        // Redo draws the stroke again into a new image.
        assertTrue(step.redo(frame))
        assertEquals(Integer.toHexString(INK), Integer.toHexString(frame.topCell().bitmap!!.getPixel(100, 100)))
        assertTrue(frame.topCell().edited)
    }

    @Test
    fun undo_emptyPatch_cellWithoutImage_staysUnmarked() {
        val frame = frame()
        val step = frame.commitStep(top, line())
        assertNotNull(step)
        step!!
        // As a frame read again without an image for the cell: nothing to clear.
        frame.topCell().bitmap = null
        frame.topCell().edited = false

        assertTrue(step.undo(frame))
        assertNull(frame.topCell().bitmap)
        // Nothing changed, so nothing to save: a mark here would never be taken, and saving would fail for ever.
        assertFalse(frame.topCell().edited)
    }

    @Test
    fun cellReadWithImage_isStored_takenCellIsStored() {
        assertTrue(frame(topBitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)).topCell().stored)
        val frame = frame()
        assertFalse(frame.topCell().stored)
        assertTrue(frame.commit(top, line()))
        assertFalse("drawing alone keeps the cell in memory only", frame.topCell().stored)
        frame.takeEdited().values.forEach { it.recycle() }
        assertTrue(frame.topCell().stored)
    }

    @Test
    fun commitStep_noMemoryForPatch_drawsStepThatCannotUndo() = runTest {
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val frame = FrameContent(
            frameId = frameId,
            width = WIDTH,
            height = HEIGHT,
            background = FrameBackground.Solid(Color.WHITE),
            layers = listOf(LayerCell(top, visible = true, image)),
            copyArea = { _, _ -> throw OutOfMemoryError("no memory in this test") },
        )

        val step = frame.commitStep(top, line())
        assertNotNull(step)
        step!!
        // The stroke is drawn; its step keeps no pixels and cannot be undone.
        assertEquals(Integer.toHexString(INK), Integer.toHexString(frame.topCell().bitmap!!.getPixel(100, 100)))
        assertTrue(frame.topCell().edited)
        assertTrue(step.before.lost)
        val codec = PngCodec()
        step.pack(codec)
        assertEquals(0, codec.packs)
        assertFalse(step.prepare(codec))
        assertFalse(step.undo(frame))
        assertEquals(Integer.toHexString(INK), Integer.toHexString(frame.topCell().bitmap!!.getPixel(100, 100)))

        // Control: the first stroke on an empty cell copies nothing, so it never runs short.
        val empty = FrameContent(
            frameId = frameId,
            width = WIDTH,
            height = HEIGHT,
            background = FrameBackground.Solid(Color.WHITE),
            layers = listOf(LayerCell(top, visible = true, bitmap = null)),
            copyArea = { _, _ -> throw OutOfMemoryError("no memory in this test") },
        )
        assertFalse(checkNotNull(empty.commitStep(top, line())).before.lost)
    }

    @Test
    fun undo_marksEdited() {
        val frame = drawnFrame()
        val step = frame.commitStep(top, line())
        assertNotNull(step)
        step!!

        // As after the cell was taken for saving.
        frame.topCell().edited = false
        assertTrue(step.undo(frame))
        assertTrue(frame.topCell().edited)

        frame.topCell().edited = false
        assertTrue(step.redo(frame))
        assertTrue(frame.topCell().edited)
    }

    @Test
    fun patch_coversStrokeOnly() {
        // Half the width of the brush and the margin around the points: 4 + 2 pixels.
        assertEquals(Rect(14, 94, 186, 106), frame().commitStep(top, line())?.before?.rect)

        // Partly beside the canvas: the patch stops at the edge.
        val entering = Stroke(brush, listOf(point(-10f, 5f), point(30f, 5f)))
        assertEquals(Rect(0, 0, 36, 11), frame().commitStep(top, entering)?.before?.rect)
    }

    @Test
    fun patch_wholeCanvas_isCopy() {
        val frame = drawnFrame()
        val before = frame.topCopy()
        val diagonal = Stroke(brush.copy(sizePx = 40f), listOf(point(-30f, -30f), point(230f, 430f)))

        val step = frame.commitStep(top, diagonal)
        assertNotNull(step)
        step!!
        assertEquals(Rect(0, 0, WIDTH, HEIGHT), step.before.rect)
        assertFalse("the stroke changed the cell", frame.topCopy().sameAs(before))

        // The patch is not the image of the cell itself: the stroke did not go into it.
        assertTrue(step.undo(frame))
        assertSamePixels("after undo", before, frame.topCell())
    }

    @Test
    fun commitStep_nothingDrawn_noStep() {
        val frame = drawnFrame()
        val before = frame.topCopy()

        val beside = Stroke(brush, listOf(point(-30f, 100f), point(-5f, 300f)))
        assertNull(frame.commitStep(top, beside))
        assertNull(frame.commitStep(LayerId("00000000-0000-0000-0002-000000000009"), line()))
        assertSamePixels("nothing drawn", before, frame.topCell())
        assertFalse(frame.topCell().edited)

        // Control: the same line on a layer of the frame gives a step.
        assertNotNull(frame.commitStep(top, line()))
    }

    @Test
    fun undo_otherLayerUntouched() {
        val red = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val frame = frame(bottomBitmap = red)
        val bottomBefore = copyOf(red)

        val step = frame.commitStep(top, line())
        assertNotNull(step)
        step!!
        assertTrue(step.undo(frame))

        val bottomCell = frame.layers.first { it.layerId == bottom }
        assertSamePixels("the bottom layer", bottomBefore, bottomCell)
        assertFalse(bottomCell.edited)
    }

    @Test
    fun undo_layerGone_false() {
        val full = frame()
        val step = full.commitStep(top, line())
        assertNotNull(step)
        step!!

        // The same frame, read again after its top layer was deleted.
        val bottomOnly = FrameContent(
            frameId = frameId,
            width = WIDTH,
            height = HEIGHT,
            background = FrameBackground.Solid(Color.WHITE),
            layers = listOf(LayerCell(bottom, visible = true, bitmap = null)),
        )
        assertFalse(step.undo(bottomOnly))
        assertFalse(step.redo(bottomOnly))
        assertNull(bottomOnly.layers.single().bitmap)

        // Control: on the frame that has the layer, the step is taken back.
        assertTrue(step.undo(full))
    }

    private companion object {
        const val WIDTH = 200
        const val HEIGHT = 400

        /** Opaque, and its red channel is far from the white under it. */
        const val INK = 0xFF2F6FE0.toInt()
    }
}
