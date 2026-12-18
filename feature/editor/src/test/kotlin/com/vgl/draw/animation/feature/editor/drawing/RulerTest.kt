package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The ruler of the menu of "more" (plan T-026, section 4; spec editor, KB-5, criterion 5): where a finger lands on it,
 * how it moves and turns, and how the points of a stroke land on its near edge. A canvas 1080 pixels wide: the ruler
 * is 1200 long and 120 thick. NATIVE graphics for the stroke drawn into a real frame.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RulerTest {
    private val flat = Ruler(540f, 960f, 0f)

    private fun point(x: Float, y: Float, pressure: Float = 1f) = StrokePoint(x, y, pressure)

    private val three = listOf(point(100f, 800f, 0.5f), point(500f, 830f, 1f), point(900f, 790f, 0.7f))

    @Test
    fun size_followsCanvasWidth() {
        assertEquals(1200f, Ruler.length(WIDTH), 0.01f)
        assertEquals(120f, Ruler.thickness(WIDTH), 0.01f)
    }

    @Test
    fun snap_pointsOnNearEdge_keepPressure() {
        val snapped = flat.snap(three, WIDTH)
        assertEquals(3, snapped.size)
        snapped.zip(three).forEach { (after, before) ->
            assertEquals("on the top edge", 900f, after.y, 0.01f)
            assertEquals("x kept", before.x, after.x, 0.01f)
            assertEquals("pressure kept", before.pressure, after.pressure, 0f)
        }
    }

    @Test
    fun snap_firstPointBelow_usesBottomEdge() {
        val below = listOf(point(100f, 1100f), point(500f, 900f), point(900f, 1200f))
        flat.snap(below, WIDTH).forEach { assertEquals("on the bottom edge", 1020f, it.y, 0.01f) }
    }

    @Test
    fun snap_angled_pointsOnLine() {
        val angled = Ruler(540f, 960f, 18f)
        val snapped = angled.snap(three, WIDTH)
        val radians = Math.toRadians(18.0)
        // The unit vector across the ruler.
        val nx = -sin(radians).toFloat()
        val ny = cos(radians).toFloat()
        snapped.forEach {
            val across = (it.x - 540f) * nx + (it.y - 960f) * ny
            assertEquals("60 px from the middle line", 60f, abs(across), 0.01f)
        }
        val sides = snapped.map { (it.x - 540f) * nx + (it.y - 960f) * ny }
        assertTrue("one edge only: $sides", sides.all { it < 0f } || sides.all { it > 0f })
    }

    @Test
    fun hit_middleMoves_endsRotate_outsideNone() {
        assertEquals(RulerHit.MOVE, flat.hit(540f, 960f, WIDTH, HEIGHT))
        assertEquals(RulerHit.MOVE, flat.hit(880f, 1010f, WIDTH, HEIGHT))
        assertEquals("u = 530 > 360", RulerHit.ROTATE, flat.hit(1070f, 960f, WIDTH, HEIGHT))
        assertEquals(RulerHit.ROTATE, flat.hit(0f, 960f, WIDTH, HEIGHT))
        assertEquals("beside the ruler", RulerHit.NONE, flat.hit(540f, 1100f, WIDTH, HEIGHT))
        assertEquals("past its end", RulerHit.NONE, flat.hit(1200f, 960f, WIDTH, HEIGHT))
    }

    @Test
    fun hit_cutPartBesideCanvas_none() {
        // The band reaches from x = -60 to 1140; the canvas shows it from 0 to 1080 only.
        assertEquals("right of the canvas", RulerHit.NONE, flat.hit(1100f, 960f, WIDTH, HEIGHT))
        assertEquals("left of the canvas", RulerHit.NONE, flat.hit(-30f, 960f, WIDTH, HEIGHT))
        val low = Ruler(540f, 1900f, 0f)
        assertEquals("below the canvas", RulerHit.NONE, low.hit(540f, 1940f, WIDTH, HEIGHT))
        // Control: the same band on the canvas.
        assertEquals(RulerHit.MOVE, low.hit(540f, 1880f, WIDTH, HEIGHT))
    }

    @Test
    fun moved_addsOffset() {
        assertEquals(Ruler(640f, 900f, 0f), flat.moved(100f, -60f, WIDTH, HEIGHT))
    }

    @Test
    fun moved_keepsMiddleOnCanvas() {
        assertEquals(Ruler(0f, 1920f, 0f), flat.moved(-1000f, 5000f, WIDTH, HEIGHT))
        assertEquals(Ruler(1080f, 0f, 0f), flat.moved(900f, -2000f, WIDTH, HEIGHT))
    }

    @Test
    fun rotated_turnsAroundCenter() {
        val turned = flat.rotated(1100f, 960f, 540f, 1520f)
        assertEquals(90f, turned.angleDegrees, 0.01f)
        assertEquals(540f, turned.cx, 0f)
        assertEquals(960f, turned.cy, 0f)
        val back = turned.rotated(540f, 1520f, 1100f, 960f)
        assertEquals("kept in [0, 360)", 0f, back.angleDegrees, 0.01f)
        val left = flat.rotated(1100f, 960f, 540f, 400f)
        assertEquals(270f, left.angleDegrees, 0.01f)
    }

    @Test
    fun default_matchesDesign() {
        val ruler = Ruler.default(WIDTH, 1920)
        assertEquals(491.4f, ruler.cx, 0.01f)
        assertEquals(1478.4f, ruler.cy, 0.01f)
        assertEquals(18f, ruler.angleDegrees, 0f)
    }

    @Test
    fun snappedStroke_drawsOnEdgeOnly() {
        val layer = LayerId("00000000-0000-0000-0002-000000000001")
        val frame = FrameContent(
            frameId = FrameId("00000000-0000-0000-0001-000000000001"),
            width = WIDTH,
            height = 1920,
            background = FrameBackground.Solid(Color.WHITE),
            layers = listOf(LayerCell(layer, visible = true, bitmap = null)),
        )
        val pencil = BrushSpec(BrushKind.PENCIL, 8f, INK, opacityPercent = 100)
        assertNotNull(frame.commitStep(layer, Stroke(pencil, flat.snap(three, WIDTH))))
        val image = checkNotNull(frame.layers.single().bitmap)
        for (x in listOf(120, 500, 880)) {
            assertEquals("ink on the edge at x = $x", INK, image.getPixel(x, 900))
        }
        assertNotEquals("no ink where the finger was", INK, image.getPixel(100, 800))
    }

    private companion object {
        const val WIDTH = 1080
        const val HEIGHT = 1920
        val INK = Color.rgb(20, 40, 200)
    }
}
