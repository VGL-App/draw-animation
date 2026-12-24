package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.PointF
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.core.project.render.cameraMatrix
import com.vgl.draw.animation.feature.editor.sampleProject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The camera of a frame as the fingers and the sheet change it (plan T-037, section 4; spec editor, KB-15). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraEditTest {
    /** Where the point ([x], [y]) of the scene is on the 1080 x 1920 frame, by the matrix the frame is drawn with. */
    private fun onFrame(key: CameraKey, x: Float, y: Float): PointF {
        val point = floatArrayOf(x, y)
        cameraMatrix(key, 1080, 1920).mapPoints(point)
        return PointF(point[0], point[1])
    }

    /** The point of the scene under ([x], [y]) of the frame. */
    private fun inScene(key: CameraKey, x: Float, y: Float): PointF {
        val inverse = android.graphics.Matrix()
        cameraMatrix(key, 1080, 1920).invert(inverse)
        val point = floatArrayOf(x, y)
        inverse.mapPoints(point)
        return PointF(point[0], point[1])
    }

    @Test
    fun movedBy_oneFinger_onlyPans() {
        val key = CAMERA_ORIGIN.movedBy(PointF(100f, 200f), PointF(108f, -192f), 1f, 0f, 1080, 1920)
        assertEquals(0.1f, key.panX, 1e-4f)
        assertEquals(-0.1f, key.panY, 1e-4f)
        assertEquals(1f, key.zoom, 0f)
        assertEquals(0f, key.rotationDegrees, 0f)
    }

    /** Two fingers: what was under their middle is under it after, from a camera already moved, zoomed and turned. */
    @Test
    fun movedBy_twoFingers_scenePointStaysUnderThem() {
        val before = CameraKey(panX = 0.1f, panY = -0.05f, zoom = 1.3f, rotationDegrees = 20f)
        val held = inScene(before, 300f, 700f)
        val after = before.movedBy(PointF(300f, 700f), PointF(40f, 60f), 1.2f, 15f, 1080, 1920)
        assertEquals(1.56f, after.zoom, 1e-4f)
        assertEquals(35f, after.rotationDegrees, 1e-4f)
        val now = onFrame(after, held.x, held.y)
        assertEquals(340f, now.x, 0.1f)
        assertEquals(760f, now.y, 0.1f)
    }

    @Test
    fun limits_zoomTurnAndPan() {
        // Zoomed past the limit, the scene point still stays under the fingers.
        val zoomed = CAMERA_ORIGIN.movedBy(PointF(640f, 960f), PointF(0f, 0f), 10f, 0f, 1080, 1920)
        assertEquals(3f, zoomed.zoom, 0f)
        assertEquals(640f, onFrame(zoomed, 640f, 960f).x, 0.1f)
        assertEquals(CameraKey(0.25f, -0.25f, 0.5f, 0f), CameraKey(9f, -9f, 0.01f, 0f).limited(1080, 1920))
        assertEquals(CameraKey(-1.5f, 1.5f, 3f, 0f), CameraKey(-9f, 9f, 9f, 0f).limited(1080, 1920))
        val inside = CameraKey(0.2f, 0.1f, 1.2f, -90f)
        assertEquals(inside, inside.limited(1080, 1920))
        assertEquals(180f, inside.copy(rotationDegrees = 500f).limited(1080, 1920).rotationDegrees, 0f)
        assertEquals(-180f, inside.copy(rotationDegrees = -500f).limited(1080, 1920).rotationDegrees, 0f)
    }

    /**
     * At any rotation the middle of the frame is on the scene, however far the fingers go, and the corners of the
     * scene get there.
     */
    @Test
    fun limits_turned_sceneStaysOnTheFrame_cornersReached() {
        for (degrees in listOf(0f, 45f, 90f, -120f, 180f)) {
            for ((x, y) in listOf(0f to 0f, 1080f to 0f, 1080f to 1920f, 0f to 1920f)) {
                val turned = CameraKey(0f, 0f, 3f, degrees)
                // Pulled so that this corner is in the middle: allowed, up to rounding.
                val corner = onFrame(turned, x, y)
                val pan = PointF(540f - corner.x, 960f - corner.y)
                val there = turned.movedBy(PointF(540f, 960f), pan, 1f, 0f, 1080, 1920)
                assertEquals("$degrees: x", 540f, onFrame(there, x, y).x, 1f)
                assertEquals("$degrees: y", 960f, onFrame(there, x, y).y, 1f)
                // Pulled twice as far, that corner still is what is in the middle.
                val far = turned.movedBy(PointF(540f, 960f), PointF(2 * pan.x, 2 * pan.y), 1f, 0f, 1080, 1920)
                val middle = inScene(far, 540f, 960f)
                assertEquals("$degrees: x, too far", x, middle.x, 1f)
                assertEquals("$degrees: y, too far", y, middle.y, 1f)
            }
        }
    }

    @Test
    fun keyOfFrame_startsFromTheCameraThere_alsoWhenOff() {
        val plain = sampleProject(frameCount = 3)
        val keyed = plain.copy(
            frames = withCameraKey(plain.frames, plain.frames[0].id, CameraKey(0f, 0f, 2f, 0f)),
            camera = CameraSettings(enabled = false),
        )
        assertEquals(CAMERA_ORIGIN, cameraWhenOn(plain, 1))
        assertEquals("after the last key: that key", 2f, cameraWhenOn(keyed, 1).zoom, 0f)
        assertEquals(listOf(true, false, false), keyed.frames.map { it.cameraKey != null })
        assertEquals(plain.frames.map { it.id }, keyed.frames.map { it.id })
    }
}
