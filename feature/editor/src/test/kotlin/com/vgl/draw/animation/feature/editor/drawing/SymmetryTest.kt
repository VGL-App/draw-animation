package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Drawing with symmetry on (plan T-026, section 4; spec editor, KB-5, criterion 6): the stroke mirrored across the
 * middle of the canvas, the two strokes under the finger, and the one step of the history for both. A canvas of
 * 1080 x 1920 over white; NATIVE graphics.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SymmetryTest {
    private val frameId = FrameId("00000000-0000-0000-0001-000000000001")
    private val layer = LayerId("00000000-0000-0000-0002-000000000001")
    private val pencil = BrushSpec(BrushKind.PENCIL, 8f, INK, opacityPercent = 100)

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    private fun frame(image: Bitmap? = null) = FrameContent(
        frameId = frameId,
        width = WIDTH,
        height = HEIGHT,
        background = FrameBackground.Solid(Color.WHITE),
        layers = listOf(LayerCell(layer, visible = true, bitmap = image)),
    )

    /** Down x = 200, from y 300 to 700. */
    private fun left(brush: BrushSpec = pencil) = Stroke(brush, listOf(point(200f, 300f), point(200f, 700f)))

    private fun drawn(frame: FrameContent, live: Stroke, mirror: Stroke?): Bitmap {
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        frame.draw(Canvas(image), layer, live, mirror = mirror)
        return image
    }

    private fun hex(color: Int) = Integer.toHexString(color)

    @Test
    fun mirrored_flipsX_keepsY_brush() {
        val stroke = Stroke(pencil, listOf(StrokePoint(100f, 50f, 0.4f), point(300f, 80f)))
        val mirror = stroke.mirrored(WIDTH)
        assertEquals(listOf(StrokePoint(980f, 50f, 0.4f), point(780f, 80f)), mirror.points)
        assertEquals(pencil, mirror.brush)
    }

    @Test
    fun liveMirror_drawsBothSides() {
        val live = left()
        val both = drawn(frame(), live, live.mirrored(WIDTH))
        assertEquals(hex(INK), hex(both.getPixel(200, 500)))
        assertEquals("the mirror under the finger", hex(INK), hex(both.getPixel(880, 500)))
        // Control: without the mirror only the stroke shows.
        val one = drawn(frame(), live, mirror = null)
        assertEquals(hex(INK), hex(one.getPixel(200, 500)))
        assertEquals(hex(Color.WHITE), hex(one.getPixel(880, 500)))
    }

    @Test
    fun liveMirror_eraser_clearsBothSides() {
        val full = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(INK) }
        val live = left(EditorBrushDefaults.eraser())
        val image = drawn(frame(full), live, live.mirrored(WIDTH))
        assertEquals("erased under the finger", hex(Color.WHITE), hex(image.getPixel(200, 500)))
        assertEquals("erased under the mirror", hex(Color.WHITE), hex(image.getPixel(880, 500)))
        assertEquals("kept between", hex(INK), hex(image.getPixel(540, 500)))
    }

    @Test
    fun groupStep_undoRedo_bothStrokes_overlapRestored() {
        val frame = frame()
        // A mark in the middle, as drawn before.
        val mark = Stroke(BrushSpec(BrushKind.PENCIL, 40f, MARK, opacityPercent = 100), listOf(point(540f, 500f)))
        assertTrue(frame.commit(layer, mark))
        val image = checkNotNull(frame.layers.single().bitmap)
        val before = image.copy(Bitmap.Config.ARGB_8888, false)
        // Two strokes near the axis that cross each other: the second covers part of the first.
        val soft = BrushSpec(BrushKind.PENCIL, 30f, INK, opacityPercent = 60)
        val stroke = Stroke(soft, listOf(point(520f, 400f), point(560f, 600f)))
        val first = checkNotNull(frame.commitStep(layer, stroke))
        val second = checkNotNull(frame.commitStep(layer, stroke.mirrored(WIDTH)))
        val group = GroupStep(frameId, listOf(first, second))
        val after = image.copy(Bitmap.Config.ARGB_8888, false)
        assertNotEquals(
            "control: the strokes changed the cell",
            hex(before.getPixel(540, 500)),
            hex(image.getPixel(540, 500)),
        )

        assertTrue(group.undo(frame))
        for (y in 380 until 620) {
            for (x in 500 until 580) {
                assertEquals("undone at ($x, $y)", hex(before.getPixel(x, y)), hex(image.getPixel(x, y)))
            }
        }
        assertTrue(group.redo(frame))
        for (y in 380 until 620 step 4) {
            for (x in 500 until 580 step 4) {
                assertEquals("redone at ($x, $y)", hex(after.getPixel(x, y)), hex(image.getPixel(x, y)))
            }
        }
    }

    @Test
    fun groupStep_prepareRedo_forwardsToEachStep() = runTest {
        val yes = CountingStep(ready = true)
        val no = CountingStep(ready = false)
        assertFalse(GroupStep(frameId, listOf(yes, no)).prepareRedo(NoCodec))
        assertEquals(1, yes.redoPrepared)
        assertEquals(1, no.redoPrepared)
        val other = CountingStep(ready = true)
        assertTrue(GroupStep(frameId, listOf(yes, other)).prepareRedo(NoCodec))
        assertEquals(2, yes.redoPrepared)
        assertEquals(1, other.redoPrepared)
    }

    /** A step that only counts how often it was asked to get ready to redo; [ready] is its answer. */
    private inner class CountingStep(private val ready: Boolean) : EditorStep {
        override val frameId: FrameId = this@SymmetryTest.frameId
        override val label: String = "counting"
        var redoPrepared = 0

        override suspend fun prepareRedo(codec: PatchCodec): Boolean {
            redoPrepared++
            return ready
        }

        override fun undo(frame: FrameContent?): Boolean = true

        override fun redo(frame: FrameContent?): Boolean = true
    }

    private object NoCodec : PatchCodec {
        override suspend fun packPatch(image: Bitmap): ByteArray = error("not packed in this test")

        override suspend fun unpackPatch(bytes: ByteArray): Bitmap? = error("not packed in this test")
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1920
        const val INK = 0xFF2F6FE0.toInt()
        val MARK = Color.rgb(200, 30, 30)
    }
}
