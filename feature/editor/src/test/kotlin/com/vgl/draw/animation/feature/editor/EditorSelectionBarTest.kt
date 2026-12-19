package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.SelectionMode
import com.vgl.draw.animation.feature.editor.drawing.liftSelection
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The selection bar and the box of the selection on the stateless [EditorScreen] (plan T-062, section 4; spec editor,
 * KB-5, criterion 1). Numbers are the design's (design/context/EditorScreen_tool-select_light.md) on its 411 x 891
 * frame: the bar is 296 x 48 dp, its middle on the middle of the screen, 16 dp above the timeline; six buttons of
 * 48 dp; the corners of the box carry 10 dp handles filled with the `canvas` token (white in the light theme,
 * #FAFAF7 in the dark one, design/context/EditorScreen_tool-select_dark.md) with a 2 dp `secondary` line (plan T-064).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorSelectionBarTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val project = sampleProject()
    private val modes = mutableListOf<SelectionMode>()
    private var flips = 0
    private var copies = 0
    private var deletes = 0
    private var secondary = 0
    private var paper = 0

    /** Frame 1 with a ball of the design's, lifted inside the design's box (382..697, 686..1001 px). */
    private fun selected(): EditorUiState.Ready {
        val frame: FrameContent = sampleFrameContent(project, 0)
        val cell = frame.layers.last()
        cell.bitmap = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawCircle(
                540f,
                844f,
                105f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 15f
                    color = 0xFF1A1C22.toInt()
                },
            )
        }
        val lasso = listOf(PointF(382f, 686f), PointF(697f, 686f), PointF(697f, 1001f), PointF(382f, 1001f))
        val floating = frame.liftSelection(cell.layerId, lasso)
        assertNotNull("lifted", floating)
        floating!!
        return readyState(project, frameIndex = 0, tool = EditorTool.SELECT, frame = frame)
            .copy(selection = SelectionUi(floating))
    }

    private val uiState = mutableStateOf(readyState(project, frameIndex = 0, tool = EditorTool.SELECT))

    private fun show(state: EditorUiState.Ready, darkTheme: Boolean = false) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = darkTheme) {
                secondary = MaterialTheme.colorScheme.secondary.toArgb()
                paper = AppTheme.colors.canvas.toArgb()
                EditorScreen(
                    uiState = uiState.value,
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onRetry = {},
                    onToolClick = {},
                    onFrameClick = {},
                    onStroke = { _, _ -> },
                    onComingSoon = {},
                    sheetActions = EditorSheetActions(
                        onSelectionModeChange = { modes += it },
                        onSelectionFlip = { flips++ },
                        onSelectionCopy = { copies++ },
                        onSelectionDelete = { deletes++ },
                    ),
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun dp(px: Float): Float = px / composeRule.density.density

    private fun assertNear(message: String, expected: Float, actual: Float, within: Float = 1f) =
        assertTrue("$message: expected $expected, was $actual", abs(expected - actual) <= within)

    @Test
    fun bar_onlyWithSelection_matchesDesign() {
        show(uiState.value)
        assertFalse("no selection, no bar", exists(EditorTestTags.SELECTION_BAR))
        uiState.value = selected()
        composeRule.waitForIdle()
        val bar = node(EditorTestTags.SELECTION_BAR)
        assertNear("width", 296f, dp(bar.size.width.toFloat()))
        assertNear("height", 48f, dp(bar.size.height.toFloat()))
        val screen = node(EditorTestTags.SCREEN)
        val middle = bar.positionInRoot.x + bar.size.width / 2f
        assertNear("middle", dp(screen.size.width / 2f), dp(middle), within = 2f)
        val timeline = node(EditorTestTags.TIMELINE)
        assertNear(
            "16 dp above the timeline",
            16f,
            dp(timeline.positionInRoot.y - (bar.positionInRoot.y + bar.size.height)),
            within = 2f,
        )
        var left = Float.NEGATIVE_INFINITY
        SelectionAction.entries.forEach { action ->
            val button = node(EditorTestTags.selectionAction(action))
            assertNear("$action width", 48f, dp(button.size.width.toFloat()))
            assertNear("$action height", 48f, dp(button.size.height.toFloat()))
            assertTrue("$action in the design's order", button.positionInRoot.x > left)
            left = button.positionInRoot.x
            val description = button.config.getOrNull(SemanticsProperties.ContentDescription)
            assertTrue("$action has a name", !description.isNullOrEmpty())
        }
        assertEquals(
            "the mode chosen is selected",
            true,
            node(EditorTestTags.selectionAction(SelectionAction.MOVE)).config.getOrNull(SemanticsProperties.Selected),
        )
        assertEquals(
            false,
            node(EditorTestTags.selectionAction(SelectionAction.RESIZE)).config.getOrNull(SemanticsProperties.Selected),
        )
    }

    /** The low frame: the bar lies beside the toolbar, not under it, whole and above the timeline. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_barBesideToolbar_whole() {
        show(selected())
        val bar = node(EditorTestTags.SELECTION_BAR)
        val toolbar = node(EditorTestTags.TOOLBAR)
        val screen = node(EditorTestTags.SCREEN)
        val barLeft = dp(bar.positionInRoot.x)
        val toolbarRight = dp(toolbar.positionInRoot.x + toolbar.size.width)
        assertTrue("bar from $barLeft, toolbar to $toolbarRight", barLeft >= toolbarRight - 0.5f)
        assertTrue("bar whole", dp(bar.positionInRoot.x + bar.size.width) <= dp(screen.size.width.toFloat()))
        val timeline = node(EditorTestTags.TIMELINE)
        assertTrue("above the timeline", bar.positionInRoot.y + bar.size.height <= timeline.positionInRoot.y)
    }

    @Test
    fun bar_buttonsReport() {
        show(selected())
        listOf(SelectionAction.RESIZE, SelectionAction.ROTATE, SelectionAction.MOVE).forEach {
            composeRule.onNodeWithTag(EditorTestTags.selectionAction(it)).performClick()
        }
        listOf(SelectionAction.FLIP, SelectionAction.COPY, SelectionAction.DELETE).forEach {
            composeRule.onNodeWithTag(EditorTestTags.selectionAction(it)).performClick()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(SelectionMode.RESIZE, SelectionMode.ROTATE, SelectionMode.MOVE), modes)
        assertEquals(listOf(1, 1, 1), listOf(flips, copies, deletes))
    }

    @Test
    fun box_handlesCanvasWithSecondaryLine_light() = assertHandles(darkTheme = false, designFill = 0xFFFFFFFF.toInt())

    @Test
    fun box_handlesCanvasWithSecondaryLine_dark() = assertHandles(darkTheme = true, designFill = 0xFFFAFAF7.toInt())

    /** The handle at the top left corner of the box: [designFill], the theme's `canvas`, and a `secondary` line. */
    private fun assertHandles(darkTheme: Boolean, designFill: Int) {
        show(selected(), darkTheme)
        assertEquals("canvas token", designFill, paper)
        val canvas = node(EditorTestTags.CANVAS)
        val scale = canvas.size.width / CANVAS_WIDTH
        // The top left corner of the box, in the window.
        val corner = canvas.positionInWindow + Offset(382f * scale, 686f * scale)
        val view = composeRule.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        val density = composeRule.density.density
        assertEquals(
            "handle middle",
            Integer.toHexString(designFill),
            Integer.toHexString(image.getPixel(corner.x.toInt(), corner.y.toInt()) or OPAQUE),
        )
        val line = image.getPixel((corner.x - 4.5f * density).toInt(), corner.y.toInt())
        assertTrue(
            "handle line #${Integer.toHexString(line)} is secondary #${Integer.toHexString(secondary)}",
            abs(Color.red(line) - Color.red(secondary)) <= 8 &&
                abs(Color.green(line) - Color.green(secondary)) <= 8 &&
                abs(Color.blue(line) - Color.blue(secondary)) <= 8,
        )
    }

    private companion object {
        const val CANVAS_WIDTH = 1080f
        const val OPAQUE = 0xFF000000.toInt()
    }
}
