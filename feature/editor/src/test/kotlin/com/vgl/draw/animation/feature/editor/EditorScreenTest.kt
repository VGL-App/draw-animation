package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.AspectRatio
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Layout of the stateless [EditorScreen] (plan T-018, section 4; spec editor, KB-1). The project is the design's: 48
 * frames, standing on frame 12. Places are read from `positionInRoot` and `size`, which `boundsInRoot` would clip to
 * the scroll area; [visible] is that clipped rectangle, for what the user really sees. A window smaller than the
 * test's is a box of that size at the top left: the screen lays itself out from the space it is given.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf<EditorUiState>(readyState())
    private val window = mutableStateOf<DpSize?>(null)
    private val darkTheme = mutableStateOf(false)
    private var onSurface = 0
    private var surface = 0

    private var backClicks = 0
    private var retryClicks = 0
    private var comingSoonCalls = 0
    private var playCalls = 0
    private var exportCalls = 0
    private var undoCalls = 0
    private var redoCalls = 0
    private val tools = mutableListOf<EditorTool>()
    private val toolAgain = mutableListOf<EditorTool>()
    private val frames = mutableListOf<Int>()
    private val sheets = mutableListOf<EditorSheet>()

    private fun show(state: EditorUiState = readyState(), size: DpSize? = null) {
        uiState.value = state
        window.value = size
        composeRule.setContent {
            AppTheme(darkTheme = darkTheme.value) {
                onSurface = MaterialTheme.colorScheme.onSurface.toArgb()
                surface = MaterialTheme.colorScheme.surface.toArgb()
                val current = window.value
                // A new window is a new screen: nothing remembered (scroll positions) carries over.
                key(current) {
                    Box(if (current == null) Modifier.fillMaxSize() else Modifier.size(current)) {
                        EditorScreen(
                            uiState = uiState.value,
                            snackbarHostState = remember { SnackbarHostState() },
                            onBack = { backClicks++ },
                            onRetry = { retryClicks++ },
                            onToolClick = { tools += it },
                            onFrameClick = { frames += it },
                            onStroke = { _, _ -> },
                            onComingSoon = { comingSoonCalls++ },
                            onExport = { exportCalls++ },
                            onUndo = { undoCalls++ },
                            onRedo = { redoCalls++ },
                            onToolAgain = { toolAgain += it },
                            sheetActions = EditorSheetActions(onSheetOpen = { sheets += it }),
                            timelineActions = EditorTimelineActions(onPlay = { playCalls++ }),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** The whole element, also the part scrolled out of sight. */
    private fun rect(node: SemanticsNode): Rect =
        Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))

    private fun rect(tag: String): Rect = rect(node(tag))

    /** The part of the element that shows. */
    private fun visible(tag: String): Rect = node(tag).boundsInRoot

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun dp(px: Float): Float = px / px(1.dp)

    private fun describe(rect: Rect): String =
        "(${dp(rect.left)}, ${dp(rect.top)}) ${dp(rect.width)} x ${dp(rect.height)} dp"

    private fun assertSizeNear(message: String, width: Dp, height: Dp, rect: Rect) {
        assertTrue(
            "$message: expected $width x $height, was ${describe(rect)}",
            abs(px(width) - rect.width) <= px(1.dp) && abs(px(height) - rect.height) <= px(1.dp),
        )
    }

    /** At least [width] x [height]; half a pixel is allowed for rounding. */
    private fun assertAtLeast(message: String, width: Dp, height: Dp, rect: Rect) {
        assertTrue(
            "$message: expected at least $width x $height, was ${describe(rect)}",
            rect.width >= px(width) - 0.5f && rect.height >= px(height) - 0.5f,
        )
    }

    private fun assertInside(message: String, inner: Rect, outer: Rect) {
        assertTrue(
            "$message: ${describe(inner)} not inside ${describe(outer)}",
            inner.left >= outer.left - 0.5f &&
                inner.top >= outer.top - 0.5f &&
                inner.right <= outer.right + 0.5f &&
                inner.bottom <= outer.bottom + 0.5f,
        )
    }

    private fun frameThumbs() = SemanticsMatcher("tag starts with editor_frame_") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("editor_frame_") == true
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun drawWindow(): Bitmap {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun assertColor(message: String, expected: Int, actual: Int) {
        val close = abs(android.graphics.Color.red(expected) - android.graphics.Color.red(actual)) <= 2 &&
            abs(android.graphics.Color.green(expected) - android.graphics.Color.green(actual)) <= 2 &&
            abs(android.graphics.Color.blue(expected) - android.graphics.Color.blue(actual)) <= 2
        assertTrue("$message: expected #%08X, was #%08X".format(expected, actual), close)
    }

    @Test
    fun allControls_present() {
        show()
        val tags = listOf(
            EditorTestTags.SCREEN,
            EditorTestTags.BACK,
            EditorTestTags.STATUS,
            EditorTestTags.UNDO,
            EditorTestTags.REDO,
            EditorTestTags.EXPORT,
            EditorTestTags.CANVAS,
            EditorTestTags.TOOLBAR,
            EditorTestTags.MORE,
            EditorTestTags.OPTIONS,
            EditorTestTags.COLOR,
            EditorTestTags.SIZE,
            EditorTestTags.OPACITY,
            EditorTestTags.LAYERS,
            EditorTestTags.TIMELINE,
            EditorTestTags.ONION,
            EditorTestTags.PLAY,
            EditorTestTags.FPS,
            EditorTestTags.DUPLICATE,
            EditorTestTags.FRAMES,
            EditorTestTags.ADD_FRAME,
        ) + TOOL_TAGS
        tags.forEach { assertTrue("$it is on the screen", exists(it)) }
        assertEquals(
            listOf(
                "editor_tool_brush",
                "editor_tool_eraser",
                "editor_tool_fill",
                "editor_tool_select",
                "editor_tool_shape",
                "editor_tool_text",
                "editor_tool_camera",
            ),
            TOOL_TAGS,
        )
        assertFalse(exists(EditorTestTags.RETRY))

        listOf("Bouncing ball", "Frame 12 / 48 · saved", "Export", "Onion 2 · 1", "12 / 48", "12 fps", "8").forEach {
            composeRule.onNodeWithText(it, useUnmergedTree = true).assertExists()
        }

        // The eight thumbnails of the design, the current frame fourth, each whole inside the strip.
        val strip = rect(EditorTestTags.FRAMES)
        val thumbs = composeRule.onAllNodes(frameThumbs()).fetchSemanticsNodes()
        assertEquals(
            (8..15).map { EditorTestTags.frame(it) },
            thumbs.map { it.config[SemanticsProperties.TestTag] },
        )
        thumbs.forEach { assertInside("thumbnail ${it.config[SemanticsProperties.TestTag]}", rect(it), strip) }
        composeRule.onNodeWithTag(EditorTestTags.frame(SAMPLE_FRAME_INDEX)).assertIsSelected()
        assertEquals(1, composeRule.onAllNodes(frameThumbs() and isSelected()).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).assertIsSelected()
    }

    @Test
    fun canvas916_atLeastHalfHeight() {
        show()
        val canvas = rect(EditorTestTags.CANVAS)
        // Half of 891 dp; the design draws 288 x 512 dp.
        assertTrue("canvas ${describe(canvas)} under half the height", canvas.height >= px(446.dp))
        assertSizeNear("canvas", 288.dp, 512.dp, canvas)
    }

    @Test
    fun canvas916_withStripSpace_sameSize() {
        // The ad strip of T-040 and its gap take 72 dp of the height.
        show(size = DpSize(411.dp, (891 - 72).dp))
        assertSizeNear("canvas with the strip space", 288.dp, 512.dp, rect(EditorTestTags.CANVAS))
    }

    @Test
    fun canvasRatio_kept() {
        show(readyState(project = sampleProject(aspectRatio = AspectRatio.LANDSCAPE_16_9)))
        assertSizeNear("16:9 canvas", 288.dp, 162.dp, rect(EditorTestTags.CANVAS))
        assertCanvasBetweenBars()

        uiState.value = readyState(project = sampleProject(aspectRatio = AspectRatio.SQUARE_1_1))
        composeRule.waitForIdle()
        assertSizeNear("1:1 canvas", 288.dp, 288.dp, rect(EditorTestTags.CANVAS))
        assertCanvasBetweenBars()
    }

    private fun assertCanvasBetweenBars() {
        val canvas = rect(EditorTestTags.CANVAS)
        val toolbar = rect(EditorTestTags.TOOLBAR)
        val options = rect(EditorTestTags.OPTIONS)
        val timeline = rect(EditorTestTags.TIMELINE)
        assertTrue("canvas ${describe(canvas)} right of the toolbar ${describe(toolbar)}", canvas.left >= toolbar.right)
        assertTrue("canvas ${describe(canvas)} left of the options ${describe(options)}", canvas.right <= options.left)
        assertTrue("canvas ${describe(canvas)} above the timeline ${describe(timeline)}", canvas.bottom <= timeline.top)
        assertTrue("canvas ${describe(canvas)} under the top bar", canvas.top >= rect(EditorTestTags.BACK).bottom)
    }

    @Test
    fun toolsAndOptions_48dp_noOverlap() {
        show()
        listOf(LEFT_TAGS, RIGHT_TAGS).forEach { column ->
            val rects = column.map { rect(it) }
            column.zip(rects).forEach { (tag, rect) -> assertAtLeast(tag, 48.dp, 48.dp, rect) }
            rects.zipWithNext().forEachIndexed { index, (above, below) ->
                assertTrue(
                    "${column[index + 1]} ${describe(
                        below,
                    )} starts above the end of ${column[index]} ${describe(above)}",
                    below.top >= above.bottom - 0.5f,
                )
            }
        }
        assertEquals(8, LEFT_TAGS.size)
        assertEquals(4, RIGHT_TAGS.size)
    }

    @Test
    @Config(qualifiers = "en-w891dp-h891dp-xxhdpi")
    fun everyControl_reachable() {
        // Window, then the least canvas height there: 360 x 640, the same without the system bars, two phones turned
        // on their side (the second with a 3-button bar at the side), and half of a split screen.
        val windows = listOf(
            DpSize(360.dp, 640.dp) to 300.dp,
            DpSize(360.dp, 568.dp) to 300.dp,
            DpSize(640.dp, 312.dp) to 160.dp,
            DpSize(592.dp, 336.dp) to 180.dp,
            DpSize(360.dp, 320.dp) to 100.dp,
        )
        show(size = windows.first().first)
        windows.forEach { (size, minCanvasHeight) ->
            window.value = size
            composeRule.waitForIdle()
            val name = "${size.width} x ${size.height}"
            val all = Rect(0f, 0f, px(size.width), px(size.height))

            // Inside a scroll area: scrolled to first.
            (LEFT_TAGS + RIGHT_TAGS + TIMELINE_BUTTON_TAGS).forEach { tag ->
                composeRule.onNodeWithTag(tag).performScrollTo()
                composeRule.waitForIdle()
                assertAtLeast("$name: $tag shows", 48.dp, 48.dp, visible(tag))
                assertInside("$name: $tag", visible(tag), all)
            }
            // Outside every scroll area: always there.
            listOf(
                EditorTestTags.BACK,
                EditorTestTags.UNDO,
                EditorTestTags.REDO,
                EditorTestTags.EXPORT,
            ).forEach { tag ->
                assertAtLeast("$name: $tag shows", 48.dp, 48.dp, visible(tag))
                assertInside("$name: $tag", visible(tag), all)
            }
            assertAtLeast("$name: add frame shows", 36.dp, 64.dp, visible(EditorTestTags.ADD_FRAME))
            assertInside("$name: add frame", visible(EditorTestTags.ADD_FRAME), all)

            val canvas = rect(EditorTestTags.CANVAS)
            assertInside("$name: canvas", canvas, all)
            listOf(EditorTestTags.TOOLBAR, EditorTestTags.OPTIONS, EditorTestTags.TIMELINE).forEach { tag ->
                assertFalse(
                    "$name: canvas ${describe(canvas)} overlaps $tag ${describe(visible(tag))}",
                    canvas.overlaps(visible(tag)),
                )
            }
            assertTrue(
                "$name: canvas ${describe(canvas)} lower than $minCanvasHeight",
                canvas.height >= px(minCanvasHeight),
            )
            // The canvas keeps 9:16.
            assertTrue(
                "$name: canvas ${describe(canvas)} is not 9:16",
                abs(canvas.width * 16f / 9f - canvas.height) <= px(1.dp),
            )
        }
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_canvasAtLeastHalfHeight() {
        show()
        val canvas = rect(EditorTestTags.CANVAS)
        assertTrue("canvas ${describe(canvas)} under half of 640 dp", canvas.height >= px(320.dp))
        assertTrue("canvas ${describe(canvas)} is not 9:16", abs(canvas.width * 16f / 9f - canvas.height) <= px(1.dp))
    }

    @Test
    fun small_exportIsIconWithLabel() {
        show(size = DpSize(360.dp, 640.dp))
        composeRule.onNodeWithTag(EditorTestTags.EXPORT).assertContentDescriptionEquals("Export")
        assertTrue(composeRule.onAllNodesWithText("Export", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())

        // Control: at the design's 411 dp the button has its text.
        window.value = null
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Export", useUnmergedTree = true).assertExists()
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi", fontScale = 2.0f)
    fun largeText_statusNotCut() {
        show()
        val status = rect(EditorTestTags.STATUS)
        val canvas = rect(EditorTestTags.CANVAS)
        // bodySmall has a 16 sp line: 32 dp at twice the font size.
        assertTrue("status ${describe(status)} lower than its line", status.height >= px(32.dp) - 0.5f)
        assertTrue(
            "status ${describe(status)} reaches under the canvas top ${dp(canvas.top)}",
            status.bottom <= canvas.top,
        )
        assertInside("status inside the screen", status, rect(EditorTestTags.SCREEN))
    }

    @Test
    fun statusLine_followsSaveStatus() {
        show()
        // The text of the design.
        composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals("Frame 12 / 48 · saved")

        uiState.value = readyState(saveStatus = SaveStatus.UNSAVED)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals("Frame 12 / 48")

        uiState.value = readyState(saveStatus = SaveStatus.FAILED)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals("Frame 12 / 48 · unsaved")
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun statusLine_longestText_notCut() {
        assertStatusLinesNotCut(
            saved = "Frame %1\$d / %2\$d · saved",
            unsaved = "Frame %1\$d / %2\$d",
            failed = "Frame %1\$d / %2\$d · unsaved",
        )
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-xxhdpi")
    fun statusLine_longestText_notCut_vi() {
        assertStatusLinesNotCut(
            saved = "Khung %1\$d / %2\$d · đã lưu",
            unsaved = "Khung %1\$d / %2\$d",
            failed = "Khung %1\$d / %2\$d · chưa lưu",
        )
    }

    /**
     * The status line on the last frame of a project of 99 frames, in every save status, and of 240 frames, saved and
     * not saved yet: the text is the one of that status ([saved], [unsaved], [failed] with the two numbers), on one
     * line, not cut.
     */
    private fun assertStatusLinesNotCut(saved: String, unsaved: String, failed: String) {
        val texts = mapOf(SaveStatus.SAVED to saved, SaveStatus.UNSAVED to unsaved, SaveStatus.FAILED to failed)
        val cases = SaveStatus.entries.map { 99 to it } + listOf(240 to SaveStatus.SAVED, 240 to SaveStatus.UNSAVED)
        show(readyState(project = sampleProject(frameCount = 99), frameIndex = 98))
        cases.forEach { (frameCount, status) ->
            uiState.value = readyState(
                project = sampleProject(frameCount = frameCount),
                frameIndex = frameCount - 1,
                saveStatus = status,
            )
            composeRule.waitForIdle()
            val expected = texts.getValue(status).format(frameCount, frameCount)
            // Control: the line measured is the one of this status.
            composeRule.onNodeWithTag(EditorTestTags.STATUS).assertTextEquals(expected)
            val layout = textLayout(node(EditorTestTags.STATUS))
            assertEquals("\"$expected\" on one line", 1, layout.lineCount)
            assertFalse("\"$expected\" is cut", layout.isLineEllipsized(0))
        }
    }

    @Test
    @Config(qualifiers = "en-w891dp-h891dp-xxhdpi")
    fun currentFrame_visible() {
        show(
            readyState(project = sampleProject(aspectRatio = AspectRatio.LANDSCAPE_16_9)),
            size = DpSize(640.dp, 312.dp),
        )
        val strip = rect(EditorTestTags.FRAMES)
        val current = EditorTestTags.frame(SAMPLE_FRAME_INDEX)
        composeRule.onNodeWithTag(current).assertIsSelected()
        assertInside("current frame", rect(current), strip)
        assertEquals(rect(current), visible(current))
        assertInside("strip", strip, Rect(0f, 0f, px(640.dp), px(312.dp)))
    }

    @Test
    fun dark_titleUsesOnSurface() {
        darkTheme.value = true
        show()
        val title = composeRule.onNodeWithText("Bouncing ball", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("title color", onSurface, textLayout(title).layoutInput.style.color.toArgb())

        val bitmap = drawWindow()
        // The bar of the back arrow crosses the middle of its button.
        val back = node(EditorTestTags.BACK).boundsInWindow
        assertColor("back arrow", onSurface, bitmap.getPixel(back.center.x.toInt(), back.center.y.toInt()))
        // Beside the arrow, the screen's own background.
        assertColor(
            "top bar background",
            surface,
            bitmap.getPixel((back.left + px(4.dp)).toInt(), (back.top + px(4.dp)).toInt()),
        )
        // The dark theme was really on: the two colors differ, and the text one is the light one.
        assertTrue(android.graphics.Color.red(onSurface) > android.graphics.Color.red(surface) + 100)
    }

    @Test
    fun exportOff_noButton() {
        show(readyState(exportEnabled = true))
        // Control: with the flag on the button is there.
        assertTrue(exists(EditorTestTags.EXPORT))

        uiState.value = readyState(exportEnabled = false)
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.EXPORT))
        assertTrue(composeRule.onAllNodesWithText("Export", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
        // The rest of the top bar stays.
        assertTrue(exists(EditorTestTags.UNDO))
        assertTrue(exists(EditorTestTags.REDO))
    }

    @Test
    fun timelineControls_neverCallComingSoon() {
        show()
        // Every button of the timeline works now: "Add frame" and "Duplicate frame" (plan T-030,
        // EditorTimelineSelectionTest.addAndDuplicate_callTheirCallbacks_notComingSoon), and play (plan T-035,
        // EditorPlaybackScreenTest): play plays, it does not say "Coming soon".
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        assertEquals(1, playCalls)
        assertEquals(0, comingSoonCalls)
        // "More", the swatch, the size and the opacity open their sheet or menu now (T-060), the onion chip its
        // sheet (T-029) and the frame rate chip its own (T-031): they do not say "Coming soon"
        // (EditorEraserColorSheetsTest.optionsColumn_opensSheets_showsColor, moreButton_opensClosesAndCancels,
        // EditorOnionSheetTest.chip_opensOnionSheet, EditorFrameRateSheetTest.chip_opensFrameRateSheet_notComingSoon).
        listOf(
            EditorTestTags.FPS,
            EditorTestTags.ONION,
            EditorTestTags.MORE,
            EditorTestTags.COLOR,
            EditorTestTags.SIZE,
            EditorTestTags.OPACITY,
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag).performClick()
            composeRule.waitForIdle()
            assertEquals("calls after $tag", 0, comingSoonCalls)
        }
        // The tool already chosen is no longer this screen's to answer: it asks the view model, which says "Coming
        // soon" for a tool without sheet (EditorToolsTest, EditorRouteTest.toolAgain_notBuiltTool_showsComingSoon).
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).performClick()
        composeRule.waitForIdle()
        assertEquals(0, comingSoonCalls)
        assertEquals(listOf(EditorTool.BRUSH), toolAgain)
        assertTrue(tools.isEmpty())
        assertTrue(frames.isEmpty())
        assertEquals(0, backClicks)
    }

    @Test
    fun layersCell_opensLayersSheet() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.LAYERS).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorSheet.LAYERS), sheets)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun export_callsOnExport() {
        show()
        assertEquals(0, exportCalls)
        composeRule.onNodeWithTag(EditorTestTags.EXPORT).performClick()
        composeRule.waitForIdle()
        assertEquals(1, exportCalls)
        assertEquals(0, comingSoonCalls)
        assertEquals(0, backClicks)
    }

    @Test
    fun undoRedo_disabled() {
        show(readyState(canUndo = true, canRedo = true))
        // Control: with something to undo and redo, both buttons are on.
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsEnabled()
        composeRule.onNodeWithTag(EditorTestTags.REDO).assertIsEnabled()

        uiState.value = readyState()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.REDO).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.UNDO).performClick()
        composeRule.onNodeWithTag(EditorTestTags.REDO).performClick()
        assertEquals(0, comingSoonCalls)
        assertEquals(0, undoCalls)
        assertEquals(0, redoCalls)
    }

    @Test
    fun undoRedo_callTheirCallbacks() {
        show(readyState(canUndo = true, canRedo = true))

        composeRule.onNodeWithTag(EditorTestTags.UNDO).performClick()
        composeRule.waitForIdle()
        assertEquals(1, undoCalls)
        assertEquals(0, redoCalls)

        composeRule.onNodeWithTag(EditorTestTags.REDO).performClick()
        composeRule.waitForIdle()
        assertEquals(1, undoCalls)
        assertEquals(1, redoCalls)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun otherTool_selects() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).assertIsNotSelected()

        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorTool.ERASER), tools)
        assertEquals(0, comingSoonCalls)

        // The screen has no state of its own: the new tool shows once the state has it.
        uiState.value = readyState(tool = EditorTool.ERASER)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).assertIsNotSelected()

        // A thumbnail asks for its frame.
        composeRule.onNodeWithTag(EditorTestTags.frame(9)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(9), frames)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun failed_showsMessageAndRetry() {
        show(EditorUiState.Failed)
        composeRule.onNodeWithText("Can't open this project.").assertExists()
        composeRule.onNodeWithText("Try again", useUnmergedTree = true).assertExists()
        assertFalse(exists(EditorTestTags.CANVAS))
        assertFalse(exists(EditorTestTags.EXPORT))

        composeRule.onNodeWithTag(EditorTestTags.RETRY).performClick()
        composeRule.waitForIdle()
        assertEquals(1, retryClicks)
        assertEquals(0, backClicks)

        composeRule.onNodeWithTag(EditorTestTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, backClicks)
        assertEquals(1, retryClicks)
    }

    private companion object {
        val TOOL_TAGS = EditorTool.entries.map { EditorTestTags.tool(it) }

        /** The eight buttons of the toolbar, top to bottom. */
        val LEFT_TAGS = TOOL_TAGS + EditorTestTags.MORE

        /** The four entries of the options column, top to bottom. */
        val RIGHT_TAGS =
            listOf(EditorTestTags.COLOR, EditorTestTags.SIZE, EditorTestTags.OPACITY, EditorTestTags.LAYERS)

        /** The buttons of the timeline's row of buttons. */
        val TIMELINE_BUTTON_TAGS =
            listOf(EditorTestTags.ONION, EditorTestTags.PLAY, EditorTestTags.FPS, EditorTestTags.DUPLICATE)
    }
}
