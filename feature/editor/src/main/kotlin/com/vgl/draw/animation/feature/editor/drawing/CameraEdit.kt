package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.PointF
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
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

    /** How far the scene goes, in frames, per unit of zoom: the center of the frame never leaves an upright scene. */
    const val PAN_PER_ZOOM = 0.5f
}

/** This key brought into [CameraLimits]. */
fun CameraKey.limited(width: Int, height: Int): CameraKey {
    return this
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
    return this
}

/** The camera of frame [frameIndex] with the camera on, whether it is or not: what an edit of the frame starts from. */
fun cameraWhenOn(project: Project, frameIndex: Int): CameraKey =
    CAMERA_ORIGIN

/** [frames] with [key] set on frame [id]. */
fun withCameraKey(frames: List<Frame>, id: FrameId, key: CameraKey): List<Frame> =
    frames

/** Whether "Reset camera" changes anything on frame [id]: not when no frame has a key, or this one is at the origin. */
fun canResetCamera(frames: List<Frame>, id: FrameId): Boolean =
    false
