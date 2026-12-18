package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.SelectionGrip
import com.vgl.draw.animation.feature.editor.drawing.ShapeDrag
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.liftSelection
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The fingers on the canvas of the stateless [EditorScreen] (plan T-019, section 4; spec editor, KB-2): one finger
 * draws, two fingers move, zoom and rotate. The project is the design's, 1080 x 1920, on its first frame.
 *
 * Colors are read from the whole window drawn into a bitmap, also while a finger is down. The place of a point of the
 * canvas on screen comes from the layout ([onScreen]), which knows the zoom and the rotation, not from the formulas of
 * the viewport: a wrong formula puts the ink somewhere else than the layout says. A stroke done goes into the image of
 * the frame as the view model does it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorCanvasGestureTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val project = sampleProject()
    private val uiState = mutableStateOf(readyState(project, frameIndex = 0, frame = sampleFrameContent(project, 0)))
    private val screenHeight = mutableStateOf(891.dp)
    private val strokes = mutableListOf<Pair<FrameId, Stroke>>()

    /** Where the finger of the eyedropper left the canvas, in pixels of the canvas. */
    private val picks = mutableListOf<Pair<FrameId, StrokePoint>>()

    /** Where the finger of the fill tool left the canvas, in pixels of the canvas (plan T-024). */
    private val fills = mutableListOf<Pair<FrameId, StrokePoint>>()

    /** The drags of the shape tool, and the moves of the text being typed, in pixels of the canvas (plan T-025). */
    private val shapes = mutableListOf<Pair<FrameId, ShapeDrag>>()
    private val textMoves = mutableListOf<Pair<Float, Float>>()

    /** The ruler after each drag that moved or turned it (plan T-026). */
    private val rulerChanges = mutableListOf<Ruler>()

    /** The lassos, the drags of a selection and its ends by a tap beside it, in pixels of the canvas (plan T-062). */
    private val lassos = mutableListOf<Pair<FrameId, List<PointF>>>()
    private val selectionDrags = mutableListOf<Triple<SelectionGrip, PointF, PointF>>()
    private var selectionEnds = 0
    private var surface = 0

    private fun show() {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                surface = MaterialTheme.colorScheme.surface.toArgb()
                Box(Modifier.requiredHeight(screenHeight.value)) {
                    EditorScreen(
                        uiState = uiState.value,
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onRetry = {},
                        onToolClick = {},
                        onFrameClick = {},
                        onStroke = ::onStroke,
                        onComingSoon = {},
                        sheetActions = EditorSheetActions(
                            onColorPick = { frameId, x, y -> picks += frameId to StrokePoint(x, y, pressure = 1f) },
                            onFill = { frameId, x, y -> fills += frameId to StrokePoint(x, y, pressure = 1f) },
                            onShape = { frameId, drag -> shapes += frameId to drag },
                            onTextMove = { dx, dy -> textMoves += dx to dy },
                            onRulerChange = { rulerChanges += it },
                            onLasso = { frameId, points -> lassos += frameId to points },
                            onSelectionDrag = { _, grip, from, to -> selectionDrags += Triple(grip, from, to) },
                            onSelectionEnd = { selectionEnds++ },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun onStroke(frameId: FrameId, stroke: Stroke) {
        strokes += frameId to stroke
        val state = uiState.value
        val frame = state.frame ?: return
        if (frame.frameId == frameId && frame.commit(state.activeLayerId, stroke)) {
            uiState.value = state.copy(revision = state.revision + 1)
        }
    }

    private fun canvas(): SemanticsNode = composeRule.onNodeWithTag(EditorTestTags.CANVAS).fetchSemanticsNode()

    private fun area(): SemanticsNode = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).fetchSemanticsNode()

    /** Where point ([x], [y]) of the 1080 x 1920 canvas is in the window, through the zoom and the rotation. */
    private fun onScreen(x: Float, y: Float): Offset {
        val coordinates = canvas().layoutInfo.coordinates
        return coordinates.localToWindow(
            Offset(x * coordinates.size.width / CANVAS_WIDTH, y * coordinates.size.height / CANVAS_HEIGHT),
        )
    }

    private fun areaCenter(): Offset {
        val area = area()
        return area.positionInWindow + Offset(area.size.width / 2f, area.size.height / 2f)
    }

    /** Fingers on the work area; [origin] is its top left corner in the window, to turn window places into its own. */
    private fun touch(block: TouchInjectionScope.(origin: Offset) -> Unit) {
        val origin = area().positionInWindow
        composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput { block(origin) }
        composeRule.waitForIdle()
    }

    private fun down(pointer: Int, at: Offset) = touch { down(pointer, at - it) }

    private fun move(pointer: Int, to: Offset) = touch { moveTo(pointer, to - it) }

    private fun up(pointer: Int) = touch { up(pointer) }

    /** Fingers 0 and 1 move in the same event. */
    private fun moveBoth(first: Offset, second: Offset) = touch {
        updatePointerTo(0, first - it)
        updatePointerTo(1, second - it)
        move()
    }

    /** Two fingers go down beside [center], move to their new places and leave. */
    private fun twoFingers(center: Offset, from: Offset, to: Offset) {
        down(0, center - from)
        down(1, center + from)
        moveBoth(center - to, center + to)
        up(0)
        up(1)
    }

    /** One finger from [from] through [through] to [to], still down at the end. */
    private fun drag(from: Offset, through: Offset, to: Offset) {
        down(0, from)
        move(0, through)
        move(0, to)
    }

    private fun window(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun assertColor(message: String, expected: Int, at: Offset) {
        val actual = window().getPixel(at.x.toInt(), at.y.toInt())
        val close = abs(Color.red(expected) - Color.red(actual)) <= 2 &&
            abs(Color.green(expected) - Color.green(actual)) <= 2 &&
            abs(Color.blue(expected) - Color.blue(actual)) <= 2
        assertTrue(
            "$message: expected #${Integer.toHexString(expected)} at $at, was #${Integer.toHexString(actual)}",
            close,
        )
    }

    /** Less than one pixel of the canvas away. */
    private fun assertPoint(message: String, x: Float, y: Float, actual: StrokePoint) {
        assertTrue(
            "$message: expected ($x, $y), was (${actual.x}, ${actual.y})",
            abs(actual.x - x) < 1f && abs(actual.y - y) < 1f,
        )
    }

    @Test
    fun drag_drawsInkUnderFinger() {
        show()
        val middle = onScreen(500f, 400f)
        // Control: nothing is drawn before the finger comes.
        assertColor("canvas before", WHITE, middle)

        drag(onScreen(200f, 400f), middle, onScreen(800f, 400f))
        assertColor("ink under the finger", INK, middle)
        assertColor("beside the stroke", WHITE, middle + Offset(0f, 72f))
        assertTrue("no stroke while the finger is down", strokes.isEmpty())

        up(0)
        assertEquals(1, strokes.size)
        val (frameId, stroke) = strokes.single()
        assertEquals(project.frames[0].id, frameId)
        assertPoint("first point", 200f, 400f, stroke.points.first())
        assertPoint("last point", 800f, 400f, stroke.points.last())
        assertColor("ink after the finger left", INK, middle)
        assertColor("beside the stroke, after", WHITE, middle + Offset(0f, 72f))
    }

    @Test
    fun batchedMotionEvent_pointsUnderFinger() {
        show()
        val start = onScreen(200f, 400f)
        val middle = onScreen(500f, 400f)
        val end = onScreen(800f, 400f)
        val view = composeRule.activity.window.decorView
        val downTime = SystemClock.uptimeMillis()

        fun event(action: Int, at: Offset, millis: Long): MotionEvent =
            MotionEvent.obtain(downTime, downTime + millis, action, at.x, at.y, 0).apply {
                source = InputDevice.SOURCE_TOUCHSCREEN
            }
        // A fast finger: the system hands over two places in one event, the older one as history.
        composeRule.runOnUiThread {
            val events = listOf(
                event(MotionEvent.ACTION_DOWN, start, 0),
                event(MotionEvent.ACTION_MOVE, middle, 10).apply { addBatch(downTime + 20, end.x, end.y, 1f, 1f, 0) },
                event(MotionEvent.ACTION_UP, end, 30),
            )
            events.forEach {
                view.dispatchTouchEvent(it)
                it.recycle()
            }
        }
        composeRule.waitForIdle()

        assertEquals(1, strokes.size)
        val points = strokes.single().second.points
        assertPoint("first point", 200f, 400f, points.first())
        assertTrue("a point at x = 500, were ${points.map { it.x }}", points.any { abs(it.x - 500f) <= 1f })
        assertPoint("last point", 800f, 400f, points.last())
        assertTrue("every point at y = 400, were ${points.map { it.y }}", points.all { abs(it.y - 400f) <= 1f })
    }

    @Test
    fun rotatedViewport_strokeLandsUnderFinger() {
        show()
        val center = areaCenter()
        val before = onScreen(540f, 960f)
        // Two fingers 100 px left and right of the center go to 200 px above and below it (twice as far apart, a
        // quarter turn clockwise), then 60 px to the right.
        down(0, center + Offset(-100f, 0f))
        down(1, center + Offset(100f, 0f))
        moveBoth(center + Offset(0f, -200f), center + Offset(0f, 200f))
        moveBoth(center + Offset(60f, -200f), center + Offset(60f, 200f))
        up(0)
        up(1)

        val after = onScreen(540f, 960f)
        assertEquals("center of the canvas, x", 60f, after.x - before.x, 2f)
        assertEquals("center of the canvas, y", 0f, after.y - before.y, 2f)
        // 100 pixels of the canvas to the right were 80 px to the right; now they are 160 px down.
        val right = onScreen(640f, 960f) - after
        assertEquals(0f, right.x, 1f)
        assertEquals(160f, right.y, 1f)
        assertTrue("two fingers draw nothing", strokes.isEmpty())

        val middle = onScreen(550f, 900f)
        drag(onScreen(300f, 900f), middle, onScreen(800f, 900f))
        assertColor("ink under the finger", INK, middle)
        // The stroke goes down the screen now.
        assertColor("beside the stroke", WHITE, middle + Offset(72f, 0f))
        up(0)
        assertEquals(1, strokes.size)
        val points = strokes.single().second.points
        assertPoint("first point", 300f, 900f, points.first())
        assertPoint("last point", 800f, 900f, points.last())
        assertColor("ink after the finger left", INK, middle)
    }

    @Test
    fun areaChangesSize_strokeStillUnderFinger() {
        show()
        // The gesture block only starts with the first touch: without it nothing old could be left over.
        val dot = onScreen(540f, 960f)
        down(0, dot)
        up(0)
        assertEquals(1, strokes.size)

        val widthBefore = canvas().size.width
        screenHeight.value = 600.dp
        composeRule.waitForIdle()
        val widthAfter = canvas().size.width
        assertTrue("canvas from $widthBefore to $widthAfter px", widthBefore - widthAfter > 50)

        drag(onScreen(200f, 400f), onScreen(500f, 400f), onScreen(800f, 400f))
        up(0)
        assertEquals(2, strokes.size)
        val points = strokes.last().second.points
        assertPoint("first point", 200f, 400f, points.first())
        assertPoint("last point", 800f, 400f, points.last())
    }

    @Test
    fun smallTurn_straightensWhenFingersLeave() {
        show()
        val center = areaCenter()

        // How much lower the right edge of the canvas is than the left one.
        fun tilt(): Float = onScreen(1080f, 960f).y - onScreen(0f, 960f).y
        assertEquals(0f, tilt(), 0.5f)

        val turn = Math.toRadians(3.0)
        val turned = Offset(200f * cos(turn).toFloat(), 200f * sin(turn).toFloat())
        down(0, center - Offset(200f, 0f))
        down(1, center + Offset(200f, 0f))
        moveBoth(center - turned, center + turned)
        assertTrue("turned while the fingers are down: ${tilt()} px", tilt() > 30f)

        up(0)
        up(1)
        assertEquals(0f, tilt(), 0.5f)
    }

    @Test
    fun secondFinger_dropsStroke() {
        show()
        val inStroke = onScreen(350f, 400f)
        down(0, onScreen(200f, 400f))
        move(0, onScreen(500f, 400f))
        assertColor("ink under the finger", INK, inStroke)

        down(1, onScreen(800f, 1500f))
        assertColor("no ink once a second finger is down", WHITE, inStroke)

        // The first finger goes on alone: still nothing is drawn until every finger was up.
        up(1)
        move(0, onScreen(800f, 400f))
        assertColor("no ink after the second finger left", WHITE, onScreen(650f, 400f))
        up(0)
        assertTrue("no stroke", strokes.isEmpty())
        assertColor("no ink at the end", WHITE, inStroke)
    }

    /**
     * A stylus keeps the pressure it reports; a finger reporting the same pressure gives 1 (plan T-022, KB-2,
     * criterion 4). The events go to the window as the system sends them, with the tool type of the pointer.
     */
    @Test
    fun stylusPressure_kept_fingerPressureIsOne() {
        show()
        val view = composeRule.activity.window.decorView

        fun drag(toolType: Int, source: Int, y: Float) {
            val downTime = SystemClock.uptimeMillis()
            val properties = arrayOf(
                MotionEvent.PointerProperties().apply {
                    id = 0
                    this.toolType = toolType
                },
            )

            fun event(action: Int, at: Offset, millis: Long): MotionEvent {
                val coords = arrayOf(
                    MotionEvent.PointerCoords().apply {
                        x = at.x
                        this.y = at.y
                        pressure = 0.3f
                    },
                )
                return MotionEvent.obtain(
                    downTime, downTime + millis, action, 1, properties, coords, 0, 0, 1f, 1f, 0, 0, source, 0,
                )
            }
            composeRule.runOnUiThread {
                listOf(
                    event(MotionEvent.ACTION_DOWN, onScreen(200f, y), 0),
                    event(MotionEvent.ACTION_MOVE, onScreen(500f, y), 10),
                    event(MotionEvent.ACTION_MOVE, onScreen(800f, y), 20),
                    event(MotionEvent.ACTION_UP, onScreen(800f, y), 30),
                ).forEach {
                    view.dispatchTouchEvent(it)
                    it.recycle()
                }
            }
            composeRule.waitForIdle()
        }

        drag(MotionEvent.TOOL_TYPE_STYLUS, InputDevice.SOURCE_STYLUS, 400f)
        assertEquals(1, strokes.size)
        val stylus = strokes.last().second.points.map { it.pressure }
        assertTrue("stylus keeps its pressure: $stylus", stylus.all { abs(it - 0.3f) < 0.01f })

        drag(MotionEvent.TOOL_TYPE_FINGER, InputDevice.SOURCE_TOUCHSCREEN, 800f)
        assertEquals(2, strokes.size)
        val finger = strokes.last().second.points.map { it.pressure }
        assertTrue("a finger always gives 1: $finger", finger.all { it == 1f })
    }

    /**
     * The eyedropper (plan T-060): one finger draws nothing, where it leaves the canvas is picked; two fingers move
     * the canvas and pick nothing.
     */
    @Test
    fun eyedropper_fingerPicksWhereItLeaves_noStroke() {
        uiState.value = uiState.value.copy(eyedropper = true)
        show()
        val middle = onScreen(500f, 400f)
        drag(onScreen(200f, 400f), onScreen(350f, 400f), middle)
        assertColor("nothing drawn under the finger", WHITE, middle)
        up(0)
        assertTrue("no stroke: $strokes", strokes.isEmpty())
        assertEquals(1, picks.size)
        assertEquals(sampleFrameId(1), picks.single().first)
        assertPoint("picked where the finger left", 500f, 400f, picks.single().second)

        twoFingers(areaCenter(), Offset(100f, 0f), Offset(150f, 0f))
        assertEquals("two fingers pick nothing", 1, picks.size)

        // Control: without the eyedropper the same drag draws.
        uiState.value = uiState.value.copy(eyedropper = false)
        composeRule.waitForIdle()
        drag(onScreen(200f, 400f), onScreen(350f, 400f), middle)
        up(0)
        assertEquals(1, strokes.size)
        assertEquals(1, picks.size)
    }

    /**
     * The shape tool (plan T-025; spec editor, KB-5): the shape shows under the finger, and goes to the view model
     * from where the finger landed to where it left; no stroke; two fingers draw no shape.
     */
    @Test
    fun shape_dragShowsShape_reportsOnLift_noStroke_twoFingersNothing() {
        uiState.value = uiState.value.copy(tool = EditorTool.SHAPE)
        show()
        val ink = uiState.value.fillColor()
        drag(onScreen(200f, 400f), onScreen(300f, 450f), onScreen(400f, 600f))
        assertColor("the top edge shows under the finger", ink, onScreen(300f, 400f))
        assertColor("inside stays the canvas", WHITE, onScreen(300f, 500f))
        assertTrue("nothing reported while the finger is down", shapes.isEmpty())
        up(0)
        assertTrue("no stroke: $strokes", strokes.isEmpty())
        val (frameId, reported) = shapes.single()
        assertEquals(sampleFrameId(1), frameId)
        assertPoint("from", 200f, 400f, StrokePoint(reported.start.x, reported.start.y, 1f))
        assertPoint("to", 400f, 600f, StrokePoint(reported.end.x, reported.end.y, 1f))
        assertColor("gone from under the finger once reported", WHITE, onScreen(300f, 400f))

        twoFingers(areaCenter(), Offset(100f, 0f), Offset(150f, 0f))
        assertEquals("two fingers draw no shape", 1, shapes.size)
    }

    /** The text being typed (plan T-025; spec editor, KB-5): one finger anywhere drags it by how far it went. */
    @Test
    fun text_dragMovesDraft_noStroke_noDraftNothing() {
        uiState.value = uiState.value.copy(tool = EditorTool.TEXT, draft = TextDraft("BOING!", 540f, 384f))
        show()
        drag(onScreen(540f, 1000f), onScreen(600f, 1100f), onScreen(640f, 1200f))
        up(0)
        assertTrue("no stroke: $strokes", strokes.isEmpty())
        val (dx, dy) = textMoves.single()
        assertTrue("moved by ($dx, $dy)", abs(dx - 100f) < 1f && abs(dy - 200f) < 1f)

        // Control: no text being typed, nothing to move.
        uiState.value = uiState.value.copy(draft = null)
        composeRule.waitForIdle()
        drag(onScreen(540f, 1000f), onScreen(600f, 1100f), onScreen(640f, 1200f))
        up(0)
        assertEquals(1, textMoves.size)
    }

    /** The fill tool (plan T-024; spec editor, KB-4): one finger fills where it leaves the canvas; two fill nothing. */
    @Test
    fun fill_fingerFillsWhereItLeaves_noStroke_twoFingersNothing() {
        uiState.value = uiState.value.copy(tool = EditorTool.FILL)
        show()
        val middle = onScreen(500f, 400f)
        drag(onScreen(200f, 400f), onScreen(350f, 400f), middle)
        assertColor("nothing drawn under the finger", WHITE, middle)
        assertTrue("no fill while the finger is down", fills.isEmpty())
        up(0)
        assertTrue("no stroke: $strokes", strokes.isEmpty())
        assertEquals(1, fills.size)
        assertEquals(sampleFrameId(1), fills.single().first)
        assertPoint("filled where the finger left", 500f, 400f, fills.single().second)

        twoFingers(areaCenter(), Offset(100f, 0f), Offset(150f, 0f))
        assertEquals("two fingers fill nothing", 1, fills.size)

        // The eyedropper wins over the fill tool: the finger picks.
        uiState.value = uiState.value.copy(eyedropper = true)
        composeRule.waitForIdle()
        down(0, middle)
        up(0)
        assertEquals(1, fills.size)
        assertEquals(1, picks.size)

        // Control: with the brush the same drag draws, and fills nothing.
        uiState.value = uiState.value.copy(tool = EditorTool.BRUSH, eyedropper = false)
        composeRule.waitForIdle()
        drag(onScreen(200f, 400f), onScreen(350f, 400f), middle)
        up(0)
        assertEquals(1, strokes.size)
        assertEquals(1, fills.size)
    }

    /** The eraser with one finger clears the ink under it while the finger moves; two fingers erase nothing. */
    @Test
    fun eraser_dragErasesUnderFinger_twoFingersNothing() {
        show()
        val middle = onScreen(500f, 400f)
        drag(onScreen(200f, 400f), middle, onScreen(800f, 400f))
        up(0)
        assertColor("ink", INK, middle)

        uiState.value = uiState.value.copy(tool = EditorTool.ERASER)
        composeRule.waitForIdle()
        // Two fingers: the canvas moves back and forth, nothing is erased.
        down(0, onScreen(200f, 400f))
        move(0, middle)
        down(1, onScreen(800f, 1500f))
        up(1)
        up(0)
        assertEquals("no eraser stroke with two fingers", 1, strokes.size)
        assertColor("ink after two fingers", INK, middle)

        drag(onScreen(200f, 400f), middle, onScreen(800f, 400f))
        assertColor("erased under the finger, background shows", WHITE, middle)
        up(0)
        assertEquals(2, strokes.size)
        val eraser = strokes.last().second.brush
        assertTrue("an eraser stroke", eraser.erase)
        assertEquals(24f, eraser.sizePx, 0f)
        assertColor("erased after the finger left", WHITE, middle)
    }

    /** The selection tool without a selection (plan T-062; spec editor, KB-5): one finger draws a lasso. */
    @Test
    fun select_dragReportsLassoOnLift_tapNothing_twoFingersNothing() {
        uiState.value = uiState.value.copy(tool = EditorTool.SELECT)
        show()
        drag(onScreen(200f, 400f), onScreen(400f, 400f), onScreen(400f, 600f))
        assertTrue("nothing reported while the finger is down", lassos.isEmpty())
        up(0)
        assertTrue("no stroke: $strokes", strokes.isEmpty())
        val (frameId, points) = lassos.single()
        assertEquals(sampleFrameId(1), frameId)
        assertTrue("points of the lasso: ${points.size}", points.size >= 3)
        assertPoint("from", 200f, 400f, StrokePoint(points.first().x, points.first().y, 1f))
        assertPoint("to", 400f, 600f, StrokePoint(points.last().x, points.last().y, 1f))

        down(0, onScreen(700f, 700f))
        up(0)
        twoFingers(areaCenter(), Offset(100f, 0f), Offset(150f, 0f))
        assertEquals("a tap and two fingers lift nothing", 1, lassos.size)
        assertEquals("nothing to end", 0, selectionEnds)
    }

    /**
     * The selection tool with a selection lifted from 300..500 (plan T-062): a drag that starts inside the box or on a
     * corner changes the selection, a tap beside it ends it, a drag beside it draws a new lasso.
     */
    @Test
    fun select_dragInsideOrCorner_tapBesideEnds_dragBesideNewLasso() {
        val frame = sampleFrameContent(project, 0)
        val cell = frame.layers.last()
        cell.bitmap = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawRect(320f, 320f, 480f, 480f, Paint().apply { color = Color.RED })
        }
        val lasso = listOf(PointF(300f, 300f), PointF(500f, 300f), PointF(500f, 500f), PointF(300f, 500f))
        val floating = frame.liftSelection(cell.layerId, lasso)
        assertNotNull("lifted", floating)
        floating!!
        uiState.value = readyState(project, frameIndex = 0, tool = EditorTool.SELECT, frame = frame)
            .copy(selection = SelectionUi(floating))
        show()

        drag(onScreen(400f, 400f), onScreen(450f, 420f), onScreen(500f, 450f))
        assertColor("the lifted pixels follow the finger", Color.RED, onScreen(570f, 470f))
        up(0)
        val (grip, from, to) = selectionDrags.single()
        assertEquals(SelectionGrip.INSIDE, grip)
        assertPoint("from", 400f, 400f, StrokePoint(from.x, from.y, 1f))
        assertPoint("to", 500f, 450f, StrokePoint(to.x, to.y, 1f))

        // A second finger in the middle of a drag drops it, as it drops a stroke: the pixels go back, nothing reported.
        drag(onScreen(400f, 400f), onScreen(450f, 420f), onScreen(500f, 450f))
        down(1, onScreen(900f, 1500f))
        assertColor("back where they are", WHITE, onScreen(570f, 470f))
        up(0)
        up(1)
        assertEquals(1, selectionDrags.size)

        drag(onScreen(300f, 300f), onScreen(280f, 280f), onScreen(250f, 250f))
        up(0)
        assertEquals("a corner resizes", SelectionGrip.CORNER, selectionDrags.last().first)

        down(0, onScreen(800f, 1500f))
        up(0)
        assertEquals("a tap beside ends it", 1, selectionEnds)
        assertTrue(lassos.isEmpty())

        drag(onScreen(700f, 1200f), onScreen(900f, 1200f), onScreen(900f, 1400f))
        up(0)
        assertEquals("a drag beside draws a new lasso", 1, lassos.size)
        assertEquals(2, selectionDrags.size)
        assertTrue("no stroke: $strokes", strokes.isEmpty())
    }

    @Test
    fun otherTool_movesButDoesNotDraw() {
        show()
        // A tap with the brush: one stroke, all its points at the same place.
        val dot = onScreen(540f, 960f)
        down(0, dot)
        up(0)
        assertEquals(1, strokes.size)
        val points = strokes.single().second.points
        assertPoint("the dot", 540f, 960f, points.first())
        assertTrue("points at one place: $points", points.all { it.x == points.first().x && it.y == points.first().y })

        uiState.value = uiState.value.copy(tool = EditorTool.FILL)
        composeRule.waitForIdle()
        drag(onScreen(200f, 400f), onScreen(500f, 400f), onScreen(800f, 400f))
        up(0)
        assertEquals("one finger with another tool draws nothing", 1, strokes.size)

        // Two fingers still move the canvas.
        val before = onScreen(100f, 100f)
        val center = areaCenter()
        down(0, center + Offset(-100f, 0f))
        down(1, center + Offset(100f, 0f))
        moveBoth(center + Offset(-100f, 100f), center + Offset(100f, 100f))
        up(0)
        up(1)
        val moved = (onScreen(100f, 100f) - before).getDistance()
        assertTrue("canvas moved by $moved px", moved > 50f)
        assertEquals(1, strokes.size)
    }

    @Test
    fun touchTakenAway_dropsStroke() {
        show()
        val inStroke = onScreen(350f, 400f)
        down(0, onScreen(200f, 400f))
        move(0, onScreen(500f, 400f))
        assertColor("ink under the finger", INK, inStroke)

        // The system takes the touch away: a call, the back gesture from the edge.
        touch { cancel() }
        assertColor("no ink", WHITE, inStroke)
        assertTrue("no stroke", strokes.isEmpty())

        // The next stroke is drawn as usual.
        drag(onScreen(200f, 400f), onScreen(500f, 400f), onScreen(800f, 400f))
        up(0)
        assertEquals(1, strokes.size)
        assertPoint("first point", 200f, 400f, strokes.single().second.points.first())
        assertPoint("last point", 800f, 400f, strokes.single().second.points.last())
        assertColor("ink of the next stroke", INK, inStroke)
    }

    @Test
    fun frameChangesMidStroke_dropsStroke() {
        show()
        val inStroke = onScreen(350f, 400f)
        down(0, onScreen(200f, 400f))
        move(0, onScreen(500f, 400f))
        assertColor("ink under the finger", INK, inStroke)

        // Another frame opens while the finger is down (a second finger on the timeline).
        uiState.value = uiState.value.copy(frameIndex = 1, frame = sampleFrameContent(project, 1))
        composeRule.waitForIdle()
        assertColor("no ink on the new frame", WHITE, inStroke)

        move(0, onScreen(800f, 400f))
        up(0)
        assertTrue("no stroke on either frame", strokes.isEmpty())
        assertColor("no ink at the end", WHITE, inStroke)
    }

    @Test
    fun zoomedCanvas_staysInWorkArea() {
        show()
        val center = areaCenter()
        // Four times twice as large: the zoom stops at 8, and the canvas is far larger than the work area.
        repeat(4) { twoFingers(center, from = Offset(100f, 0f), to = Offset(200f, 0f)) }
        val scale = (onScreen(1080f, 960f).x - onScreen(0f, 960f).x) / canvas().size.width
        assertEquals(8f, scale, 0.01f)

        val top = area().positionInWindow.y
        assertColor("canvas just inside the work area", WHITE, Offset(center.x, top + 3f))
        assertColor("top bar just outside", surface, Offset(center.x, top - 3f))
    }

    /** The ruler flat in the middle of the canvas (plan T-026): 1200 x 120 pixels, its edges at y = 900 and 1020. */
    private val flatRuler = Ruler(540f, 960f, 0f)

    /** Whether the window at [at] has some of the blue of the ruler over the white canvas. */
    private fun rulerShows(at: Offset): Boolean {
        val color = window().getPixel(at.x.toInt(), at.y.toInt())
        return Color.blue(color) - Color.red(color) > 20 && color != WHITE
    }

    private fun withRuler(ruler: Ruler? = flatRuler, tool: EditorTool = EditorTool.BRUSH) {
        uiState.value = uiState.value.copy(ruler = ruler, tool = tool)
    }

    @Test
    fun ruler_dragMiddle_movesRuler_noStroke() {
        withRuler()
        show()
        val middle = onScreen(540f, 960f)
        down(0, middle)
        move(0, middle + Offset(50f, 0f))
        move(0, middle + Offset(100f, 0f))
        up(0)
        assertTrue("no stroke", strokes.isEmpty())
        assertEquals(1, rulerChanges.size)
        val moved = rulerChanges.single()
        // 100 px of the window over the canvas's scale.
        val expected = 540f + 100f * CANVAS_WIDTH / canvas().size.width
        assertEquals(expected, moved.cx, 1f)
        assertEquals(960f, moved.cy, 1f)
        assertEquals(0f, moved.angleDegrees, 0.01f)
    }

    @Test
    fun ruler_midDrag_drawnAtNewPlace() {
        withRuler()
        show()
        // Under the band of the ruler where it is, inside it once moved 100 px of the window down.
        val below = onScreen(540f, 1100f)
        assertTrue("control: no ruler there before", !rulerShows(below))
        val middle = onScreen(540f, 960f)
        down(0, middle)
        move(0, middle + Offset(0f, 50f))
        move(0, middle + Offset(0f, 100f))
        assertTrue("the ruler follows the finger", rulerShows(below))
        assertTrue("nothing reported while the finger is down", rulerChanges.isEmpty())
        up(0)
        assertEquals(1, rulerChanges.size)
    }

    @Test
    fun symmetry_midStroke_liveMirrorDrawn() {
        uiState.value = uiState.value.copy(symmetry = true)
        show()
        val mirror = onScreen(880f, 500f)
        assertColor("control: nothing there before", WHITE, mirror)
        drag(onScreen(200f, 300f), onScreen(200f, 500f), onScreen(200f, 700f))
        assertColor("the stroke", INK, onScreen(200f, 500f))
        assertColor("its mirror under the finger", INK, mirror)
        up(0)
    }

    @Test
    fun ruler_turnedOnWhileShown_draggable() {
        withRuler(ruler = null)
        show()
        // Turned on from the menu while the screen shows: the same composition.
        withRuler()
        composeRule.waitForIdle()
        val middle = onScreen(540f, 960f)
        down(0, middle)
        move(0, middle + Offset(100f, 0f))
        up(0)
        assertEquals(1, rulerChanges.size)
        assertTrue(strokes.isEmpty())
    }

    /** Only the brush and the eraser follow the ruler; with another tool a finger on it does that tool's work. */
    @Test
    fun ruler_otherTool_fingerOnRulerDoesToolWork() {
        withRuler(tool = EditorTool.FILL)
        show()
        val middle = onScreen(540f, 960f)
        down(0, middle)
        up(0)
        assertEquals("the fill tool fills there", 1, fills.size)
        assertPoint("where the finger left", 540f, 960f, fills.single().second)
        assertTrue("the ruler stays", rulerChanges.isEmpty())

        // Control: with the brush, the same finger moves the ruler.
        withRuler(tool = EditorTool.BRUSH)
        composeRule.waitForIdle()
        down(0, middle)
        move(0, middle + Offset(100f, 0f))
        up(0)
        assertEquals(1, rulerChanges.size)
        assertEquals("no fill with the brush", 1, fills.size)
    }

    /** The part of the ruler cut at the edge of the canvas does not take a finger: a stroke starts there. */
    @Test
    fun ruler_cutPartBesideCanvas_drawsStroke() {
        withRuler()
        show()
        // Right of the canvas, inside the band of the ruler (it reaches x = 1140), left of the options column.
        val beside = onScreen(1100f, 960f)
        down(0, beside)
        move(0, onScreen(1100f, 700f))
        up(0)
        assertTrue("the ruler stays", rulerChanges.isEmpty())
        assertEquals("a stroke instead", 1, strokes.size)
    }

    @Test
    fun ruler_dragEnd_rotates() {
        withRuler()
        show()
        // 40 % of the length right of the middle: an end of the ruler.
        val end = onScreen(1020f, 960f)
        down(0, end)
        move(0, onScreen(1020f, 880f))
        move(0, onScreen(1020f, 800f))
        up(0)
        assertTrue("no stroke", strokes.isEmpty())
        val turned = rulerChanges.single()
        assertTrue("turned: ${turned.angleDegrees}", abs(turned.angleDegrees) > 1f)
        assertEquals(540f, turned.cx, 0.01f)
        assertEquals(960f, turned.cy, 0.01f)
    }

    @Test
    fun ruler_strokeOutside_drawsStroke() {
        withRuler()
        show()
        drag(onScreen(200f, 400f), onScreen(500f, 400f), onScreen(800f, 400f))
        up(0)
        assertEquals(1, strokes.size)
        // The canvas reports where the finger went; the view model puts it on the ruler.
        assertPoint("first point", 200f, 400f, strokes.single().second.points.first())
        assertPoint("last point", 800f, 400f, strokes.single().second.points.last())
        assertTrue(rulerChanges.isEmpty())

        // Control: a finger landing on the ruler moves it and draws nothing.
        val middle = onScreen(540f, 960f)
        down(0, middle)
        move(0, middle + Offset(100f, 0f))
        up(0)
        assertEquals(1, rulerChanges.size)
        assertEquals(1, strokes.size)
    }

    @Test
    fun ruler_secondFingerDuringDrag_transformsCanvas_rulerUnchanged() {
        withRuler()
        show()
        val middle = onScreen(540f, 960f)
        val widthBefore = onScreen(1080f, 960f).x - onScreen(0f, 960f).x
        val below = onScreen(540f, 1100f)
        down(0, middle)
        move(0, middle + Offset(0f, 100f))
        // Control: the drag of the ruler began, the ruler is drawn where the finger took it.
        assertTrue("the drag of the ruler began", rulerShows(below))
        down(1, middle + Offset(200f, 100f))
        moveBoth(middle + Offset(-100f, 100f), middle + Offset(300f, 100f))
        up(0)
        up(1)
        assertTrue("the ruler did not move", rulerChanges.isEmpty())
        assertTrue("no stroke", strokes.isEmpty())
        val widthAfter = onScreen(1080f, 960f).x - onScreen(0f, 960f).x
        assertTrue("the canvas zoomed: $widthBefore to $widthAfter px", widthAfter > widthBefore * 1.5f)
    }

    private companion object {
        const val CANVAS_WIDTH = 1080f
        const val CANVAS_HEIGHT = 1920f
        const val WHITE = ProjectBackgroundColors.WHITE
        const val INK = ProjectBackgroundColors.BLUE
    }
}
