package com.vgl.draw.animation.feature.editor.drawing

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size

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
    @Suppress("UNUSED_PARAMETER")
    fun translation(box: Size): Offset = Offset.Zero

    /** The place on the canvas, in pixels of `box`, under [point] of the work area. */
    @Suppress("UNUSED_PARAMETER")
    fun toBox(point: Offset, area: Size, box: Size): Offset = Offset.Zero

    /** Two fingers moved: [centroid] is where their middle was, [pan] how far it went. */
    @Suppress("UNUSED_PARAMETER")
    fun transformedBy(
        centroid: Offset,
        pan: Offset,
        zoom: Float,
        rotation: Float,
        area: Size,
        box: Size,
    ): CanvasViewport = this

    /** The fingers left: a canvas almost straight becomes straight. */
    fun settled(): CanvasViewport = this

    companion object {
        const val MIN_SCALE = 0.5f
        const val MAX_SCALE = 8f
        const val SNAP_DEGREES = 5f

        val Saver: Saver<CanvasViewport, Any> = listSaver(
            save = { listOf(it.focusX, it.focusY, it.scale, it.rotationDegrees) },
            restore = { CanvasViewport() },
        )
    }
}
