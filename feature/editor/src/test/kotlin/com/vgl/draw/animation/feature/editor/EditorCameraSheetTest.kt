package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.feature.editor.drawing.withCameraKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The "Camera" sheet, and the fingers of the camera tool on the canvas (plan T-037, section 4; spec, KB-15). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorCameraSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val key = CameraKey(panX = 0f, panY = 0f, zoom = 1.2f, rotationDegrees = 0f)
    private val uiState = mutableStateOf(state())
    private val edits = mutableListOf<Pair<FrameId, CameraKey>>()
    private var ends = 0
    private var cancels = 0
    private val toggles = mutableListOf<Boolean>()
    private var resets = 0
    private var strokes = 0

    /** A red square of 200 px in the middle of the canvas, on frame 12. */
    private fun state(
        key: CameraKey? = this.key,
        tool: EditorTool = EditorTool.CAMERA,
        sheet: EditorSheet? = null,
    ): EditorUiState.Ready {
        val plain = sampleProject()
        val id = plain.frames[SAMPLE_FRAME_INDEX].id
        val project = plain.copy(
            camera = CameraSettings(enabled = key != null),
            frames = if (key == null) plain.frames else withCameraKey(plain.frames, id, key),
        )
        val frame = sampleFrameContent(project)
        frame.layers.last().bitmap = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawRect(440f, 860f, 640f, 1060f, Paint().apply { color = Color.RED })
        }
        return readyState(project = project, frame = frame, tool = tool, sheet = sheet)
    }

    private fun show(state: EditorUiState.Ready) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    EditorScreen(
                        uiState = uiState.value,
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onRetry = {},
                        onToolClick = {},
                        onFrameClick = {},
                        onStroke = { _, _ -> strokes++ },
                        onComingSoon = {},
                        sheetActions = EditorSheetActions(
                            // As the view model: shown at once.
                            onCameraEdit = { id, key ->
                                edits += id to key
                                uiState.value = uiState.value.copy(cameraEdit = key)
                            },
                            onCameraEditEnd = { ends++ },
                            onCameraEditCancel = {
                                cancels++
                                uiState.value = uiState.value.copy(cameraEdit = null)
                            },
                            onCameraToggle = { toggles += it },
                            onCameraReset = { resets++ },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun canvasBounds() = composeRule.onNodeWithTag(EditorTestTags.CANVAS).fetchSemanticsNode().boundsInWindow

    /** The color of the window at ([x], [y]) of the 1080 x 1920 canvas. */
    private fun canvasColor(x: Float, y: Float): Int {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val window = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(window))
        val at = canvasBounds()
        return window.getPixel((at.left + x * at.width / 1080f).toInt(), (at.top + y * at.height / 1920f).toInt())
    }

    /** Touches on the canvas; places in pixels of the 1080 x 1920 canvas through [at]. */
    private fun touch(block: TouchInjectionScope.(at: (Float, Float) -> Offset) -> Unit) {
        val canvas = canvasBounds()
        val area = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).fetchSemanticsNode().boundsInWindow
        val at = { x: Float, y: Float ->
            Offset(
                canvas.left - area.left + x * canvas.width / 1080f,
                canvas.top - area.top + y * canvas.height / 1920f,
            )
        }
        composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput { block(at) }
        composeRule.waitForIdle()
    }

    @Test
    fun sheet_showsTheFrameAndItsCamera_controlsReport() {
        show(state(sheet = EditorSheet.CAMERA))
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_HINT)
            .assertTextEquals("Frame 12 · Drag on the canvas to pan. Pinch to zoom.")
        composeRule.onNodeWithText("120%", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("0°", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ON).assertIsOn().performClick()
        assertEquals(listOf(false), toggles)
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_RESET).performClick()
        assertEquals(1, resets)

        val id = uiState.value.project.frames[SAMPLE_FRAME_INDEX].id
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ZOOM)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(150f) }
        assertEquals(id to key.copy(zoom = 1.5f), edits.last())
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ROTATE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(-45f) }
        assertEquals(id to CameraKey(0f, 0f, 1.5f, -45f), edits.last())
        assertEquals("each one ends", 2, ends)
    }

    /** A drag of the slider: many edits, one end. */
    @Test
    fun slider_dragged_endsOnce() {
        show(state(sheet = EditorSheet.CAMERA))
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ZOOM).performTouchInput {
            down(Offset(width * 0.3f, height * 0.75f))
            repeat(5) { moveBy(Offset(width * 0.1f, 0f)) }
        }
        composeRule.waitForIdle()
        assertTrue("was ${edits.size}", edits.size > 1)
        assertEquals("the finger is still down", 0, ends)
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ZOOM).performTouchInput { up() }
        composeRule.waitForIdle()
        assertEquals(1, ends)
    }

    @Test
    fun sheet_atTheDesignsPlace() {
        show(state(sheet = EditorSheet.CAMERA))
        val density = composeRule.activity.resources.displayMetrics.density
        fun top(tag: String) = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow.top / density
        val sheet = composeRule.onNodeWithTag(EditorTestTags.SHEET).fetchSemanticsNode().boundsInWindow
        assertEquals(402f, sheet.height / density, 2f)
        assertEquals(128f, top(EditorTestTags.CAMERA_ZOOM) - sheet.top / density, 2f)
        assertEquals(192f, top(EditorTestTags.CAMERA_ROTATE) - sheet.top / density, 2f)
        val reset = composeRule.onNodeWithTag(EditorTestTags.CAMERA_RESET).fetchSemanticsNode().boundsInWindow
        assertEquals(330f, reset.top / density - sheet.top / density, 2f)
        assertEquals(48f, reset.height / density, 0.5f)
        assertEquals(24f, reset.left / density, 0.5f)
    }

    /** Criterion 1: one finger pans; the scene follows it on the canvas, the view and the strokes do not change. */
    @Test
    fun oneFinger_pansTheScene_notTheView() {
        show(state(key = null))
        assertEquals("control", Color.RED, canvasColor(540f, 960f))
        val before = canvasBounds()
        touch { at ->
            down(at(540f, 960f))
            moveTo(at(640f, 1000f))
            moveTo(at(810f, 1152f))
        }
        assertEquals("still down", 0, ends)
        val panned = edits.last().second
        assertEquals(0.25f, panned.panX, 0.005f)
        assertEquals(0.1f, panned.panY, 0.005f)
        assertEquals(1f, panned.zoom, 0f)
        assertEquals("the scene under the finger", Color.RED, canvasColor(810f, 1152f))
        assertEquals(Color.WHITE, canvasColor(540f, 960f))
        touch { up() }
        assertEquals(1, ends)
        assertEquals(0, strokes)
        assertEquals(before, canvasBounds())
    }

    /** A tap, or a finger that hardly moved, sets no key. */
    @Test
    fun tap_setsNothing() {
        show(state(key = null))
        touch { at ->
            down(at(540f, 960f))
            moveBy(Offset(4.dp.toPx(), 0f))
            up()
        }
        assertTrue(edits.isEmpty())
        assertEquals(0, ends)
    }

    /** Two fingers put down and lifted, with the little they always move, set no key either. */
    @Test
    fun twoFingerTap_setsNothing() {
        show(state(key = null))
        touch { at ->
            down(0, at(400f, 960f))
            down(1, at(700f, 960f))
            updatePointerBy(1, Offset(2.dp.toPx(), 0f))
            move()
            up(0)
            up(1)
        }
        assertTrue("was $edits", edits.isEmpty())
        assertEquals(0, ends)
    }

    /** The system takes the touch away, from one finger or from two: the camera is not set. */
    @Test
    fun touchTakenAway_cancels() {
        show(state(key = null))
        touch { at ->
            down(at(540f, 960f))
            moveTo(at(740f, 960f))
            cancel()
        }
        assertEquals(1, cancels)
        touch { at ->
            down(0, at(400f, 960f))
            down(1, at(700f, 960f))
            updatePointerTo(1, at(900f, 960f))
            move()
            cancel()
        }
        assertTrue("control: the pinch moved the scene", edits.last().second.zoom > 1.2f)
        assertEquals(2, cancels)
        assertEquals(0, ends)
    }

    /** The view made smaller with the brush first: the scene still follows the finger, in the pixels of the canvas. */
    @Test
    fun viewZoomedBefore_andSheetOpen_sceneStillUnderTheFinger() {
        show(state(key = null, tool = EditorTool.BRUSH))
        val whole = canvasBounds()
        touch { at ->
            down(0, at(240f, 960f))
            down(1, at(840f, 960f))
            updatePointerTo(0, at(360f, 960f))
            updatePointerTo(1, at(720f, 960f))
            move()
            up(0)
            up(1)
        }
        assertTrue("condition: the view is smaller", canvasBounds().width < whole.width * 0.7f)
        uiState.value = state(key = null, sheet = EditorSheet.CAMERA)
        composeRule.waitForIdle()
        touch { at ->
            down(at(300f, 300f))
            moveTo(at(300f, 200f))
            moveTo(at(570f, 108f))
            up()
        }
        val panned = edits.last().second
        assertEquals(0.25f, panned.panX, 0.01f)
        assertEquals(-0.1f, panned.panY, 0.01f)
        assertEquals(1, ends)
    }

    /** One drag of "Zoom" down and up again: the pan a small scene may not have is back. */
    @Test
    fun zoomSlider_downAndUpInOneDrag_keepsThePan() {
        show(
            state(key = CameraKey(panX = 0.6f, panY = 0f, zoom = 2f, rotationDegrees = 0f), sheet = EditorSheet.CAMERA),
        )
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ZOOM).performTouchInput {
            down(Offset(width * 0.6f, height * 0.75f))
            moveTo(Offset(width * 0.1f, height * 0.75f))
        }
        composeRule.waitForIdle()
        assertTrue("condition: zoomed out", edits.last().second.zoom < 1f)
        // What the view model keeps of it: a smaller scene goes less far.
        uiState.value = uiState.value.copy(cameraEdit = edits.last().second.copy(panX = 0.3f))
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ZOOM).performTouchInput {
            moveTo(Offset(width * 0.6f, height * 0.75f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(0.6f, edits.last().second.panX, 0f)
        assertEquals(1, ends)
    }

    /** The first finger pans, the second lands: the pan goes on into the pinch, one end for both. */
    @Test
    fun twoFingers_zoomAndTurn_goOnFromThePan() {
        show(state(key = null))
        val before = canvasBounds()
        touch { at ->
            down(0, at(400f, 960f))
            moveTo(0, at(508f, 960f))
            down(1, at(716f, 960f))
            // Their middle stays, twice as far apart, a quarter turn clockwise in steps.
            updatePointerTo(0, at(404f, 960f))
            updatePointerTo(1, at(820f, 960f))
            move()
            updatePointerTo(0, at(612f, 752f))
            updatePointerTo(1, at(612f, 1168f))
            move()
        }
        val now = edits.last().second
        assertEquals(2f, now.zoom, 0.02f)
        assertEquals(90f, now.rotationDegrees, 1f)
        // (612, 960) held the scene point (504, 960) after the pan of 108: 36 px left of the middle, now 72 above it.
        assertEquals((612f - 540f) / 1080f, now.panX, 0.01f)
        assertEquals(72f / 1920f, now.panY, 0.01f)
        assertEquals(0, ends)
        touch {
            up(0)
            up(1)
        }
        assertEquals(1, ends)
        assertEquals("the drag of the first finger given up, then taken on", 1, cancels)
        assertEquals(before, canvasBounds())
    }

    /** A pinch with no pan before: the scene grows around the middle of the fingers, not around the first one. */
    @Test
    fun twoFingers_noPanBefore_middleStays() {
        show(state(key = null))
        touch { at ->
            down(0, at(240f, 960f))
            down(1, at(840f, 960f))
            updatePointerTo(0, at(90f, 960f))
            updatePointerTo(1, at(990f, 960f))
            move()
        }
        val now = edits.last().second
        assertEquals(1.5f, now.zoom, 0.02f)
        assertEquals("their middle is the center of the frame: no pan", 0f, now.panX, 0.005f)
        assertEquals(0f, now.panY, 0.005f)
        touch {
            up(0)
            up(1)
        }
        assertEquals(1, ends)
    }

    /** While the animation plays two fingers move the view, with the camera tool as with any other (plan T-035). */
    @Test
    fun playing_twoFingersMoveTheView_notTheScene() {
        show(state().copy(playback = PlaybackUi(frameIndex = 3, image = null, loop = true)))
        val whole = canvasBounds()
        touch { at ->
            down(0, at(400f, 960f))
            down(1, at(680f, 960f))
            updatePointerTo(0, at(240f, 960f))
            updatePointerTo(1, at(840f, 960f))
            move()
            up(0)
            up(1)
        }
        assertTrue("the view grew", canvasBounds().width > whole.width * 1.2f)
        assertTrue("was $edits", edits.isEmpty())
        assertEquals(0, ends)
    }

    /** Only the camera tool shows the scene through the camera; the brush draws on the canvas as it is. */
    @Test
    fun canvas_throughTheCamera_onlyWithItsTool() {
        val away = CameraKey(panX = 0.25f, panY = 0f, zoom = 1f, rotationDegrees = 0f)
        show(state(key = away))
        assertEquals(Color.RED, canvasColor(810f, 960f))
        assertEquals(Color.WHITE, canvasColor(540f, 960f))
        uiState.value = state(key = away, tool = EditorTool.BRUSH)
        assertEquals(Color.RED, canvasColor(540f, 960f))
        assertEquals(Color.WHITE, canvasColor(810f, 960f))
        uiState.value = state(key = away).copy(eyedropper = true)
        assertEquals(Color.RED, canvasColor(540f, 960f))
    }
}
