package com.vgl.draw.animation.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.toSize
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.feature.editor.drawing.CanvasGestureListener
import com.vgl.draw.animation.feature.editor.drawing.CanvasViewport
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.detectCanvasGestures

/**
 * The canvas in the middle of the work area, [canvasSize] large before the user zooms. The gestures belong to the whole
 * work area, so two fingers may land beside the canvas; a zoomed canvas is cut at the edge of the area.
 *
 * The view of the canvas (where it is, how large, how turned) stays when another frame is chosen and when the device
 * is rotated, and starts again when the project is opened again.
 *
 * While the eyedropper is on, one finger draws nothing: where it leaves the canvas goes to [onColorPick], in pixels of
 * the canvas of the frame. With the fill tool, where one finger leaves the canvas goes to [onFill], the same way.
 */
@Composable
internal fun EditorCanvas(
    state: EditorUiState.Ready,
    canvasSize: DpSize,
    onStroke: (FrameId, Stroke) -> Unit,
    modifier: Modifier = Modifier,
    onColorPick: (FrameId, Float, Float) -> Unit = { _, _, _ -> },
    onFill: (FrameId, Float, Float) -> Unit = { _, _, _ -> },
) {
    var viewport by rememberSaveable(state.project.id.value, stateSaver = CanvasViewport.Saver) {
        mutableStateOf(CanvasViewport())
    }
    var livePoints by remember { mutableStateOf(emptyList<StrokePoint>()) }
    val currentOnStroke by rememberUpdatedState(onStroke)
    val currentOnColorPick by rememberUpdatedState(onColorPick)
    val currentOnFill by rememberUpdatedState(onFill)
    val frame = state.frame
    val picking = state.eyedropper
    // The fill tool fills where one finger leaves the canvas; it draws no stroke (spec editor, KB-4).
    val filling = !picking && state.tool == EditorTool.FILL
    // The brush or eraser of the tool chosen; null for a tool that does not draw with one finger.
    val brush by rememberUpdatedState(state.strokeSpec())
    Box(
        modifier
            .clipToBounds()
            .testTag(EditorTestTags.CANVAS_AREA)
            // Another frame or tool, or the eyedropper, begins a new block, which drops the stroke under way.
            .pointerInput(frame, state.tool, picking, canvasSize) {
                val box = canvasSize.toSize()
                val listener = object : CanvasGestureListener {
                    private fun add(position: Offset, pressure: Float) {
                        if (frame == null) return
                        val place = viewport.toBox(position, size.toSize(), box)
                        livePoints = livePoints + StrokePoint(
                            x = place.x * frame.width / box.width,
                            y = place.y * frame.height / box.height,
                            pressure = pressure,
                        )
                    }

                    override fun onStrokeStart(position: Offset, pressure: Float) = add(position, pressure)

                    override fun onStrokeMove(position: Offset, pressure: Float) = add(position, pressure)

                    override fun onStrokeEnd() {
                        val spec = brush
                        val last = livePoints.lastOrNull()
                        if (frame != null && picking && last != null) {
                            currentOnColorPick(frame.frameId, last.x, last.y)
                        } else if (frame != null && filling && last != null) {
                            currentOnFill(frame.frameId, last.x, last.y)
                        } else if (frame != null && spec != null && livePoints.isNotEmpty()) {
                            currentOnStroke(frame.frameId, Stroke(spec, livePoints))
                        }
                        livePoints = emptyList()
                    }

                    override fun onStrokeCancel() {
                        livePoints = emptyList()
                    }

                    override fun onTransform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float) {
                        viewport = viewport.transformedBy(centroid, pan, zoom, rotation, size.toSize(), box)
                    }

                    override fun onTransformEnd() {
                        viewport = viewport.settled()
                    }
                }
                detectCanvasGestures(
                    drawEnabled = frame != null && (picking || filling || state.strokeSpec() != null),
                    listener,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(canvasSize)
                .graphicsLayer {
                    val translation = viewport.translation(size)
                    translationX = translation.x
                    translationY = translation.y
                    scaleX = viewport.scale
                    scaleY = viewport.scale
                    rotationZ = viewport.rotationDegrees
                }
                .background(state.project.backgroundColor())
                .testTag(EditorTestTags.CANVAS)
                // Reads the whole state: a new revision of the same frame draws again.
                .drawBehind {
                    val spec = brush
                    drawFrame(state, if (spec != null && livePoints.isNotEmpty()) Stroke(spec, livePoints) else null)
                },
        )
    }
}

private fun DrawScope.drawFrame(state: EditorUiState.Ready, live: Stroke?) {
    val frame = state.frame ?: return
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        val saved = canvas.save()
        canvas.scale(size.width / frame.width, size.height / frame.height)
        val eraseAll = state.tool == EditorTool.ERASER && state.eraser.allLayers
        frame.draw(canvas, state.activeLayerId, live, eraseAll)
        canvas.restoreToCount(saved)
    }
}
