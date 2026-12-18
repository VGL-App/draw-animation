package com.vgl.draw.animation.feature.editor

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.feature.editor.drawing.AndroidTextRasterizer
import com.vgl.draw.animation.feature.editor.drawing.CanvasGestureListener
import com.vgl.draw.animation.feature.editor.drawing.CanvasViewport
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.TextRasterizer
import com.vgl.draw.animation.feature.editor.drawing.detectCanvasGestures
import com.vgl.draw.animation.feature.editor.drawing.drawShape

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
    onShape: (FrameId, ShapeDrag) -> Unit = { _, _ -> },
    onTextMove: (Float, Float) -> Unit = { _, _ -> },
    onRulerChange: (Ruler) -> Unit = {},
) {
    var viewport by rememberSaveable(state.project.id.value, stateSaver = CanvasViewport.Saver) {
        mutableStateOf(CanvasViewport())
    }
    var livePoints by remember { mutableStateOf(emptyList<StrokePoint>()) }
    val currentOnStroke by rememberUpdatedState(onStroke)
    val currentOnColorPick by rememberUpdatedState(onColorPick)
    val currentOnFill by rememberUpdatedState(onFill)
    val currentOnShape by rememberUpdatedState(onShape)
    val currentOnTextMove by rememberUpdatedState(onTextMove)
    val context = LocalContext.current
    // Draws the text being typed, with the fonts the "Done" of the sheet draws it with.
    val rasterizer = remember(context) { AndroidTextRasterizer(context) }
    val boxColor = MaterialTheme.colorScheme.secondary
    val frame = state.frame
    val picking = state.eyedropper
    // The fill tool fills where one finger leaves the canvas; it draws no stroke (spec editor, KB-4).
    val filling = !picking && state.tool == EditorTool.FILL
    // The shape tool draws its shape from where one finger lands to where it leaves (spec editor, KB-5).
    val shaping = !picking && state.tool == EditorTool.SHAPE
    // While a text is being typed, one finger anywhere drags it; read at the end of the drag, not as a key of the
    // block: a key that changes would drop the drag under way.
    val texting = !picking && state.tool == EditorTool.TEXT
    val draft by rememberUpdatedState(state.draft)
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
                        } else if (frame != null && shaping && last != null) {
                            val first = livePoints.first()
                            currentOnShape(frame.frameId, ShapeDrag(PointF(first.x, first.y), PointF(last.x, last.y)))
                        } else if (texting && last != null) {
                            val first = livePoints.first()
                            if (draft != null) currentOnTextMove(last.x - first.x, last.y - first.y)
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
                    drawEnabled =
                    frame != null && (picking || filling || shaping || texting || state.strokeSpec() != null),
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
                    val first = livePoints.firstOrNull()
                    val last = livePoints.lastOrNull()
                    val drag = if (first != null && last != null) {
                        ShapeDrag(PointF(first.x, first.y), PointF(last.x, last.y))
                    } else {
                        null
                    }
                    drawFrame(
                        state = state,
                        live = if (spec != null && livePoints.isNotEmpty()) Stroke(spec, livePoints) else null,
                        liveShape = drag.takeIf { shaping },
                        textDrag = drag.takeIf { texting },
                        rasterizer = rasterizer,
                        boxColor = boxColor,
                    )
                },
        )
    }
}

/**
 * The frame, then over it the shape under the finger ([liveShape]) and the text being typed, moved by [textDrag]
 * while it is dragged, in its dashed box of [boxColor].
 */
private fun DrawScope.drawFrame(
    state: EditorUiState.Ready,
    live: Stroke?,
    liveShape: ShapeDrag?,
    textDrag: ShapeDrag?,
    rasterizer: TextRasterizer,
    boxColor: Color,
) {
    val frame = state.frame ?: return
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        val saved = canvas.save()
        val scale = size.width / frame.width
        canvas.scale(scale, size.height / frame.height)
        val eraseAll = state.tool == EditorTool.ERASER && state.eraser.allLayers
        frame.draw(canvas, state.activeLayerId, live, eraseAll)
        if (liveShape != null && !liveShape.tooShort) canvas.drawShape(state.shapeSpec(), liveShape)
        val draft = state.draft
        if (draft != null) {
            val center = PointF(
                draft.x + (textDrag?.let { d -> d.end.x - d.start.x } ?: 0f),
                draft.y + (textDrag?.let { d -> d.end.y - d.start.y } ?: 0f),
            )
            val spec = state.textSpec()
            val box = if (spec != null) {
                rasterizer.draw(canvas, spec, center)
                rasterizer.bounds(spec, center)
            } else {
                emptyBox(center, TextBoxEmpty.toPx() / scale)
            }
            canvas.drawRect(
                android.graphics.RectF(box),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = TextBoxLine.toPx() / scale
                    color = boxColor.toArgb()
                    val dash = TextBoxDash.toPx() / scale
                    pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
                },
            )
        }
        canvas.restoreToCount(saved)
    }
}

/** The box of a text with nothing typed yet: [side] pixels of the canvas around its middle. */
private fun emptyBox(center: PointF, side: Float): Rect = Rect(
    (center.x - side / 2f).toInt(),
    (center.y - side / 2f).toInt(),
    (center.x + side / 2f).toInt(),
    (center.y + side / 2f).toInt(),
)

// The dashed box of the text being typed (design/context/EditorScreen_tool-text_light.md): 1.5 dp in secondary.
private val TextBoxLine = 1.5.dp
private val TextBoxDash = 4.dp
private val TextBoxEmpty = 48.dp
