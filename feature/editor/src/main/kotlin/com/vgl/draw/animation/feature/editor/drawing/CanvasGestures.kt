package com.vgl.draw.animation.feature.editor.drawing

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputScope

/** What the fingers do on the work area. Every [onStrokeStart] is followed by one [onStrokeEnd] or [onStrokeCancel]. */
internal interface CanvasGestureListener {
    fun onStrokeStart(position: Offset, pressure: Float)
    fun onStrokeMove(position: Offset, pressure: Float)
    fun onStrokeEnd()
    fun onStrokeCancel()
    fun onTransform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float)
    fun onTransformEnd()
}

/**
 * One finger draws when [drawEnabled]; two fingers move, zoom and rotate, and drop the stroke begun by the first one.
 * After two fingers nothing is drawn until every finger is up. The system taking the touch away (a call, the back
 * gesture) and this block being cancelled (another frame or tool, the screen going away) drop the stroke too.
 */
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter", "RedundantSuspendModifier")
internal suspend fun PointerInputScope.detectCanvasGestures(drawEnabled: Boolean, listener: CanvasGestureListener) {
    // Written after the tests (plan T-019, section 3.1).
}
