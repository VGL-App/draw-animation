package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import kotlin.math.abs
import kotlin.math.atan2
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The eight brushes, the stabilizer and the pressure (plan T-022, section 4; spec editor, KB-2): a frame of 200 x 400
 * pixels with two layers, as `StrokeStepTest`. NATIVE graphics: strokes are drawn into real bitmaps.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class BrushesTest {
    private val frameId = FrameId("00000000-0000-0000-0001-000000000001")
    private val bottom = LayerId("00000000-0000-0000-0002-000000000001")
    private val top = LayerId("00000000-0000-0000-0002-000000000002")

    private fun frame() = FrameContent(
        frameId = frameId,
        width = WIDTH,
        height = HEIGHT,
        background = FrameBackground.Solid(Color.WHITE),
        layers = listOf(LayerCell(bottom, visible = true, null), LayerCell(top, visible = true, null)),
    )

    /** A frame whose two layers hold a stroke of pencil 8 along x = 60, as a frame just read. */
    private fun inked(): FrameContent {
        val frame = frame()
        val line = Stroke(spec(BrushKind.PENCIL, 8f), listOf(point(60f, 20f), point(60f, 380f)))
        assertTrue(frame.commit(bottom, line))
        assertTrue(frame.commit(top, line))
        frame.layers.forEach { it.edited = false }
        return frame
    }

    private fun spec(kind: BrushKind, size: Float = 24f) = BrushSpec(kind, size, INK, opacityPercent = 100)

    private fun point(x: Float, y: Float, pressure: Float = 1f) = StrokePoint(x, y, pressure)

    /** From (20, 100) to (180, 100) through (100, 100). */
    private fun across(brush: BrushSpec) = Stroke(brush, listOf(point(20f, 100f), point(100f, 100f), point(180f, 100f)))

    /** [stroke] drawn alone into an empty image of the frame's size. */
    private fun drawn(stroke: Stroke): Bitmap {
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        StrokeRasterizer.draw(Canvas(image), stroke)
        return image
    }

    private fun alpha(image: Bitmap, x: Int, y: Int): Int = Color.alpha(image.getPixel(x, y))

    private fun FrameContent.topCell(): LayerCell = layers.first { it.layerId == top }

    @Test
    fun everyBrush_drawsItsOwnShape() {
        val images = BrushKind.entries.associateWith { drawn(across(spec(it))) }
        fun at(kind: BrushKind, y: Int) = alpha(images.getValue(kind), 100, y)

        for (kind in listOf(BrushKind.PENCIL, BrushKind.INK)) {
            assertEquals("$kind center", 255, at(kind, 100))
            assertEquals("$kind at the edge", 255, at(kind, 111))
            assertEquals("$kind beyond the edge", 0, at(kind, 118))
        }
        assertTrue("marker center ${at(BrushKind.MARKER, 100)}", abs(at(BrushKind.MARKER, 100) - 153) <= 1)
        assertEquals("marker beyond the edge", 0, at(BrushKind.MARKER, 118))
        assertTrue("airbrush center ${at(BrushKind.AIRBRUSH, 100)}", at(BrushKind.AIRBRUSH, 100) in 40..100)
        assertTrue("airbrush beyond the edge ${at(BrushKind.AIRBRUSH, 118)}", at(BrushKind.AIRBRUSH, 118) in 1..60)
        assertEquals("soft center", 255, at(BrushKind.SOFT, 100))
        assertTrue("soft beyond the edge ${at(BrushKind.SOFT, 118)}", at(BrushKind.SOFT, 118) in 1..254)
        val pixel = images.getValue(BrushKind.PIXEL)
        val partial = (0 until WIDTH).flatMap { x -> (0 until HEIGHT).map { y -> alpha(pixel, x, y) } }
            .filter { it != 0 && it != 255 }
        assertTrue("pixel: no pixel half covered, found ${partial.size}", partial.isEmpty())
        assertTrue("pixel draws", alpha(pixel, 100, 100) == 255)

        // The flat tip held at 45 degrees: thin along "\", thick along "/".
        val calligraphy = spec(BrushKind.CALLIGRAPHY)
        val along = drawn(Stroke(calligraphy, listOf(point(20f, 20f), point(100f, 100f), point(180f, 180f))))
        val across = drawn(Stroke(calligraphy, listOf(point(180f, 20f), point(100f, 100f), point(20f, 180f))))
        fun widthOnRow(image: Bitmap) = (0 until WIDTH).count { alpha(image, it, 100) > 0 }
        assertTrue(
            "calligraphy: along ${widthOnRow(along)} px, across ${widthOnRow(across)} px",
            widthOnRow(across) - widthOnRow(along) >= 8,
        )

        val chalk = images.getValue(BrushKind.CHALK)
        val chalkAlphas = (20..180).map { alpha(chalk, it, 100) }.filter { it > 0 }.toSet()
        assertTrue("chalk: alphas along the stroke $chalkAlphas", chalkAlphas.size >= 2)

        // Control: the eight brushes draw eight different images. Pencil and ink differ by how thin a light stylus
        // makes them, so this stroke follows the pressure and is light in the middle.
        val list = BrushKind.entries.map { kind ->
            val light = listOf(point(20f, 100f, 1f), point(100f, 100f, 0.3f), point(180f, 100f, 1f))
            drawn(Stroke(spec(kind).copy(pressure = true), light))
        }
        for (i in list.indices) {
            for (j in i + 1 until list.size) {
                assertFalse("${BrushKind.entries[i]} and ${BrushKind.entries[j]} differ", list[i].sameAs(list[j]))
            }
        }
    }

    @Test
    fun proBrushes_drawTheirOwnShape() {
        val images = BrushKind.entries.associateWith { drawn(across(spec(it))) }
        fun at(kind: BrushKind, y: Int) = alpha(images.getValue(kind), 100, y)
        fun column(kind: BrushKind) = (0 until HEIGHT).count { alpha(images.getValue(kind), 100, it) > 0 }
        fun alphasAlong(kind: BrushKind) = (20..180).map { alpha(images.getValue(kind), it, 100) }.filter { it > 0 }
            .toSet()
        val watercolor = at(BrushKind.WATERCOLOR, 100)
        assertTrue("watercolor center $watercolor", watercolor < at(BrushKind.PENCIL, 100))
        // Its blur is 0.15 of the size: the edge fades from 0 to the center's alpha around y = 112, half the size out.
        assertTrue(
            "watercolor soft edge ${at(BrushKind.WATERCOLOR, 112)}",
            at(BrushKind.WATERCOLOR, 112) in 1 until watercolor,
        )
        assertTrue("glow center ${at(BrushKind.GLOW, 100)}", at(BrushKind.GLOW, 100) < at(BrushKind.PENCIL, 100))
        assertTrue(
            "glow edge wider than soft: ${column(BrushKind.GLOW)} px, soft ${column(BrushKind.SOFT)} px",
            column(BrushKind.GLOW) > column(BrushKind.SOFT),
        )
        assertTrue("grain alphas ${alphasAlong(BrushKind.GRAIN)}", alphasAlong(BrushKind.GRAIN).size >= 2)
        assertTrue("spray center ${at(BrushKind.SPRAY, 100)}", at(BrushKind.SPRAY, 100) < at(BrushKind.PENCIL, 100))
        assertTrue("spray alphas ${alphasAlong(BrushKind.SPRAY)}", alphasAlong(BrushKind.SPRAY).size >= 2)
        assertTrue("spray beyond the edge ${at(BrushKind.SPRAY, 118)}", at(BrushKind.SPRAY, 118) > 0)
    }

    @Test
    fun everyBrush_undoRestores_redoRepeats() {
        for (kind in BrushKind.entries) {
            val frame = inked()
            val before = checkNotNull(frame.topCell().bitmap).copy(Bitmap.Config.ARGB_8888, false)
            val brush = spec(kind).copy(opacityPercent = 60, pressure = true)
            val stroke = Stroke(
                brush,
                listOf(point(20f, 100f, 0.2f), point(60f, 140f, 0.6f), point(100f, 100f, 1f), point(180f, 160f, 0.4f)),
            )
            val step = frame.commitStep(top, stroke)
            assertNotNull("$kind: a step", step)
            val after = checkNotNull(frame.topCell().bitmap).copy(Bitmap.Config.ARGB_8888, false)
            assertFalse("$kind changed the cell", after.sameAs(before))

            assertTrue("$kind undo", checkNotNull(step).undo(frame))
            assertTrue("$kind: undo gives the pixels before", before.sameAs(frame.topCell().bitmap))
            assertTrue("$kind redo", step.redo(frame))
            assertTrue("$kind: redo gives the same pixels", after.sameAs(frame.topCell().bitmap))
        }
    }

    @Test
    fun reach_coversBlurAndCorners() {
        assertEquals(4f, spec(BrushKind.PENCIL, 8f).reachPx(), 0.001f)
        assertEquals(24f, spec(BrushKind.SOFT).reachPx(), 0.001f)
        assertEquals(36f, spec(BrushKind.AIRBRUSH).reachPx(), 0.001f)
        assertEquals(12f * 1.42f, spec(BrushKind.CALLIGRAPHY).reachPx(), 0.01f)
        assertEquals(12f * 1.42f, spec(BrushKind.MARKER).reachPx(), 0.01f)
        assertEquals(12f, EditorBrushDefaults.eraser(24f).reachPx(), 0.001f)
    }

    @Test
    fun bounds_addsPatchMargin() {
        val soft = Stroke(spec(BrushKind.SOFT), listOf(point(100f, 100f)))
        assertEquals(Rect(74, 74, 126, 126), soft.bounds(WIDTH, HEIGHT))
        val pencil = Stroke(spec(BrushKind.PENCIL, 8f), listOf(point(100f, 100f)))
        assertEquals(Rect(94, 94, 106, 106), pencil.bounds(WIDTH, HEIGHT))
    }

    @Test
    fun softStroke_nothingOutsideBounds() {
        val stroke =
            Stroke(spec(BrushKind.AIRBRUSH, 40f), listOf(point(60f, 200f), point(100f, 210f), point(140f, 200f)))
        val image = drawn(stroke)
        val box = stroke.bounds(WIDTH, HEIGHT)
        var outside = 0
        var beyondHalfWidth = 0
        for (x in 0 until WIDTH) {
            for (y in 0 until HEIGHT) {
                if (alpha(image, x, y) == 0) continue
                if (!box.contains(x, y)) outside++
                if (x < 40 || x >= 160 || y < 180 || y >= 230) beyondHalfWidth++
            }
        }
        assertEquals("pixels outside the bounds", 0, outside)
        // Control: the soft edge reaches past half the size around the points, so the reach has to count it.
        assertTrue("pixels past half the size: $beyondHalfWidth", beyondHalfWidth > 0)
    }

    @Test
    fun pressure_changesWidthOnlyWhenOn() {
        val points = (2..18).map { i -> point(i * 10f, 100f, if (i * 10 < 100) 0.2f else 1f) }
        val ink = spec(BrushKind.INK)
        val on = drawn(Stroke(ink.copy(pressure = true), points))
        assertEquals("light part, 10 px from the middle", 0, alpha(on, 50, 110))
        assertEquals("strong part, 10 px from the middle", 255, alpha(on, 150, 110))
        val off = drawn(Stroke(ink.copy(pressure = false), points))
        assertEquals("off: light part as wide", 255, alpha(off, 50, 110))
        assertEquals("off: strong part", 255, alpha(off, 150, 110))
    }

    @Test
    fun pointerPressure_onlyStylus() {
        assertEquals(1f, pointerPressure(stylus = false, pressure = 0.3f), 0f)
        assertEquals(0.3f, pointerPressure(stylus = true, pressure = 0.3f), 0f)
        assertEquals(1f, pointerPressure(stylus = true, pressure = 1.7f), 0f)
    }

    /** The sum of the turns, in radians, from one segment to the next. */
    private fun turning(points: List<StrokePoint>): Double = points.zipWithNext { a, b -> atan2(b.y - a.y, b.x - a.x) }
        .zipWithNext { a, b -> abs(b - a).toDouble() }
        .sum()

    @Test
    fun stabilizer_reducesTurning() {
        val zigzag = (0..20).map { point(it * 10f, if (it % 2 == 0) 95f else 105f, pressure = it / 20f) }
        assertTrue("0 % gives the same list", stabilize(zigzag, 0) === zigzag)
        val at30 = stabilize(zigzag, 30)
        val at100 = stabilize(zigzag, 100)
        for (smoothed in listOf(at30, at100)) {
            assertEquals(zigzag.size, smoothed.size)
            assertEquals(zigzag.first(), smoothed.first())
            assertEquals(zigzag.last(), smoothed.last())
            assertEquals(zigzag.map { it.pressure }, smoothed.map { it.pressure })
        }
        assertTrue("30 % turns less: ${turning(at30)} < ${turning(zigzag)}", turning(at30) < turning(zigzag))
        assertTrue("100 % turns less than 30 %", turning(at100) < turning(at30))
        assertTrue("100 % turns less than half", turning(at100) < turning(zigzag) / 2)
    }

    @Test
    fun stabilizer_changesDrawnStroke() {
        val zigzag = (0..16).map { point(20f + it * 10f, if (it % 2 == 0) 70f else 130f) }
        val pencil = spec(BrushKind.PENCIL, 4f)
        val raw = drawn(Stroke(pencil, zigzag))
        assertEquals("0 %: the bend at x = 100 reaches y = 85", 255, alpha(raw, 100, 85))
        val smooth = drawn(Stroke(pencil.copy(stabilizerPercent = 100), zigzag))
        assertEquals("100 %: the stroke stays near the middle", 0, alpha(smooth, 100, 85))
    }

    /**
     * The stroke of the screen before the user changes anything (pencil 8, stabilizer 30 %, pressure on, finger
     * pressure 1) gives on a straight line the same pixels as the pencil of T-019.
     */
    @Test
    fun defaultStroke_straightLine_samePixelsAsPencilBefore() {
        val pencil = BrushSpec(BrushKind.PENCIL, 8f, INK, opacityPercent = 100)
        val line = listOf(point(20f, 100f), point(60f, 100f), point(100f, 100f), point(180f, 100f))
        val before = drawn(Stroke(pencil, line))
        val now = drawn(Stroke(pencil.copy(stabilizerPercent = 30, pressure = true), line))
        assertTrue("same pixels", before.sameAs(now))
        // Control: a bent line does move under the stabilizer.
        val bent = listOf(point(20f, 100f), point(60f, 160f), point(100f, 100f), point(180f, 100f))
        assertFalse(drawn(Stroke(pencil, bent)).sameAs(drawn(Stroke(pencil.copy(stabilizerPercent = 30), bent))))
    }

    private companion object {
        const val WIDTH = 200
        const val HEIGHT = 400
        const val INK = 0xFF2F6FE0.toInt()
    }
}
