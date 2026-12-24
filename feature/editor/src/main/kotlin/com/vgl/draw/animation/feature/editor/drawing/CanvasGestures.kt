package com.vgl.draw.animation.feature.editor.drawing

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed

/** What the fingers do on the work area. Every [onStrokeStart] is followed by one [onStrokeEnd] or [onStrokeCancel]. */
internal interface CanvasGestureListener {
    fun onStrokeStart(position: Offset, pressure: Float)
    fun onStrokeMove(position: Offset, pressure: Float)
    fun onStrokeEnd()
    fun onStrokeCancel()
    fun onTransform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float)

    /** The two fingers left; [takenAway] when they did not leave by themselves. */
    fun onTransformEnd(takenAway: Boolean)
}

/**
 * One finger draws when [drawEnabled]; two fingers move, zoom and rotate, and drop the stroke begun by the first one.
 * After two fingers nothing is drawn until every finger is up. The system taking the touch away (a call, the back
 * gesture) and this block being cancelled (another frame or tool, the screen going away) drop the stroke too.
 */
internal suspend fun PointerInputScope.detectCanvasGestures(drawEnabled: Boolean, listener: CanvasGestureListener) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        var drawing = drawEnabled
        var transformed = false
        // Until every finger left by itself: the block may be cancelled at any point.
        var takenAwayAtEnd = true
        try {
            down.consume()
            if (drawing) listener.onStrokeStart(down.position, pressureOf(down))
            var anyTakenAway = false
            do {
                val event = awaitPointerEvent()
                // An up already consumed here is how Compose reports a touch taken away by the system.
                val takenAway = event.changes.any { it.changedToUpIgnoreConsumed() && it.isConsumed }
                anyTakenAway = anyTakenAway || takenAway
                val pressedCount = event.changes.count { it.pressed }
                if (drawing && (takenAway || event.changes.size > 1)) {
                    drawing = false
                    listener.onStrokeCancel()
                }
                if (drawing) {
                    val change = event.changes.single()
                    change.historical.forEach { listener.onStrokeMove(it.position, pressureOf(change)) }
                    if (change.pressed) {
                        listener.onStrokeMove(change.position, pressureOf(change))
                    } else {
                        drawing = false
                        listener.onStrokeEnd()
                    }
                }
                if (pressedCount > 1) {
                    transformed = true
                    listener.onTransform(
                        centroid = event.calculateCentroid(useCurrent = false),
                        pan = event.calculatePan(),
                        zoom = event.calculateZoom(),
                        rotation = event.calculateRotation(),
                    )
                }
                event.changes.forEach { it.consume() }
            } while (pressedCount > 0)
            takenAwayAtEnd = anyTakenAway
        } finally {
            if (drawing) listener.onStrokeCancel()
            if (transformed) listener.onTransformEnd(takenAwayAtEnd)
        }
    }
}

/** Only a stylus gives its pressure; a finger always 1 ([pointerPressure]). */
private fun pressureOf(change: PointerInputChange): Float =
    pointerPressure(stylus = change.type == PointerType.Stylus, pressure = change.pressure)
