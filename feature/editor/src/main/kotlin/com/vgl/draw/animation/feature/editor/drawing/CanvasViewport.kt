package com.vgl.draw.animation.feature.editor.drawing

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin

/**
 * How the canvas sits in the work area. ([focusX], [focusY]) is the point of the canvas, as a fraction of its size, at
 * the center of the work area: kept on the canvas, so the canvas can never be lost, and the same after a rotation of
 * the device. [rotationDegrees] is clockwise on screen.
 *
 * `area` is the size of the work area and `box` the size of the canvas on screen at scale 1, both in screen pixels.
 */
data class CanvasViewport(
    val focusX: Float = 0.5f,
    val focusY: Float = 0.5f,
    val scale: Float = 1f,
    val rotationDegrees: Float = 0f,
) {
    /** Where `graphicsLayer` moves the center of the canvas, from the center of the work area. */
    fun translation(box: Size): Offset =
        Offset((0.5f - focusX) * box.width, (0.5f - focusY) * box.height).rotated(rotationDegrees) * scale

    /** The place on the canvas, in pixels of `box`, under [point] of the work area. */
    fun toBox(point: Offset, area: Size, box: Size): Offset =
        (point - area.center).rotated(-rotationDegrees) / scale + Offset(focusX * box.width, focusY * box.height)

    /** Two fingers moved: [centroid] is where their middle was, [pan] how far it went. */
    fun transformedBy(
        centroid: Offset,
        pan: Offset,
        zoom: Float,
        rotation: Float,
        area: Size,
        box: Size,
    ): CanvasViewport {
        // A window too low for any canvas: dividing by its size would lose the viewport for good.
        if (box.isEmpty()) return this
        val held = toBox(centroid, area, box)
        val newScale = (scale * zoom).coerceIn(MIN_SCALE, MAX_SCALE)
        val newRotation = (rotationDegrees + rotation).mod(FULL_TURN)
        val focus = held - (centroid + pan - area.center).rotated(-newRotation) / newScale
        return CanvasViewport(
            focusX = (focus.x / box.width).coerceIn(0f, 1f),
            focusY = (focus.y / box.height).coerceIn(0f, 1f),
            scale = newScale,
            rotationDegrees = newRotation,
        )
    }

    /** The fingers left: a canvas almost straight becomes straight. */
    fun settled(): CanvasViewport {
        val quarter = round(rotationDegrees / QUARTER_TURN) * QUARTER_TURN
        return if (abs(rotationDegrees - quarter) <= SNAP_DEGREES) {
            copy(rotationDegrees = quarter.mod(FULL_TURN))
        } else {
            this
        }
    }

    companion object {
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 8f
        const val SNAP_DEGREES = 5f
        private const val QUARTER_TURN = 90f
        private const val FULL_TURN = 360f

        val Saver: Saver<CanvasViewport, Any> = listSaver(
            save = { listOf(it.focusX, it.focusY, it.scale, it.rotationDegrees) },
            restore = { CanvasViewport(it[0], it[1], it[2], it[3]) },
        )
    }
}

private fun Offset.rotated(degrees: Float): Offset {
    val radians = Math.toRadians(degrees.toDouble())
    val cos = cos(radians).toFloat()
    val sin = sin(radians).toFloat()
    return Offset(x * cos - y * sin, x * sin + y * cos)
}
