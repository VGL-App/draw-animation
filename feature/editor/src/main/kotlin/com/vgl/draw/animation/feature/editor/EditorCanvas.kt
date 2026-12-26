package com.vgl.draw.animation.feature.editor

import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.RectF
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
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.render.cameraMatrix
import com.vgl.draw.animation.feature.editor.drawing.AndroidTextRasterizer
import com.vgl.draw.animation.feature.editor.drawing.CanvasGestureListener
import com.vgl.draw.animation.feature.editor.drawing.CanvasViewport
import com.vgl.draw.animation.feature.editor.drawing.FloatingSelection
import com.vgl.draw.animation.feature.editor.drawing.ReferencePlacement
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.RulerHit
import com.vgl.draw.animation.feature.editor.drawing.SelectionGrip
import com.vgl.draw.animation.feature.editor.drawing.SelectionMode
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.TextRasterizer
import com.vgl.draw.animation.feature.editor.drawing.afterColor
import com.vgl.draw.animation.feature.editor.drawing.beforeColor
import com.vgl.draw.animation.feature.editor.drawing.detectCanvasGestures
import com.vgl.draw.animation.feature.editor.drawing.dragTransform
import com.vgl.draw.animation.feature.editor.drawing.drawRuler
import com.vgl.draw.animation.feature.editor.drawing.drawShape
import com.vgl.draw.animation.feature.editor.drawing.drawSymmetryAxis
import com.vgl.draw.animation.feature.editor.drawing.hit
import com.vgl.draw.animation.feature.editor.drawing.moved
import com.vgl.draw.animation.feature.editor.drawing.movedBy
import com.vgl.draw.animation.feature.editor.drawing.rotated
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The canvas in the middle of the work area, [canvasSize] large before the user zooms. The gestures belong to the whole
 * work area, so two fingers may land beside the canvas; a zoomed canvas is cut at the edge of the area.
 *
 * The view of the canvas (where it is, how large, how turned) stays when another frame is chosen and when the device
 * is rotated, and starts again when the project is opened again.
 *
 * While the eyedropper is on, one finger draws nothing: where it leaves the canvas goes to [onColorPick], in pixels of
 * the canvas of the frame. With the fill tool, where one finger leaves the canvas goes to [onFill], the same way.
 *
 * With the camera tool the fingers move the scene, not the view: one pans, two pan, zoom and turn, and the frame shows
 * through the camera [onCameraEdit] gives back; [onCameraEnd] once they left, [onCameraCancel] when they were taken
 * away (spec editor, KB-15; plan T-037).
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
    onLasso: (FrameId, List<PointF>) -> Unit = { _, _ -> },
    onSelectionDrag: (FrameId, SelectionGrip, PointF, PointF) -> Unit = { _, _, _, _ -> },
    onSelectionEnd: () -> Unit = {},
    onCameraEdit: (FrameId, CameraKey) -> Unit = { _, _ -> },
    onCameraEnd: () -> Unit = {},
    onCameraCancel: () -> Unit = {},
    onTouch: () -> Unit = {},
) {
    var viewport by rememberSaveable(state.project.id.value, stateSaver = CanvasViewport.Saver) {
        mutableStateOf(CanvasViewport())
    }
    var livePoints by remember { mutableStateOf(emptyList<StrokePoint>()) }
    val currentOnLasso by rememberUpdatedState(onLasso)
    val currentOnSelectionDrag by rememberUpdatedState(onSelectionDrag)
    val currentOnSelectionEnd by rememberUpdatedState(onSelectionEnd)
    // Read when a finger leaves, not a key of the block: a key that changes would drop the drag under way.
    val selection by rememberUpdatedState(state.selection)
    val currentOnCameraEdit by rememberUpdatedState(onCameraEdit)
    val currentOnCameraEnd by rememberUpdatedState(onCameraEnd)
    val currentOnCameraCancel by rememberUpdatedState(onCameraCancel)
    // Where a drag of the camera starts from: read when the finger lands, not a key of the block.
    val cameraKey by rememberUpdatedState(state.cameraKey)
    val currentOnTouch by rememberUpdatedState(onTouch)
    val currentOnStroke by rememberUpdatedState(onStroke)
    val currentOnColorPick by rememberUpdatedState(onColorPick)
    val currentOnFill by rememberUpdatedState(onFill)
    val currentOnShape by rememberUpdatedState(onShape)
    val currentOnTextMove by rememberUpdatedState(onTextMove)
    val context = LocalContext.current
    // Draws the text being typed, with the fonts the "Done" of the sheet draws it with.
    val rasterizer = remember(context) { AndroidTextRasterizer(context) }
    val boxColor = MaterialTheme.colorScheme.secondary
    // The fill of the selection's handles: the design's `canvas`, which stays light in the dark theme.
    val handleColor = AppTheme.colors.canvas
    // The colors of the onion skin unless the project sets its own (plan T-029).
    val onionColors = OnionColors(AppTheme.colors.onionPrevious.toArgb(), AppTheme.colors.onionNext.toArgb())
    val frame = state.frame
    val picking = state.eyedropper
    // The fill tool fills where one finger leaves the canvas; it draws no stroke (spec editor, KB-4).
    val filling = !picking && state.tool == EditorTool.FILL
    // The shape tool draws its shape from where one finger lands to where it leaves (spec editor, KB-5).
    val shaping = !picking && state.tool == EditorTool.SHAPE
    // While a text is being typed, one finger anywhere drags it; read at the end of the drag, not as a key of the
    // block: a key that changes would drop the drag under way.
    val texting = !picking && state.tool == EditorTool.TEXT
    // The selection tool draws a lasso, or drags the selection lifted (spec editor, KB-5; plan T-062).
    val selecting = !picking && state.tool == EditorTool.SELECT
    // While the animation plays nothing is drawn; pinch and pan still move the view (plan T-035).
    // The example of a lesson is watched the same way (plan T-039).
    val playing = state.playback != null || state.lesson?.demoRunning == true
    // Not the step itself: a lesson that arrives while a stroke is drawn leaves the stroke (plan T-071).
    val stepsTaken = state.lesson?.stepsTaken ?: 0
    // The camera tool moves the scene; while the animation plays two fingers move the view, as with any tool.
    val filming = !picking && !playing && state.tool == EditorTool.CAMERA
    val draft by rememberUpdatedState(state.draft)
    // The brush or eraser of the tool chosen; null for a tool that does not draw with one finger.
    val brush by rememberUpdatedState(state.strokeSpec())
    // The ruler as a finger moves or turns it, drawn there until the finger leaves; read, not a key of the block, so a
    // new place of the ruler does not drop a stroke under way.
    var dragRuler by remember { mutableStateOf<Ruler?>(null) }
    val ruler by rememberUpdatedState(state.ruler)
    val currentOnRulerChange by rememberUpdatedState(onRulerChange)
    // Only the brush and the eraser follow the ruler, so only they move or turn it; with another tool a finger on the
    // ruler does that tool's work. Both draw with one finger: the block already takes the finger.
    val guided = !picking && (state.tool == EditorTool.BRUSH || state.tool == EditorTool.ERASER)
    Box(
        modifier
            .clipToBounds()
            .testTag(EditorTestTags.CANVAS_AREA)
            // Another frame or tool, the eyedropper, playback, or the next step of a lesson, begins a new block: the
            // stroke under way drops.
            .pointerInput(frame, state.tool, picking, canvasSize, playing, stepsTaken) {
                val box = canvasSize.toSize()
                val listener = object : CanvasGestureListener {
                    // The drag of the ruler under way: what the finger landed on, where, and the ruler then.
                    private var rulerHit = RulerHit.NONE
                    private var dragStart: StrokePoint? = null
                    private var rulerAtStart: Ruler? = null

                    // The camera drag under way: the camera so far, where the finger landed and where it is.
                    private var filmed: CameraKey? = null
                    private var filmStart: Offset? = null
                    private var filmLast: Offset? = null

                    // Two fingers that did not move the scene yet: what they did since they landed.
                    private var pinchPan = Offset.Zero
                    private var pinchZoom = 1f
                    private var pinchTurn = 0f

                    /** The scene follows the fingers, whose middle went from [from] by [pan] on screen. */
                    private fun film(from: Offset, pan: Offset, zoom: Float, rotation: Float) {
                        if (frame == null) return
                        val start = onCanvas(from, pressure = 1f) ?: return
                        val end = onCanvas(from + pan, pressure = 1f) ?: return
                        val key = (filmed ?: cameraKey).movedBy(
                            centroid = PointF(start.x, start.y),
                            pan = PointF(end.x - start.x, end.y - start.y),
                            zoomBy = zoom,
                            turnBy = rotation,
                            width = frame.width,
                            height = frame.height,
                        )
                        filmed = key
                        currentOnCameraEdit(frame.frameId, key)
                    }

                    /**
                     * Two fingers, once they moved, zoomed or turned more than two fingers put down do: a tap of two
                     * sets no key either. At once when the first finger was already moving the scene.
                     */
                    private fun pinch(centroid: Offset, pan: Offset, zoom: Float, rotation: Float) {
                        if (filmed != null) {
                            film(centroid, pan, zoom, rotation)
                            return
                        }
                        pinchPan += pan
                        pinchZoom *= zoom
                        pinchTurn += rotation
                        val moved = pinchPan.getDistance() > TapSlop.toPx() ||
                            abs(pinchZoom - 1f) > PINCH_SLOP_ZOOM ||
                            abs(pinchTurn) > PINCH_SLOP_DEGREES
                        // Where their middle was when they landed. Not the centroid of the first event: the second
                        // finger lands in it, so it is the place of the first finger only.
                        if (moved) film(centroid + pan - pinchPan, pinchPan, pinchZoom, pinchTurn)
                    }

                    /** One finger, once it went further than a tap does: a tap sets no key. */
                    private fun filmTo(position: Offset) {
                        val start = filmStart ?: return
                        val last = filmLast
                        if (last == null && (position - start).getDistance() <= TapSlop.toPx()) return
                        film(last ?: start, position - (last ?: start), zoom = 1f, rotation = 0f)
                        filmLast = position
                    }

                    private fun onCanvas(position: Offset, pressure: Float): StrokePoint? {
                        if (frame == null) return null
                        val place = viewport.toBox(position, size.toSize(), box)
                        return StrokePoint(
                            x = place.x * frame.width / box.width,
                            y = place.y * frame.height / box.height,
                            pressure = pressure,
                        )
                    }

                    private fun add(position: Offset, pressure: Float) {
                        val point = onCanvas(position, pressure) ?: return
                        livePoints = livePoints + point
                    }

                    private fun endRulerDrag() {
                        rulerHit = RulerHit.NONE
                        dragStart = null
                        rulerAtStart = null
                        dragRuler = null
                    }

                    override fun onStrokeStart(position: Offset, pressure: Float) {
                        currentOnTouch()
                        if (filming) {
                            filmed = null
                            filmStart = position
                            filmLast = null
                            pinchPan = Offset.Zero
                            pinchZoom = 1f
                            pinchTurn = 0f
                            return
                        }
                        val point = onCanvas(position, pressure) ?: return
                        val current = ruler
                        val hit = if (current != null && guided && frame != null) {
                            current.hit(point.x, point.y, frame.width, frame.height)
                        } else {
                            RulerHit.NONE
                        }
                        if (hit == RulerHit.NONE) {
                            livePoints = livePoints + point
                            return
                        }
                        // On the ruler: this finger moves or turns it, and draws nothing.
                        rulerHit = hit
                        dragStart = point
                        rulerAtStart = current
                        dragRuler = current
                    }

                    override fun onStrokeMove(position: Offset, pressure: Float) {
                        if (filming) {
                            filmTo(position)
                            return
                        }
                        val start = dragStart
                        val from = rulerAtStart
                        if (start == null || from == null) {
                            add(position, pressure)
                            return
                        }
                        val point = onCanvas(position, pressure) ?: return
                        dragRuler = if (rulerHit == RulerHit.ROTATE) {
                            from.rotated(start.x, start.y, point.x, point.y)
                        } else {
                            val canvas = checkNotNull(frame)
                            from.moved(point.x - start.x, point.y - start.y, canvas.width, canvas.height)
                        }
                    }

                    override fun onStrokeEnd() {
                        if (filming) {
                            if (filmed != null) currentOnCameraEnd()
                            return
                        }
                        if (dragStart != null) {
                            dragRuler?.let(currentOnRulerChange)
                            endRulerDrag()
                            return
                        }
                        val spec = brush
                        val last = livePoints.lastOrNull()
                        if (frame != null && picking && last != null) {
                            currentOnColorPick(frame.frameId, last.x, last.y)
                        } else if (frame != null && filling && last != null) {
                            currentOnFill(frame.frameId, last.x, last.y)
                        } else if (frame != null && shaping && last != null) {
                            val first = livePoints.first()
                            currentOnShape(frame.frameId, ShapeDrag(PointF(first.x, first.y), PointF(last.x, last.y)))
                        } else if (frame != null && selecting && last != null) {
                            // Pixels of the canvas per pixel of the screen, through the zoom.
                            val perPx = frame.width / (box.width * viewport.scale)
                            endSelecting(
                                points = livePoints,
                                floating = selection?.floating?.takeIf { it.frameId == frame.frameId },
                                tapSlop = TapSlop.toPx() * perPx,
                                handleSlop = HandleSlop.toPx() * perPx,
                                onLasso = { currentOnLasso(frame.frameId, it) },
                                onDrag = { grip, from, to -> currentOnSelectionDrag(frame.frameId, grip, from, to) },
                                onEnd = { currentOnSelectionEnd() },
                            )
                        } else if (texting && last != null) {
                            val first = livePoints.first()
                            if (draft != null) currentOnTextMove(last.x - first.x, last.y - first.y)
                        } else if (frame != null && spec != null && livePoints.isNotEmpty()) {
                            currentOnStroke(frame.frameId, Stroke(spec, livePoints))
                        }
                        livePoints = emptyList()
                    }

                    override fun onStrokeCancel() {
                        // Shown again, from where it was, when it is a second finger that ended the drag of the first.
                        if (filming && filmed != null) currentOnCameraCancel()
                        livePoints = emptyList()
                        // A second finger, or the touch taken away: the ruler stays where it was.
                        endRulerDrag()
                    }

                    override fun onTransform(centroid: Offset, pan: Offset, zoom: Float, rotation: Float) {
                        if (filming) {
                            pinch(centroid, pan, zoom, rotation)
                        } else {
                            viewport = viewport.transformedBy(centroid, pan, zoom, rotation, size.toSize(), box)
                        }
                    }

                    override fun onTransformEnd(takenAway: Boolean) {
                        when {
                            !filming -> viewport = viewport.settled()
                            filmed == null -> Unit
                            takenAway -> currentOnCameraCancel()
                            else -> currentOnCameraEnd()
                        }
                    }
                }
                detectCanvasGestures(
                    drawEnabled =
                    frame != null &&
                        !playing &&
                        (picking || filling || shaping || texting || selecting || filming || brush != null),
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
                    // The frame playing, once drawn, scaled to the canvas: background, layers, no onion skin (T-035).
                    // So does an image of the example of a lesson (T-039).
                    val playingImage = state.playback?.image ?: state.lesson?.demo
                    if (playingImage != null) {
                        drawIntoCanvas { canvas ->
                            canvas.nativeCanvas.drawBitmap(
                                playingImage,
                                null,
                                RectF(0f, 0f, size.width, size.height),
                                Paint(Paint.FILTER_BITMAP_FLAG),
                            )
                        }
                        return@drawBehind
                    }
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
                        handleColor = handleColor,
                        ruler = dragRuler ?: state.ruler,
                        selectionDrag = livePoints.takeIf { selecting }.orEmpty(),
                        zoom = viewport.scale,
                        onionColors = onionColors,
                    )
                },
        )
    }
}

/**
 * The frame, then over it the shape under the finger ([liveShape]) and the text being typed, moved by [textDrag]
 * while it is dragged, in its dashed box of [boxColor]. The stroke under the finger goes on the ruler's edge and gets
 * its mirror as the view model will draw it ([EditorUiState.Ready.guide]). Over everything, in [boxColor] too, the
 * [ruler] and the axis of symmetry: they are never drawn into a layer, so they are not in the exported file. The
 * handles of a selection are filled with [handleColor].
 */
private fun DrawScope.drawFrame(
    state: EditorUiState.Ready,
    live: Stroke?,
    liveShape: ShapeDrag?,
    textDrag: ShapeDrag?,
    rasterizer: TextRasterizer,
    boxColor: Color,
    handleColor: Color,
    ruler: Ruler?,
    selectionDrag: List<StrokePoint> = emptyList(),
    zoom: Float = 1f,
    onionColors: OnionColors? = null,
) {
    val frame = state.frame ?: return
    // Under the layers, never into them (plan T-029); only where EditorUiState.Ready.onionShown says so.
    val onion = state.onion?.takeIf { state.onionShown }
    val settings = state.project.onionSkin
    // The reference layer lies under the onion skin (plan T-036).
    val reference = state.project.reference
    val referenceImage = state.referenceImage?.takeIf { state.referenceShown }
    val underlay: (android.graphics.Canvas) -> Unit = { canvas ->
        if (reference != null && referenceImage != null) {
            ReferencePlacement.draw(canvas, referenceImage, frame.width, frame.height, reference.opacityPercent)
        }
        if (onion != null && onionColors != null) {
            onion.draw(
                canvas,
                beforeArgb = settings.beforeColor(onionColors.before),
                afterArgb = settings.afterColor(onionColors.after),
                opacityPercent = settings.opacityPercent,
            )
        }
    }
    drawIntoCanvas {
        val canvas = it.nativeCanvas
        val saved = canvas.save()
        val scale = size.width / frame.width
        canvas.scale(scale, size.height / frame.height)
        val eraseAll = state.tool == EditorTool.ERASER && state.eraser.allLayers
        val guided = live?.let { stroke -> state.guide(stroke, frame.width) }
        val floating = state.selection?.floating?.takeIf { f -> f.frameId == frame.frameId }
        val first = selectionDrag.firstOrNull()
        val last = selectionDrag.lastOrNull()
        // A drag that began on the selection shows it where it goes; one beside it draws a lasso.
        val grip = if (floating != null && first != null) {
            floating.hit(first.x, first.y, HandleSlop.toPx() / scale / zoom)
        } else {
            null
        }
        val shown = if (floating != null && grip != null && first != null && last != null) {
            val mode = if (grip ==
                SelectionGrip.CORNER
            ) {
                SelectionMode.RESIZE
            } else {
                state.selection?.mode ?: SelectionMode.MOVE
            }
            dragTransform(floating.transform, floating.center(), mode, PointF(first.x, first.y), PointF(last.x, last.y))
        } else {
            floating?.transform
        }
        if (floating != null && shown != null && shown != floating.transform) {
            // Into the selection's own layer, whichever layer is chosen now (T-027).
            frame.draw(canvas, floating.layerId, live, eraseAll, activeOverlay = { c ->
                floating.drawPreview(c, shown)
            }, underlay = underlay)
        } else {
            frame.draw(
                canvas,
                state.activeLayerId,
                guided?.first(),
                eraseAll,
                mirror = guided?.getOrNull(1),
                underlay = underlay,
                camera = state.shownCamera,
            )
        }
        // The red guide of a lesson over every layer, moved with them by the camera tool (plan T-039).
        state.lesson?.guide?.takeIf { state.lessonGuideShown }?.let { guide ->
            canvas.save()
            canvas.clipRect(0, 0, frame.width, frame.height)
            canvas.concat(cameraMatrix(state.shownCamera, frame.width, frame.height))
            canvas.drawBitmap(guide, null, Rect(0, 0, frame.width, frame.height), Paint(Paint.FILTER_BITMAP_FLAG))
            canvas.restore()
        }
        if (floating != null && shown != null) {
            drawSelectionBox(canvas, floating.corners(shown), scale, boxColor, handleColor)
        }
        if (grip == null && selectionDrag.size > 1) drawLasso(canvas, selectionDrag, scale, boxColor)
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
        // The ruler is longer than the canvas is wide: cut at its edge, as on the design.
        canvas.clipRect(0, 0, frame.width, frame.height)
        if (ruler != null) {
            canvas.drawRuler(
                ruler = ruler,
                width = frame.width,
                fillArgb = boxColor.copy(alpha = RULER_FILL_ALPHA).toArgb(),
                lineArgb = boxColor.toArgb(),
                lineWidthPx = GuideLine.toPx() / scale,
            )
        }
        if (state.symmetry) {
            canvas.drawSymmetryAxis(
                width = frame.width,
                height = frame.height,
                argb = boxColor.toArgb(),
                lineWidthPx = GuideLine.toPx() / scale,
                dashPx = AxisDash.toPx() / scale,
                gapPx = AxisGap.toPx() / scale,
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

/**
 * One finger of the selection tool left the canvas after [points], pixels of the canvas (plan T-062): a drag that
 * began on [floating] (its box, or within [handleSlop] of a corner) changes it; a tap beside it ends it; a drag
 * beside it, or with nothing lifted, is a lasso. A tap moves less than [tapSlop].
 */
internal fun endSelecting(
    points: List<StrokePoint>,
    floating: FloatingSelection?,
    tapSlop: Float,
    handleSlop: Float,
    onLasso: (List<PointF>) -> Unit,
    onDrag: (SelectionGrip, PointF, PointF) -> Unit,
    onEnd: () -> Unit,
) {
    val first = points.firstOrNull() ?: return
    val last = points.last()
    val moved = hypot(last.x - first.x, last.y - first.y) > tapSlop
    val grip = floating?.hit(first.x, first.y, handleSlop)
    when {
        grip != null -> if (moved) onDrag(grip, PointF(first.x, first.y), PointF(last.x, last.y))
        !moved -> if (floating != null) onEnd()
        else -> onLasso(points.map { PointF(it.x, it.y) })
    }
}

/**
 * The dashed box of a selection through its four [corners], and a handle on each, filled with [fillColor] and lined
 * with [color] (design: tool-select).
 */
private fun DrawScope.drawSelectionBox(
    canvas: android.graphics.Canvas,
    corners: FloatArray,
    scale: Float,
    color: Color,
    fillColor: Color,
) {
    val path = Path().apply {
        moveTo(corners[0], corners[1])
        for (i in 1 until CORNER_COUNT) lineTo(corners[2 * i], corners[2 * i + 1])
        close()
    }
    canvas.drawPath(path, dashed(color, scale))
    val half = SelectionHandle.toPx() / scale / 2f
    val fill = Paint().apply { this.color = fillColor.toArgb() }
    val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = SelectionHandleLine.toPx() / scale
        this.color = color.toArgb()
    }
    for (i in 0 until CORNER_COUNT) {
        val handle = android.graphics.RectF(
            corners[2 * i] - half,
            corners[2 * i + 1] - half,
            corners[2 * i] + half,
            corners[2 * i + 1] + half,
        )
        canvas.drawRect(handle, fill)
        // The line inside the handle, as the design's 2 dp border lies inside its 10 dp.
        val inset = line.strokeWidth / 2f
        canvas.drawRect(handle.left + inset, handle.top + inset, handle.right - inset, handle.bottom - inset, line)
    }
}

/** The lasso under the finger, dashed as the box of a selection. */
private fun DrawScope.drawLasso(
    canvas: android.graphics.Canvas,
    points: List<StrokePoint>,
    scale: Float,
    color: Color,
) {
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    canvas.drawPath(path, dashed(color, scale))
}

private fun DrawScope.dashed(color: Color, scale: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
    style = Paint.Style.STROKE
    strokeWidth = TextBoxLine.toPx() / scale
    this.color = color.toArgb()
    val dash = TextBoxDash.toPx() / scale
    pathEffect = DashPathEffect(floatArrayOf(dash, dash), 0f)
}

// The selection of design/context/EditorScreen_tool-select_light.md: handles of 10 dp with a 2 dp line. A finger
// within 24 dp of a corner takes it (a 48 dp target); one that moves less than 8 dp taps.
private val SelectionHandle = 10.dp
private val SelectionHandleLine = 2.dp
private val HandleSlop = 24.dp
private val TapSlop = 8.dp

/** How much two fingers put down on the canvas may zoom and turn before they move the scene (plan T-037). */
private const val PINCH_SLOP_ZOOM = 0.04f
private const val PINCH_SLOP_DEGREES = 3f
private const val CORNER_COUNT = 4

// The dashed box of the text being typed (design/context/EditorScreen_tool-text_light.md): 1.5 dp in secondary.
private val TextBoxLine = 1.5.dp
private val TextBoxDash = 4.dp
private val TextBoxEmpty = 48.dp

// The ruler and the axis of symmetry (design/context/EditorScreen_ruler_light.md, EditorScreen_symmetry_light.md):
// 1.5 dp lines, the ruler filled at 18 %; the color of the design (#3D63DE, outside the system) is `secondary`. The
// dashes of the axis are measured on the design image (8 dp, gaps of 5 dp): the context does not give them.
private val GuideLine = 1.5.dp
private val AxisDash = 8.dp
private val AxisGap = 5.dp
private const val RULER_FILL_ALPHA = 0.18f

/** The theme's colors of the frames before and after (`onionPrevious`, `onionNext`), as ARGB. */
private class OnionColors(val before: Int, val after: Int)
