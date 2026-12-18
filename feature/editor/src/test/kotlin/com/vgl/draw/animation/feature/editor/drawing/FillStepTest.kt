package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The fill tool on the open frame (plan T-024, section 4; spec editor, KB-4, criteria 2 to 4): the test images are
 * rings drawn with the pencil, smoothed edges and round ends included, with a gap of a given width cut in their right
 * side. A frame of 200 x 400 pixels over white; NATIVE graphics.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FillStepTest {
    private val frameId = FrameId("00000000-0000-0000-0001-000000000001")
    private val bottom = LayerId("00000000-0000-0000-0002-000000000001")
    private val top = LayerId("00000000-0000-0000-0002-000000000002")
    private val pencil = BrushSpec(BrushKind.PENCIL, LINE_PX, INK, opacityPercent = 100)
    private val medium = FillSpec(closeGapsPx = 4, tolerancePercent = 20, underLines = true)

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    private fun frame(): FrameContent = FrameContent(
        frameId = frameId,
        width = WIDTH,
        height = HEIGHT,
        background = FrameBackground.Solid(Color.WHITE),
        layers = listOf(LayerCell(bottom, visible = true, null), LayerCell(top, visible = true, null)),
    )

    /**
     * The ring from ([LEFT], [TOP]) to ([RIGHT], [BOTTOM]), the middles of its lines, drawn on [layer] as four strokes;
     * the right side is cut in the middle by a gap of [gap] pixels between the ends of its two strokes (0: none), in
     * [ink].
     */
    private fun FrameContent.ring(gap: Int, layer: LayerId = top, ink: Int = INK): FrameContent {
        val middle = (TOP + BOTTOM) / 2f
        // The round ends reach half the width past each end point.
        val half = (gap + LINE_PX) / 2f
        val strokes = mutableListOf(
            listOf(point(LEFT, TOP), point(RIGHT, TOP)),
            listOf(point(LEFT, TOP), point(LEFT, BOTTOM)),
            listOf(point(LEFT, BOTTOM), point(RIGHT, BOTTOM)),
        )
        if (gap == 0) {
            strokes += listOf(point(RIGHT, TOP), point(RIGHT, BOTTOM))
        } else {
            strokes += listOf(point(RIGHT, TOP), point(RIGHT, middle - half))
            strokes += listOf(point(RIGHT, middle + half), point(RIGHT, BOTTOM))
        }
        val brush = pencil.copy(argb = ink)
        strokes.forEach { assertTrue(commit(layer, Stroke(brush, it))) }
        layers.forEach { it.edited = false }
        return this
    }

    private fun FrameContent.image(id: LayerId): Bitmap = checkNotNull(layers.first { it.layerId == id }.bitmap)

    private fun FrameContent.cell(id: LayerId): LayerCell = layers.first { it.layerId == id }

    /** Pixels of [image] filled with [color] farther out than the outer edge of the ring: spilled. */
    private fun spilled(image: Bitmap, color: Int = GREEN): Int {
        val edge = LINE_PX / 2 + 1
        var count = 0
        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                val beyond = x < LEFT - edge || x > RIGHT + edge || y < TOP - edge || y > BOTTOM + edge
                if (beyond && image.getPixel(x, y) == color) count++
            }
        }
        return count
    }

    private fun copy(image: Bitmap): Bitmap = image.copy(Bitmap.Config.ARGB_8888, false)

    /** What the frame shows over its white background. */
    private fun FrameContent.shown(): Bitmap {
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        draw(Canvas(image), top, null)
        return image
    }

    @Test
    fun pencilRing_gapsOf1To4_medium_doNotSpill() {
        for (gap in listOf(1, 2, 4)) {
            val frame = frame().ring(gap)
            assertNotNull("gap $gap", frame.commitFill(top, CENTER_X, CENTER_Y, medium, GREEN))
            val image = frame.image(top)
            assertEquals("gap $gap: inside", GREEN, image.getPixel(CENTER_X, CENTER_Y))
            assertEquals("gap $gap: spilled", 0, spilled(image))
        }
    }

    @Test
    fun pencilRing_cornerTaps_doNotSpill() {
        // The first open pixels inside each corner of the ring: no pixel near them is farther than 2 px from a line.
        val corners = listOf(43 to 103, 157 to 103, 43 to 297, 157 to 297)
        for (gap in listOf(1, 2, 4)) {
            for ((x, y) in corners) {
                val frame = frame().ring(gap)
                assertNotNull("gap $gap, tap ($x, $y)", frame.commitFill(top, x, y, medium, GREEN))
                val image = frame.image(top)
                assertEquals("gap $gap, tap ($x, $y): inside", GREEN, image.getPixel(CENTER_X, CENTER_Y))
                assertEquals("gap $gap, tap ($x, $y): spilled", 0, spilled(image))
            }
        }
    }

    @Test
    fun speckledArea_packsItsRuns_redoGivesTheSame() = runBlocking {
        // Dots of ink on every other pixel of every other row: the area is one run a pixel on those rows.
        val dotted = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        for (y in 1 until HEIGHT step 2) for (x in 1 until WIDTH step 2) dotted.setPixel(x, y, INK)
        val frame = FrameContent(
            frameId,
            WIDTH,
            HEIGHT,
            FrameBackground.Solid(Color.WHITE),
            listOf(LayerCell(top, visible = true, dotted)),
        )
        val step = checkNotNull(frame.commitFill(top, 0, 0, medium, GREEN))
        val after = copy(frame.image(top))
        assertTrue("many runs: ${step.runCount}", step.runCount * FillArea.RUN_SIZE > FillStep.PACK_RUNS_ABOVE)
        assertTrue(step.runsKept)
        assertTrue(step.undo(frame))
        step.pack(PngCodec())
        assertFalse("packed: the runs no longer kept as they are", step.runsKept)
        val raw = step.runCount * FillArea.RUN_SIZE * Int.SIZE_BYTES
        assertTrue("packed ${step.packedBytes} of $raw bytes", step.packedBytes in 1..raw / 20)
        assertTrue(step.redo(frame))
        assertTrue("redo from the packed runs gives the same fill", after.sameAs(frame.image(top)))

        // Control: a usual area keeps its runs as they are.
        val ring = frame().ring(0)
        val small = checkNotNull(ring.commitFill(top, CENTER_X, CENTER_Y, medium, GREEN))
        small.pack(PngCodec())
        assertTrue(small.runsKept)
    }

    @Test
    fun tapOnLine_recolorsTheLine_notTheInside() {
        val frame = frame().ring(0)
        assertNotNull(frame.commitFill(top, LEFT.toInt(), CENTER_Y, medium, GREEN))
        val image = frame.image(top)
        assertEquals("the line tapped", GREEN, image.getPixel(LEFT.toInt(), CENTER_Y))
        assertEquals("the line far from the tap", GREEN, image.getPixel(CENTER_X, TOP.toInt()))
        assertEquals("the inside stays empty", 0, Color.alpha(image.getPixel(CENTER_X, CENTER_Y)))
    }

    @Test
    fun tapOnLine_keepsTheSmoothedEdge_undoneToEveryPixel() {
        // T-063: a tap on the line recolors it and keeps the alpha of every pixel, its smoothed edge included, at any
        // tolerance (0 % too: the edge read back from the image is rounded) and for inks of every kind.
        for (ink in listOf(INK, RED, BLUE)) {
            for (tolerance in listOf(20, 0)) {
                for (underLines in listOf(true, false)) {
                    val frame = frame().ring(0, ink = ink)
                    val before = copy(frame.image(top))
                    val spec = medium.copy(tolerancePercent = tolerance, underLines = underLines)
                    val step = checkNotNull(frame.commitFill(top, LEFT.toInt(), CENTER_Y, spec, GREEN))
                    val after = copy(frame.image(top))
                    val label = "ink ${Integer.toHexString(ink)}, tolerance $tolerance, under lines $underLines"
                    assertEquals("$label: pixels whose alpha changed", 0, alphaChanged(before, after))
                    assertEquals("$label: smoothed pixels", smoothed(before), smoothed(after))
                    assertEquals("$label: solid across the left line", solidAcross(before), solidAcross(after))
                    assertEquals("$label: the line tapped", GREEN, after.getPixel(LEFT.toInt(), CENTER_Y))
                    // At 0 % only the pixels of exactly the ink tapped are joined: where the strokes meet, a pixel off
                    // by one level cuts the ring (as before T-063), so the rest of it is checked at 20 % only.
                    if (tolerance > 0) {
                        assertEquals("$label: the line far from the tap", GREEN, after.getPixel(CENTER_X, TOP.toInt()))
                        if (underLines) {
                            assertEquals("$label: pixels not recolored", 0, notRecolored(after))
                        } else {
                            // Control: off, the faint edge beyond the tolerance keeps the ink.
                            assertTrue("$label: not recolored ${notRecolored(after)}", notRecolored(after) > 0)
                        }
                    }
                    assertTrue(step.undo(frame))
                    assertTrue("$label: one undo gives every pixel back", before.sameAs(frame.image(top)))
                    assertTrue(step.redo(frame))
                    assertTrue("$label: redo gives the same", after.sameAs(frame.image(top)))
                }
            }
        }
    }

    @Test
    fun tapOnLine_colorUnderItOnAnotherLayer_keepsTheSmoothedEdge() {
        // T-063: the color filled on a layer of its own under the line (every pixel of it), the line on the top layer.
        // What the layers show together is solid under the edge; the edge of the line is see-through in its layer.
        val frame = frame().ring(0)
        val under = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(GREEN) }
        frame.cell(bottom).bitmap = under
        val before = copy(frame.image(top))
        val step = checkNotNull(frame.commitFill(top, LEFT.toInt(), CENTER_Y, medium, BLUE))
        val after = copy(frame.image(top))
        assertEquals("pixels whose alpha changed", 0, alphaChanged(before, after))
        assertEquals("solid across the left line", solidAcross(before), solidAcross(after))
        assertEquals("the line tapped", BLUE, after.getPixel(LEFT.toInt(), CENTER_Y))
        assertTrue("the layer under it unchanged", under.sameAs(frame.image(bottom)))
        assertTrue(step.undo(frame))
        assertTrue("one undo gives every pixel back", before.sameAs(frame.image(top)))
    }

    @Test
    fun refill_underLines_stillGoesUnderTheLine() {
        // A tap on an area filled before is a tap on something drawn too: the smoothed edge of the ink around it is
        // not of the color tapped, so the new color goes under it, as on paper; the edge is not recolored.
        val frame = frame().ring(0)
        assertNotNull(frame.commitFill(top, CENTER_X, CENTER_Y, medium.copy(underLines = false), GREEN))
        val edge = (LEFT.toInt()..CENTER_X).first { Color.alpha(frame.image(top).getPixel(it, CENTER_Y)) in 1..254 }
        val before = frame.image(top).getPixel(edge, CENTER_Y)
        assertNotNull(frame.commitFill(top, CENTER_X, CENTER_Y, medium, BLUE))
        val after = frame.image(top).getPixel(edge, CENTER_Y)
        assertEquals("inside", BLUE, frame.image(top).getPixel(CENTER_X, CENTER_Y))
        assertEquals("the edge made solid, the color under it", 255, Color.alpha(after))
        val shown = Integer.toHexString(after)
        assertTrue("the ink still shows on the edge: $shown", Color.blue(after) < Color.blue(BLUE))
        assertEquals("the edge was see-through before", 128, Color.alpha(before))
    }

    @Test
    fun tapOnSeeThroughLine_staysSeeThrough() {
        // A line drawn at half opacity: recolored, it keeps its alpha (T-063).
        val frame = frame()
        val half = pencil.copy(opacityPercent = 50)
        assertTrue(frame.commit(top, Stroke(half, listOf(point(LEFT, TOP), point(RIGHT, TOP)))))
        val before = frame.image(top).getPixel(CENTER_X, TOP.toInt())
        assertNotNull(frame.commitFill(top, CENTER_X, TOP.toInt(), medium, GREEN))
        val after = frame.image(top).getPixel(CENTER_X, TOP.toInt())
        assertEquals("alpha kept", Color.alpha(before), Color.alpha(after))
        assertTrue("see-through: ${Color.alpha(after)}", Color.alpha(after) in 1..254)
        assertTrue("recolored: ${Integer.toHexString(after)}", Color.green(after) > Color.green(INK) + 60)
    }

    @Test
    fun tapOnLine_sameColorAgain_null() {
        val frame = frame().ring(0)
        assertNotNull(frame.commitFill(top, LEFT.toInt(), CENTER_Y, medium, GREEN))
        assertNull("nothing changes", frame.commitFill(top, LEFT.toInt(), CENTER_Y, medium, GREEN))
        // Control: another color changes it again.
        assertNotNull(frame.commitFill(top, LEFT.toInt(), CENTER_Y, medium, BLUE))
    }

    @Test
    fun tapOnLineOfAnotherLayer_changesNothing() {
        val frame = frame().ring(0, layer = bottom)
        assertNull(frame.commitFill(top, LEFT.toInt(), CENTER_Y, medium, GREEN))
        assertNull("the layer drawn on gets nothing", frame.cell(top).bitmap)
        // Control: the same tap on the layer of the line recolors it.
        assertNotNull(frame.commitFill(bottom, LEFT.toInt(), CENTER_Y, medium, GREEN))
    }

    /** How many pixels of [image] are partly see-through: the smoothed edge. */
    private fun smoothed(image: Bitmap): Int {
        var count = 0
        for (y in 0 until HEIGHT) for (x in 0 until WIDTH) if (Color.alpha(image.getPixel(x, y)) in 1..254) count++
        return count
    }

    private fun alphaChanged(before: Bitmap, after: Bitmap): Int {
        var count = 0
        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                if (Color.alpha(before.getPixel(x, y)) != Color.alpha(after.getPixel(x, y))) count++
            }
        }
        return count
    }

    /** How many solid pixels row [CENTER_Y] has left of the middle: the thickness of the left line. */
    private fun solidAcross(image: Bitmap): Int =
        (0..CENTER_X).count { Color.alpha(image.getPixel(it, CENTER_Y)) == 255 }

    /**
     * Pixels drawn that are not [GREEN]: a channel farther from it than the image rounds a pixel of their alpha
     * (premultiplied, read back), so left with the old color.
     */
    private fun notRecolored(image: Bitmap): Int {
        var count = 0
        for (y in 0 until HEIGHT) {
            for (x in 0 until WIDTH) {
                val pixel = image.getPixel(x, y)
                val alpha = Color.alpha(pixel)
                if (alpha == 0) continue
                val rounding = 255 / (2 * alpha) + 1
                val off = abs(Color.red(pixel) - Color.red(GREEN)) > rounding ||
                    abs(Color.green(pixel) - Color.green(GREEN)) > rounding ||
                    abs(Color.blue(pixel) - Color.blue(GREEN)) > rounding
                if (off) count++
            }
        }
        return count
    }

    /** Real PNG, for the patches of the history. */
    private class PngCodec : PatchCodec {
        override suspend fun packPatch(image: Bitmap): ByteArray =
            ByteArrayOutputStream().also { image.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray()

        override suspend fun unpackPatch(bytes: ByteArray): Bitmap? =
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    }

    @Test
    fun gapsOff_control_spills() {
        // Control of pencilRing_...: the same 4 px gap without closing lets the color out.
        val frame = frame().ring(4)
        assertNotNull(frame.commitFill(top, CENTER_X, CENTER_Y, medium.copy(closeGapsPx = 0), GREEN))
        assertTrue("spilled: ${spilled(frame.image(top))}", spilled(frame.image(top)) > WIDTH * HEIGHT / 2)
    }

    @Test
    fun realOpening_fillsTheRealArea_undoneInOneStep() {
        // KB-4, criterion 4: a gap of 12 px stays open at "Medium · 4 px".
        val frame = frame().ring(12)
        val before = copy(frame.image(top))
        val step = checkNotNull(frame.commitFill(top, CENTER_X, CENTER_Y, medium, GREEN))
        val after = copy(frame.image(top))
        assertEquals("outside filled too", GREEN, after.getPixel(5, 5))
        assertTrue(frame.cell(top).edited)

        assertTrue(step.undo(frame))
        assertTrue("one undo gives every pixel back", before.sameAs(frame.image(top)))
        assertTrue(step.redo(frame))
        assertTrue("redo gives the same fill", after.sameAs(frame.image(top)))
    }

    @Test
    fun emptyCell_filledThenUndone_noImageLeft() {
        val frame = frame()
        val step = checkNotNull(frame.commitFill(top, 10, 10, medium, GREEN))
        assertEquals("the whole canvas", GREEN, frame.image(top).getPixel(WIDTH - 1, HEIGHT - 1))
        assertTrue(step.undo(frame))
        assertNull("never saved: back to no image", frame.cell(top).bitmap)
    }

    @Test
    fun underLines_noWhiteEdge() {
        val on = frame().ring(0)
        assertNotNull(on.commitFill(top, CENTER_X, CENTER_Y, medium, BLUE))
        val off = frame().ring(0)
        assertNotNull(off.commitFill(top, CENTER_X, CENTER_Y, medium.copy(underLines = false), BLUE))
        // From the middle of the ring to the middle of its left line: never lighter than the color, with the color
        // under the line; lighter, with white between, without.
        val shownOn = on.shown()
        val shownOff = off.shown()
        val lightestOn = (LEFT.toInt()..CENTER_X).maxOf { Color.red(shownOn.getPixel(it, CENTER_Y)) }
        val lightestOff = (LEFT.toInt()..CENTER_X).maxOf { Color.red(shownOff.getPixel(it, CENTER_Y)) }
        assertTrue("on: lightest red $lightestOn", lightestOn <= Color.red(BLUE))
        assertTrue("off: lightest red $lightestOff", lightestOff > Color.red(BLUE) + WHITE_EDGE)
    }

    @Test
    fun underLines_neverCoverALineOfAnotherLayer() {
        // The ring on the bottom layer, the fill on the top one.
        val frame = frame().ring(0, layer = bottom)
        assertNotNull(frame.commitFill(top, CENTER_X, CENTER_Y, medium, BLUE))
        val line = LEFT.toInt()
        assertEquals("top layer clear over the line", 0, Color.alpha(frame.image(top).getPixel(line, CENTER_Y)))
        assertEquals("the line shows", INK, frame.shown().getPixel(line, CENTER_Y))
    }

    @Test
    fun sameColorAgain_null() {
        val frame = frame().ring(0)
        assertNotNull(frame.commitFill(top, CENTER_X, CENTER_Y, medium, GREEN))
        assertNull("nothing changes", frame.commitFill(top, CENTER_X, CENTER_Y, medium, GREEN))
        // Control: another color changes it again.
        assertNotNull(frame.commitFill(top, CENTER_X, CENTER_Y, medium, BLUE))
    }

    @Test
    fun outsideOrNoLayer_null() {
        val frame = frame().ring(0)
        assertNull(frame.commitFill(top, -1, 10, medium, GREEN))
        assertNull(frame.commitFill(top, 10, HEIGHT, medium, GREEN))
        assertNull(frame.commitFill(LayerId("00000000-0000-0000-0002-000000000009"), 10, 10, medium, GREEN))
        assertFalse(frame.cell(top).edited)
        // Control: the same frame takes a tap inside the canvas, on that layer.
        assertNotNull(frame.commitFill(top, 10, 10, medium, GREEN))
        assertTrue(frame.cell(top).edited)
    }

    @Test
    fun colorIsMadeOpaque() {
        val frame = frame()
        assertNotNull(frame.commitFill(top, 10, 10, medium, GREEN and 0x00FFFFFF))
        assertEquals(GREEN, frame.image(top).getPixel(10, 10))
    }

    private companion object {
        const val WIDTH = 200
        const val HEIGHT = 400
        const val LINE_PX = 4f
        const val LEFT = 40.5f
        const val TOP = 100.5f
        const val RIGHT = 160.5f
        const val BOTTOM = 300.5f
        const val CENTER_X = 100
        const val CENTER_Y = 200
        const val INK = 0xFF1E1E24.toInt()
        const val GREEN = 0xFF30A46C.toInt()
        const val BLUE = 0xFF3E63DD.toInt()
        const val RED = 0xFFE5484D.toInt()

        /** How much lighter than the color a white edge is, at least. */
        const val WHITE_EDGE = 40
    }
}
