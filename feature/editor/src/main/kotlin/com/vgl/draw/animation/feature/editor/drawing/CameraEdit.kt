package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.PointF
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.render.cameraAt
import kotlin.math.cos
import kotlin.math.sin

/*
 * The virtual camera of a frame as the camera tool changes it (spec editor, KB-15; plan T-037). A key says how the
 * scene moves on the frame: `cameraMatrix` of :core:project zooms and turns around the center, then moves.
 */

/** The ranges of the "Camera" sheet, also of the fingers. */
object CameraLimits {
    val zoomPercents = 50..300
    val degrees = -180..180
    const val PERCENT = 100f

    /** How far the scene goes, in frames, per unit of zoom: half the scene. */
    const val PAN_PER_ZOOM = 0.5f
}

/**
 * This key brought into [CameraLimits] for a frame of [width] x [height]. The pan is limited along the sides of the
 * scene, turned with it: whatever the rotation, the center of the frame stays on the scene, and every edge of the scene
 * can be brought there.
 */
fun CameraKey.limited(width: Int, height: Int): CameraKey {
    val limitedZoom = zoom.coerceIn(
        CameraLimits.zoomPercents.first / CameraLimits.PERCENT,
        CameraLimits.zoomPercents.last / CameraLimits.PERCENT,
    )
    val degrees = rotationDegrees.coerceIn(
        CameraLimits.degrees.first.toFloat(),
        CameraLimits.degrees.last.toFloat(),
    )
    val reachX = limitedZoom * CameraLimits.PAN_PER_ZOOM * width
    val reachY = limitedZoom * CameraLimits.PAN_PER_ZOOM * height
    val along = turned(panX * width, panY * height, -degrees)
    val inside = PointF(along.x.coerceIn(-reachX, reachX), along.y.coerceIn(-reachY, reachY))
    // Inside already: the pan as it is, not turned there and back, which would change its last digits.
    val pan = if (inside == along) {
        PointF(panX, panY)
    } else {
        turned(inside.x, inside.y, degrees).let { PointF(it.x / width, it.y / height) }
    }
    return CameraKey(panX = pan.x, panY = pan.y, zoom = limitedZoom, rotationDegrees = degrees)
}

/** The vector ([x], [y]) turned by [degrees], clockwise on screen. */
private fun turned(x: Float, y: Float, degrees: Float): PointF {
    val radians = Math.toRadians(degrees.toDouble())
    val cos = cos(radians).toFloat()
    val sin = sin(radians).toFloat()
    return PointF(x * cos - y * sin, x * sin + y * cos)
}

/**
 * Fingers moved over a frame of [width] x [height]: their middle was at [centroid] and went by [pan], in pixels of the
 * frame, while they zoomed by [zoomBy] and turned by [turnBy] degrees. The point of the scene under them stays under
 * them, as long as [CameraLimits] allow. One finger only pans.
 */
fun CameraKey.movedBy(
    centroid: PointF,
    pan: PointF,
    zoomBy: Float,
    turnBy: Float,
    width: Int,
    height: Int,
): CameraKey {
    val after = copy(zoom = zoom * zoomBy, rotationDegrees = rotationDegrees + turnBy).limited(width, height)
    val centerX = width / 2f
    val centerY = height / 2f
    // From where the center of the scene is to the fingers, before; the same vector zoomed and turned, after.
    val scale = after.zoom / zoom
    val held = turned(
        (centroid.x - centerX - panX * width) * scale,
        (centroid.y - centerY - panY * height) * scale,
        after.rotationDegrees - rotationDegrees,
    )
    return after.copy(
        panX = (centroid.x + pan.x - centerX - held.x) / width,
        panY = (centroid.y + pan.y - centerY - held.y) / height,
    ).limited(width, height)
}

/** The camera of frame [frameIndex] with the camera on, whether it is or not: what an edit of the frame starts from. */
fun cameraWhenOn(project: Project, frameIndex: Int): CameraKey =
    cameraAt(project.copy(camera = CameraSettings(enabled = true)), frameIndex)

/** [frames] with [key] set on frame [id]. */
fun withCameraKey(frames: List<Frame>, id: FrameId, key: CameraKey): List<Frame> =
    frames.map { if (it.id == id) it.copy(cameraKey = key) else it }
