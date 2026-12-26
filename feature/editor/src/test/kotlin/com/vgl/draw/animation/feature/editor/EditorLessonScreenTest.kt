package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.feature.editor.drawing.Ruler
import com.vgl.draw.animation.feature.editor.drawing.liftSelection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The card, the title, the red guide and "Show me" of a lesson (plan T-039; spec editor, KB-18). 3 px a dp. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorLessonScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(lessonState())
    private val calls = mutableListOf<String>()
    private var touches = 0
    private val snackbar = SnackbarHostState()

    /** Step 3 of the lesson of the design on its frame, the Export flag on. */
    private fun lessonState(lesson: LessonUi? = sampleLessonUi()): EditorUiState.Ready {
        val project = sampleLessonProject()
        return readyState(project = project, frame = sampleFrameContent(project), exportEnabled = false)
            .copy(lesson = lesson)
    }

    private fun show(state: EditorUiState.Ready = lessonState(), fontScale: Float = 1f) {
        uiState.value = state
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(darkTheme = false) {
                    Box(Modifier.fillMaxSize()) {
                        EditorScreen(
                            uiState = uiState.value,
                            snackbarHostState = remember { snackbar },
                            onBack = { calls += "back" },
                            onRetry = {},
                            onToolClick = { calls += it.name },
                            onFrameClick = {},
                            onStroke = { _, _ -> calls += "stroke" },
                            onComingSoon = {},
                            onToolAgain = { calls += it.name },
                            sheetActions = EditorSheetActions(
                                onSheetOpen = { calls += it.name },
                                onRulerToggle = { calls += "ruler" },
                                onSymmetryToggle = { calls += "symmetry" },
                                onSelectionDelete = { calls += "delete" },
                                onCanvasTouch = { touches++ },
                                onLessonNext = { calls += "next" },
                                onLessonDemo = { calls += "demo" },
                                onLessonRetry = { calls += "retry" },
                            ),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun update(change: (EditorUiState.Ready) -> EditorUiState.Ready) {
        uiState.value = change(uiState.value)
        composeRule.waitForIdle()
    }

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow

    private fun exists(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** The color of the window at ([x], [y]), shares of the canvas. */
    private fun canvasColor(x: Float = 0.5f, y: Float = 0.5f): Int {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val window = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(window))
        val at = bounds(EditorTestTags.CANVAS)
        return window.getPixel((at.left + x * at.width).toInt(), (at.top + y * at.height).toInt())
    }

    private fun image(color: Int, width: Int = 9, height: Int = 16): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { it.eraseColor(color) }

    @Test
    fun topBar_nameStepClose() {
        show()
        composeRule.onNodeWithText("Lesson 1 · Bouncing ball").assertExists()
        composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals("Step 3 of 6")
        composeRule.onNodeWithContentDescription("Close lesson").performClick()
        assertEquals(listOf("back"), calls)
        assertTrue(!exists(EditorTestTags.EXPORT))
        // No attempt: the save status, still "Close lesson".
        update { it.copy(lesson = null) }
        composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals("Frame 12 / 48 · saved")
        composeRule.onNodeWithContentDescription("Close lesson").assertExists()
        // Control: a regular project.
        update { readyState() }
        composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals("Frame 12 / 48 · saved")
        composeRule.onNodeWithContentDescription("Back").assertExists()
        assertTrue(exists(EditorTestTags.EXPORT))
        assertTrue(!exists(EditorTestTags.LESSON_CARD))
    }

    @Test
    fun card_showsStep_buttonsReport() {
        show()
        composeRule.onNodeWithText("Squash on impact").assertExists()
        composeRule.onNodeWithText("3 / 6").assertExists()
        composeRule.onNodeWithText(sampleLessonUi().instruction).assertExists()
        composeRule.onNodeWithText("Show me", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Next step", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.LESSON_DEMO).performClick()
        composeRule.onNodeWithTag(EditorTestTags.LESSON_NEXT).performClick()
        assertEquals(listOf("demo", "next"), calls)

        update { it.copy(lesson = it.lesson?.copy(demoRunning = true)) }
        composeRule.onNodeWithText("Stop", useUnmergedTree = true).assertExists()
        update { it.copy(lesson = it.lesson?.copy(step = 5, demoRunning = false, hasDemo = false)) }
        composeRule.onNodeWithText("Finish", useUnmergedTree = true).assertExists()
        assertTrue("no example, no button", !exists(EditorTestTags.LESSON_DEMO))
        // Nothing of the card while the animation plays, nor before the steps are there.
        update { it.copy(playback = PlaybackUi(0, null, loop = true)) }
        assertTrue(!exists(EditorTestTags.LESSON_CARD))
        update { it.copy(playback = null, lesson = LessonUi(step = 2, stepCount = 6)) }
        assertTrue(!exists(EditorTestTags.LESSON_CARD))
    }

    /** design/context/EditorScreen_lesson-step_light.md: 387 x 162 dp, 12 dp from the edges, 8 dp over the timeline. */
    @Test
    fun card_atTheDesignsPlace() {
        show()
        val card = bounds(EditorTestTags.LESSON_CARD)
        assertEquals("width", 387f, card.width / 3, 0.5f)
        assertEquals("height", 162f, card.height / 3, 1f)
        assertEquals("left", 12f, card.left / 3, 0.5f)
        assertEquals("bottom", 8f, (bounds(EditorTestTags.TIMELINE).top - card.bottom) / 3, 0.5f)
        val next = bounds(EditorTestTags.LESSON_NEXT)
        assertEquals("button height", 48f, next.height / 3, 0.5f)
        assertEquals("button right", 16f, (card.right - next.right) / 3, 0.5f)
        assertEquals("button bottom", 12f, (card.bottom - next.bottom) / 3, 0.5f)
    }

    @Test
    fun guide_overTheStepsFrame_only() {
        show(lessonState(sampleLessonUi(guide = image(Color.RED))))
        assertEquals(Color.RED, canvasColor())
        update { it.copy(frameIndex = 3) }
        assertEquals("another frame", Color.WHITE, canvasColor())
        update { it.copy(frameIndex = SAMPLE_FRAME_INDEX, playback = PlaybackUi(0, null, loop = true)) }
        assertEquals("playing", Color.WHITE, canvasColor())
        update { it.copy(playback = null) }
        assertEquals("back", Color.RED, canvasColor())
    }

    /** The guide moves with the drawing when the camera tool moves the scene: it still covers what it guides. */
    @Test
    fun guide_throughTheCameraTool() {
        val state = lessonState(sampleLessonUi(guide = leftHalf(Color.RED, width = 1080, height = 1920)))
        checkNotNull(state.frame).layers.first().bitmap = leftHalf(Color.BLUE, width = 1080, height = 1920)
        show(state)
        val columns = List(10) { 0.07f + it / 10f }
        val before = columns.map { canvasColor(x = it) }
        assertEquals("control: the left half", 5, before.count { it == Color.RED })
        update { it.copy(tool = EditorTool.CAMERA, cameraEdit = CameraKey(0.2f, 0f, 1f, 0f)) }
        val after = columns.map { canvasColor(x = it) }
        assertTrue("the scene moved", before != after)
        assertTrue("the guide shows", Color.RED in after)
        assertTrue("over the whole drawing", Color.BLUE !in after)
    }

    private fun leftHalf(argb: Int, width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawRect(0f, 0f, width / 2f, height.toFloat(), Paint().apply { color = argb })
        }

    private fun drawOnCanvas() {
        val canvas = bounds(EditorTestTags.CANVAS)
        val area = bounds(EditorTestTags.CANVAS_AREA)
        val start = Offset(canvas.center.x - area.left, canvas.top - area.top + canvas.height / 4)
        composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput {
            down(start)
            moveBy(Offset(60f, 60f))
            moveBy(Offset(60f, 60f))
            up()
        }
        composeRule.waitForIdle()
    }

    @Test
    fun demo_showsImage_fingerDrawsNothing() {
        show(lessonState(sampleLessonUi(guide = image(Color.RED))))
        drawOnCanvas()
        assertEquals("control", listOf("stroke"), calls)
        assertEquals("told as the finger lands", 1, touches)
        update { it.copy(lesson = it.lesson?.copy(demoRunning = true, demo = image(Color.BLUE))) }
        assertEquals("over the guide", Color.BLUE, canvasColor())
        drawOnCanvas()
        assertEquals(listOf("stroke"), calls)
        // On another frame too: the example has nothing to do with the frame open.
        update { it.copy(frameIndex = 3) }
        assertEquals(Color.BLUE, canvasColor())
    }

    /** "Next step" under another finger: the step after it may be on the same frame. */
    @Test
    fun nextStep_whileDrawing_dropsTheStroke() {
        fun drawAcross(change: () -> Unit) {
            val canvas = bounds(EditorTestTags.CANVAS)
            val area = bounds(EditorTestTags.CANVAS_AREA)
            val start = Offset(canvas.center.x - area.left, canvas.top - area.top + canvas.height / 4)
            val node = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA)
            node.performTouchInput {
                down(start)
                moveBy(Offset(60f, 60f))
            }
            change()
            node.performTouchInput {
                moveBy(Offset(60f, 60f))
                up()
            }
            composeRule.waitForIdle()
        }
        // The lesson that arrives late leaves the stroke.
        show(lessonState(lesson = null))
        drawAcross { update { it.copy(lesson = sampleLessonUi()) } }
        assertEquals("the lesson arrives", listOf("stroke"), calls)

        drawAcross { update { it.copy(lesson = it.lesson?.copy(step = 3, stepsTaken = 1)) } }
        assertEquals(listOf("stroke"), calls)

        drawAcross {}
        assertEquals("the next stroke is drawn", listOf("stroke", "stroke"), calls)
    }

    @Test
    fun card_takesItsTouches() {
        show()
        val area = bounds(EditorTestTags.CANVAS_AREA)
        val title = composeRule.onNodeWithText("3 / 6").fetchSemanticsNode().boundsInWindow
        composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput {
            down(Offset(title.left - 60f - area.left, title.center.y - area.top))
            moveBy(Offset(0f, -200f))
            up()
        }
        composeRule.waitForIdle()
        assertEquals(emptyList<String>(), calls)
    }

    private fun assertToolsReachable() {
        val card = bounds(EditorTestTags.LESSON_CARD)
        val buttons = EditorTool.entries.associate { EditorTestTags.tool(it) to it.name } + mapOf(
            EditorTestTags.MORE to EditorSheet.MORE.name,
            EditorTestTags.COLOR to EditorSheet.COLOR.name,
            EditorTestTags.SIZE to EditorSheet.BRUSH.name,
            EditorTestTags.OPACITY to EditorSheet.COLOR.name,
            EditorTestTags.LAYERS to EditorSheet.LAYERS.name,
        )
        buttons.forEach { (tag, call) ->
            composeRule.onNodeWithTag(tag).performScrollTo()
            composeRule.waitForIdle()
            val button = bounds(tag)
            assertEquals("$tag shows whole", 48f, button.height / 3, 0.5f)
            assertTrue("$tag $button over the card $card", button.bottom <= card.top)
            calls.clear()
            composeRule.onNodeWithTag(tag).performClick()
            assertEquals(tag, listOf(call), calls)
        }
    }

    private fun assertChipsAndBarOffTheCard() {
        update {
            it.copy(ruler = Ruler(540f, 960f, 0f), symmetry = true)
        }
        val card = bounds(EditorTestTags.LESSON_CARD)
        listOf(
            EditorTestTags.RULER_CHIP to "ruler",
            EditorTestTags.SYMMETRY_CHIP to "symmetry",
        ).forEach { (tag, call) ->
            assertTrue("$tag over the card", bounds(tag).bottom <= card.top)
            calls.clear()
            composeRule.onNodeWithTag(tag).performClick()
            assertEquals(listOf(call), calls)
        }
        val frame = checkNotNull(uiState.value.frame)
        val cell = frame.layers.last()
        cell.bitmap = image(Color.BLUE, frame.width, frame.height)
        val lasso = listOf(PointF(382f, 686f), PointF(697f, 686f), PointF(697f, 1001f), PointF(382f, 1001f))
        val floating = checkNotNull(frame.liftSelection(cell.layerId, lasso))
        update { it.copy(tool = EditorTool.SELECT, selection = SelectionUi(floating)) }
        assertTrue("the bar over the card", bounds(EditorTestTags.SELECTION_BAR).bottom <= card.top)
        calls.clear()
        composeRule.onNodeWithTag(EditorTestTags.selectionAction(SelectionAction.DELETE)).performClick()
        assertEquals(listOf("delete"), calls)
    }

    @Test
    fun everyTool_reachable_offTheCard() {
        show()
        assertToolsReachable()
        assertChipsAndBarOffTheCard()
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun everyTool_reachable_offTheCard_small() {
        show()
        assertToolsReachable()
        assertChipsAndBarOffTheCard()
    }

    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun everyTool_reachable_offTheCard_unfolded() {
        show()
        assertToolsReachable()
        assertChipsAndBarOffTheCard()
        val card = bounds(EditorTestTags.LESSON_CARD)
        assertEquals("no wider than on the design", 387f, card.width / 3, 0.5f)
        assertEquals("in the middle", 673f / 2, card.center.x / 3, 0.5f)
    }

    @Test
    fun snackbar_offTheCard() {
        show()
        val scope = CoroutineScope(Dispatchers.Main)
        composeRule.runOnUiThread { scope.launch { snackbar.showSnackbar("A message") } }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithText("A message").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()
        val message = composeRule.onNodeWithText("A message").fetchSemanticsNode().boundsInWindow
        assertTrue("$message", message.bottom <= bounds(EditorTestTags.LESSON_CARD).top)
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_largeFont_buttonsShow() {
        show(fontScale = 1.5f)
        val card = bounds(EditorTestTags.LESSON_CARD)
        val area = bounds(EditorTestTags.CANVAS_AREA)
        assertTrue("no more than half of the area: $card of $area", card.height <= area.height / 2 + 1)
        listOf(EditorTestTags.LESSON_DEMO, EditorTestTags.LESSON_NEXT).forEach {
            val button = bounds(it)
            assertTrue("$it $button in $card", button.bottom <= card.bottom && button.left >= card.left)
            assertTrue("$it whole", button.height >= 143f)
        }
        // The instruction is longer than its place: it scrolls to its end.
        val text = composeRule.onNodeWithText(sampleLessonUi().instruction)
        val before = text.getUnclippedBoundsInRoot()
        assertTrue("longer than its place", before.bottom > (bounds(EditorTestTags.LESSON_NEXT).top / 3).dp)
        composeRule.onNode(hasScrollAction() and hasAnyDescendant(hasText(sampleLessonUi().instruction)))
            .performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        assertTrue("scrolled", text.getUnclippedBoundsInRoot().bottom < before.bottom)
        composeRule.onNodeWithTag(EditorTestTags.LESSON_NEXT).performClick()
        assertEquals(listOf("next"), calls)
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun nextStep_textFromItsTop() {
        show(fontScale = 1.5f)
        val card = bounds(EditorTestTags.LESSON_CARD).top / 3
        composeRule.onNode(hasScrollAction() and hasAnyDescendant(hasText(sampleLessonUi().instruction)))
            .performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        val left = composeRule.onNodeWithText(sampleLessonUi().title).getUnclippedBoundsInRoot()
        assertTrue("the title of the step left is scrolled away: $left", left.top < card.dp)
        val next = "The next step, as long as this one. ".repeat(10)
        update { it.copy(lesson = it.lesson?.copy(step = 3, title = "Stretch", instruction = next)) }
        val title = composeRule.onNodeWithText("Stretch").getUnclippedBoundsInRoot()
        assertTrue("the title of the new step shows: $title", title.top >= card.dp)
    }

    @Test
    fun failedCard_retry() {
        show(lessonState(LessonUi(step = 2, stepCount = 6, failed = true)))
        composeRule.onNodeWithText("The steps didn't load. You can still draw.").assertExists()
        assertTrue(!exists(EditorTestTags.LESSON_NEXT))
        composeRule.onNodeWithTag(EditorTestTags.LESSON_RETRY).performClick()
        assertEquals(listOf("retry"), calls)
        // While the steps load again the card stays, its button waits.
        update { it.copy(lesson = it.lesson?.copy(retrying = true)) }
        composeRule.onNodeWithTag(EditorTestTags.LESSON_RETRY).assertIsNotEnabled().performClick()
        assertEquals(listOf("retry"), calls)
        composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals("Step 3 of 6")
    }

    /** The sheet lies over the card, the tour too: its buttons do nothing under it. */
    @Test
    fun tourAndMenu_overTheCard() {
        show(lessonState().copy(tour = TourStep.DRAW))
        val card = bounds(EditorTestTags.LESSON_CARD)
        assertTrue(card.height > 0)
        composeRule.onNodeWithTag(EditorTestTags.LESSON_NEXT).performClick()
        assertEquals(emptyList<String>(), calls)
        update { it.copy(tour = null, sheet = EditorSheet.MORE) }
        composeRule.onNodeWithTag(EditorTestTags.LESSON_NEXT).performClick()
        assertEquals("the menu only closes", emptyList<String>(), calls)
    }
}
