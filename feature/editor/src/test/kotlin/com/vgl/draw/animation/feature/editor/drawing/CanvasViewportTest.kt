package com.vgl.draw.animation.feature.editor.drawing

import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * [CanvasViewport] alone (plan T-019, section 4): a work area of 1000 x 1600 pixels around a canvas that is 400 x 800
 * at scale 1.
 */
class CanvasViewportTest {
    private val area = Size(1000f, 1600f)
    private val box = Size(400f, 800f)
    private val center = area.center

    private fun assertOffset(message: String, expected: Offset, actual: Offset, tolerance: Float = 0.01f) {
        assertEquals("$message: x of $actual", expected.x, actual.x, tolerance)
        assertEquals("$message: y of $actual", expected.y, actual.y, tolerance)
    }

    @Test
    fun toBox_untouched() {
        val viewport = CanvasViewport()
        assertOffset("center of the area", Offset(200f, 400f), viewport.toBox(center, area, box))
        assertOffset("top left of the canvas", Offset(0f, 0f), viewport.toBox(Offset(300f, 400f), area, box))
    }

    @Test
    fun toBox_zoomedAndRotated() {
        val viewport = CanvasViewport(scale = 2f, rotationDegrees = 90f)
        // The canvas is turned a quarter clockwise: down on screen is right on the canvas, right on screen is up.
        assertOffset("below the center", Offset(220f, 400f), viewport.toBox(center + Offset(0f, 40f), area, box))
        assertOffset("right of the center", Offset(200f, 380f), viewport.toBox(center + Offset(40f, 0f), area, box))
    }

    @Test
    fun transform_keepsPointUnderFingers() {
        val viewport = CanvasViewport(focusX = 0.4f, focusY = 0.6f, scale = 1.5f, rotationDegrees = 20f)
        val centroid = Offset(430f, 700f)
        val pan = Offset(30f, -20f)
        val held = viewport.toBox(centroid, area, box)

        val moved = viewport.transformedBy(centroid, pan, zoom = 1.3f, rotation = 25f, area = area, box = box)
        assertEquals(1.95f, moved.scale, 0.001f)
        assertEquals(45f, moved.rotationDegrees, 0.001f)
        // Control: the viewport really moved, so the point is kept by the new one, not by the old one.
        assertNotEquals(viewport, moved)
        assertOffset("point under the fingers", held, moved.toBox(centroid + pan, area, box))
    }

    @Test
    fun scale_stopsAtLimits() {
        val zoomedIn = CanvasViewport().transformedBy(center, Offset.Zero, zoom = 100f, rotation = 0f, area, box)
        assertEquals(8f, zoomedIn.scale, 0f)
        val zoomedOut = CanvasViewport().transformedBy(center, Offset.Zero, zoom = 0.001f, rotation = 0f, area, box)
        assertEquals(0.5f, zoomedOut.scale, 0f)
    }

    @Test
    fun farPan_keepsCanvasInSight() {
        val far = CanvasViewport().transformedBy(center, Offset(9000f, 0f), zoom = 1f, rotation = 0f, area, box)
        // The left edge of the canvas stops at the center of the area.
        assertOffset("center of the area", Offset(0f, 400f), far.toBox(center, area, box))
        assertOffset("translation", Offset(200f, 0f), far.translation(box))

        // A window too low for any canvas: the viewport stays as it is.
        val viewport = CanvasViewport(focusX = 0.4f, focusY = 0.6f, scale = 1.5f, rotationDegrees = 20f)
        val empty = Size(0f, 0f)
        assertEquals(viewport, viewport.transformedBy(center, Offset(50f, 50f), zoom = 2f, rotation = 10f, area, empty))
    }

    @Test
    fun settled_straightensOnlyNearQuarterTurns() {
        assertEquals(0f, CanvasViewport(rotationDegrees = 356f).settled().rotationDegrees, 0f)
        assertEquals(90f, CanvasViewport(rotationDegrees = 94f).settled().rotationDegrees, 0f)
        assertEquals(30f, CanvasViewport(rotationDegrees = 30f).settled().rotationDegrees, 0f)
        // Only the rotation changes.
        val viewport = CanvasViewport(focusX = 0.4f, focusY = 0.6f, scale = 1.5f, rotationDegrees = 94f)
        assertEquals(viewport.copy(rotationDegrees = 90f), viewport.settled())
    }

    @Test
    fun saver_roundTrips() {
        val viewport = CanvasViewport(focusX = 0.4f, focusY = 0.6f, scale = 1.5f, rotationDegrees = 20f)
        val saved = with(CanvasViewport.Saver) { SaverScope { true }.save(viewport) }
        assertEquals(viewport, saved?.let { CanvasViewport.Saver.restore(it) })
    }
}
