package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.Stroke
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
 * The "Brush" sheet of the stateless [EditorScreen] (plan T-022, section 4; spec editor, KB-2). Numbers are the
 * design's (design/context/EditorScreen_tool-brush_light.md), on its 411 x 891 frame. Places are read from
 * `positionInRoot` and `size`; colors from the window drawn into a bitmap.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorSheetsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(sheet = EditorSheet.BRUSH))
    private var primaryContainer = 0
    private var surfaceContainer = 0

    private var comingSoonCalls = 0
    private var dismissCalls = 0
    private val tools = mutableListOf<EditorTool>()
    private val toolAgain = mutableListOf<EditorTool>()
    private val brushes = mutableListOf<BrushKind>()
    private val sizes = mutableListOf<Int>()
    private val opacities = mutableListOf<Int>()
    private val stabilizers = mutableListOf<Int>()
    private val pressures = mutableListOf<Boolean>()
    private val strokes = mutableListOf<Stroke>()

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primaryContainer = MaterialTheme.colorScheme.primaryContainer.toArgb()
                surfaceContainer = MaterialTheme.colorScheme.surfaceContainer.toArgb()
                Box(Modifier.fillMaxSize()) {
                    EditorScreen(
                        uiState = uiState.value,
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onRetry = {},
                        onToolClick = { tools += it },
                        onFrameClick = {},
                        onStroke = { _, stroke -> strokes += stroke },
                        onComingSoon = { comingSoonCalls++ },
                        onToolAgain = { toolAgain += it },
                        sheetActions = EditorSheetActions(
                            onDismiss = { dismissCalls++ },
                            onBrushClick = { brushes += it },
                            onBrushSizeChange = { sizes += it },
                            onOpacityChange = { opacities += it },
                            onStabilizerChange = { stabilizers += it },
                            onPressureChange = { pressures += it },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun rect(tag: String): Rect = node(tag).let {
        Rect(it.positionInRoot, Size(it.size.width.toFloat(), it.size.height.toFloat()))
    }

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun dp(px: Float): Float = px / px(1.dp)

    private fun assertNear(message: String, expected: Dp, actualPx: Float) {
        assertTrue("$message: expected $expected, was ${dp(actualPx)} dp", abs(px(expected) - actualPx) <= px(1.dp))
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

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun string(id: Int, vararg args: Any): String = composeRule.activity.getString(id, *args)

    @Test
    fun brushSheet_hasTwelveBrushesThreeSlidersAndSwitch() {
        show()
        val names = listOf(
            "Pencil", "Ink", "Marker", "Airbrush", "Soft", "Pixel", "Calligraphy", "Chalk",
            "Watercolor", "Glow", "Grain", "Spray",
        )
        val tiles = BrushKind.entries.map { rect(EditorTestTags.brush(it)) }
        BrushKind.entries.forEachIndexed { index, kind ->
            val texts = node(EditorTestTags.brush(kind)).config.getOrNull(SemanticsProperties.Text).orEmpty()
            assertEquals(names[index], texts.joinToString { it.text })
        }
        // Left to right, then top to bottom: four on each row.
        tiles.chunked(4).forEach { row ->
            row.zipWithNext { a, b -> assertTrue(a.right <= b.left && abs(a.top - b.top) < 1f) }
        }
        assertTrue(tiles[0].bottom <= tiles[4].top)
        assertTrue(tiles[4].bottom <= tiles[8].top)
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.PENCIL)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SIZE).assert(hasText("Size")).assert(hasText("8 px"))
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_OPACITY).assert(hasText("Opacity")).assert(hasText("100%"))
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_STABILIZER).assert(hasText("Stabilizer"))
            .assert(hasText("30%"))
        composeRule.onNodeWithTag(EditorTestTags.PRESSURE).assert(hasText("Pressure from stylus")).assertIsOn()

        // Control: no sheet, no node of it.
        uiState.value = readyState()
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.SHEET))
        assertFalse(exists(EditorTestTags.SLIDER_SIZE))
    }

    @Test
    fun toolAgain_callsOnToolAgain() {
        show(readyState())
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorTool.BRUSH), toolAgain)
        uiState.value = readyState(tool = EditorTool.ERASER)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).performClick()
        uiState.value = readyState(tool = EditorTool.FILL)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.FILL)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorTool.BRUSH, EditorTool.ERASER, EditorTool.FILL), toolAgain)
        // The stateless screen only reports; the view model decides what a tool without sheet shows.
        assertTrue(tools.isEmpty())
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun brushSheet_reportsActions() {
        show(readyState(sheet = EditorSheet.BRUSH, brush = BrushSettings(kind = BrushKind.INK), pressureOn = false))
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.INK)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.PRESSURE).assertIsOff()

        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.CHALK)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.PRESSURE).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(BrushKind.CHALK), brushes)
        assertEquals(listOf(true), pressures)
        assertEquals(1, dismissCalls)
        assertEquals(0, comingSoonCalls)
    }

    /** A screen reader reads the label of a slider once, then its value: no description repeats the label. */
    @Test
    fun slider_labelReadOnce() {
        show()
        val config = node(EditorTestTags.SLIDER_SIZE).config
        assertEquals(null, config.getOrNull(SemanticsProperties.ContentDescription))
        assertEquals(listOf("Size", "8 px"), config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text })
        assertEquals("8 px", config.getOrNull(SemanticsProperties.StateDescription))
    }

    @Test
    fun slider_setProgressAndDrag() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SIZE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        composeRule.waitForIdle()
        assertEquals(listOf(40), sizes)

        composeRule.onNodeWithTag(EditorTestTags.SLIDER_OPACITY).performTouchInput { swipe(centerLeft, center) }
        composeRule.waitForIdle()
        assertTrue("opacity after the drag: $opacities", opacities.last() in 49..52)

        composeRule.onNodeWithTag(EditorTestTags.SLIDER_STABILIZER).performTouchInput {
            click(Offset(width - 1f, height / 2f))
        }
        composeRule.waitForIdle()
        assertEquals(100, stabilizers.last())
    }

    @Test
    fun brushSheet_matchesDesignNumbers() {
        show(readyState(sheet = EditorSheet.BRUSH, brush = BrushSettings(kind = BrushKind.INK)))
        val screen = rect(EditorTestTags.SCREEN)
        val sheet = rect(EditorTestTags.SHEET)
        // 508 of T-022 plus a row of 62 and a gap of 8.
        assertNear("sheet height", 578.dp, sheet.height)
        assertNear("sheet bottom", 0.dp, screen.bottom - sheet.bottom)
        assertNear("sheet width", 411.dp, sheet.width)

        val first = rect(EditorTestTags.brush(BrushKind.PENCIL))
        val second = rect(EditorTestTags.brush(BrushKind.INK))
        assertNear("first brush from the left", 24.dp, first.left)
        assertNear("first brush from the top of the sheet", 96.dp, first.top - sheet.top)
        assertNear("brush height", 62.dp, first.height)
        assertNear("gap between brushes", 8.dp, second.left - first.right)
        assertNear("brush width", 84.75.dp, first.width)
        val size = rect(EditorTestTags.SLIDER_SIZE)
        assertNear("size slider height", 48.dp, size.height)
        assertNear(
            "size slider below the brushes",
            16.dp,
            size.top - rect(EditorTestTags.brush(BrushKind.WATERCOLOR)).bottom,
        )
        assertNear("close button", 48.dp, rect(EditorTestTags.SHEET_CLOSE).width)
        assertNear("close button from the right", 12.dp, sheet.right - rect(EditorTestTags.SHEET_CLOSE).right)

        val window = drawWindow()
        val inChosen = Offset(second.left + px(6.dp), second.center.y)
        val inOther = Offset(first.left + px(6.dp), first.center.y)
        assertColor("chosen brush", primaryContainer, window.getPixel(inChosen.x.toInt(), inChosen.y.toInt()))
        assertColor("other brush", surfaceContainer, window.getPixel(inOther.x.toInt(), inOther.y.toInt()))
    }

    @Test
    fun touchTargets_atLeast48dp() {
        show()
        val tags = listOf(EditorTestTags.SHEET_CLOSE, EditorTestTags.PRESSURE) +
            BrushKind.entries.map { EditorTestTags.brush(it) } +
            listOf(EditorTestTags.SLIDER_SIZE, EditorTestTags.SLIDER_OPACITY, EditorTestTags.SLIDER_STABILIZER)
        for (tag in tags) {
            val rect = rect(tag)
            assertTrue("$tag: ${dp(rect.width)} x ${dp(rect.height)}", rect.width >= px(48.dp) - 0.5f)
            assertTrue("$tag: ${dp(rect.width)} x ${dp(rect.height)}", rect.height >= px(48.dp) - 0.5f)
        }
        val tiles = BrushKind.entries.map { rect(EditorTestTags.brush(it)) }
        for (i in tiles.indices) {
            for (j in i + 1 until tiles.size) {
                assertFalse("tiles $i and $j overlap", tiles[i].overlaps(tiles[j]))
            }
        }
    }

    /** A phone on its side: 304 dp under the top bar, less than the sheet. */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun lowWindow_sheetScrolls_closeVisible() {
        show()
        val screen = rect(EditorTestTags.SCREEN)
        val sheet = node(EditorTestTags.SHEET).boundsInRoot
        assertTrue("sheet lower than the window under the top bar", sheet.top >= px(48.dp))
        assertTrue("sheet ends on the screen", sheet.bottom <= screen.bottom + 0.5f)
        val close = node(EditorTestTags.SHEET_CLOSE).boundsInRoot
        assertNear("close button wholly seen", 48.dp, close.height)
        // Control: before scrolling, the switch is out of sight.
        assertTrue(node(EditorTestTags.PRESSURE).boundsInRoot.height < px(48.dp) - 0.5f)
        composeRule.onNodeWithTag(EditorTestTags.PRESSURE).performScrollTo()
        assertNear("switch row seen after scrolling", 48.dp, node(EditorTestTags.PRESSURE).boundsInRoot.height)
        composeRule.onNodeWithTag(EditorTestTags.PRESSURE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(false), pressures)
    }

    @Test
    fun labels_notCut() {
        show()
        assertLabelsNotCut()
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun labels_notCut_vi() {
        show()
        assertLabelsNotCut()
    }

    private fun assertLabelsNotCut() {
        val texts = listOf(string(R.string.editor_brush_calligraphy), string(R.string.editor_pressure))
        for (text in texts) {
            val node = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()
            val layout = textLayout(node)
            for (line in 0 until layout.lineCount) assertFalse("\"$text\" cut", layout.isLineEllipsized(line))
            assertEquals("\"$text\" on one line", 1, layout.lineCount)
            assertTrue(
                "\"$text\" fits: line right ${layout.getLineRight(0)}, node ${node.size.width}",
                layout.getLineRight(0) <= node.size.width + 0.5f,
            )
        }
    }

    @Test
    fun texts_matchDesignTable() {
        show()
        assertEquals("Brush", string(R.string.editor_sheet_brush))
        assertEquals(
            listOf(
                "Pencil", "Ink", "Marker", "Airbrush", "Soft", "Pixel", "Calligraphy", "Chalk",
                "Watercolor", "Glow", "Grain", "Spray",
            ),
            BrushKind.entries.map { string(it.label) },
        )
        assertEquals("Size", string(R.string.editor_slider_size))
        assertEquals("8 px", string(R.string.editor_size_px, 8))
        assertEquals("Opacity", string(R.string.editor_slider_opacity))
        assertEquals("100%", string(R.string.editor_percent, 100))
        assertEquals("Stabilizer", string(R.string.editor_slider_stabilizer))
        assertEquals("30%", string(R.string.editor_percent, 30))
        assertEquals("Pressure from stylus", string(R.string.editor_pressure))
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun vi_sliderWordsKeepTheirDirection() {
        show()
        // 100 % is the most opaque: "Độ đậm", never a word for transparency.
        assertEquals("Độ đậm", string(R.string.editor_slider_opacity))
        assertFalse(string(R.string.editor_slider_opacity).contains("trong suốt"))
        // 100 % is the smoothest stroke.
        assertEquals("Chống rung", string(R.string.editor_slider_stabilizer))
        assertEquals("Cỡ", string(R.string.editor_slider_size))
        assertEquals("Cọ", string(R.string.editor_sheet_brush))
    }

    @Test
    fun optionsColumn_sizeFollowsTool() {
        show(readyState(brush = BrushSettings(sizePx = 40)))
        composeRule.onNodeWithTag(EditorTestTags.SIZE).assert(hasText("40"))
        uiState.value = readyState(tool = EditorTool.ERASER, brush = BrushSettings(sizePx = 40))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.SIZE).assert(hasText("24"))
    }

    @Test
    fun sheet_takesTouches_noStroke() {
        val project = sampleProject()
        show(readyState(project, frameIndex = 0, frame = sampleFrameContent(project, 0), sheet = EditorSheet.BRUSH))
        // A drag along the handle of the sheet, which lies over the canvas.
        val handle = rect(EditorTestTags.SHEET).let { Offset(it.center.x - px(100.dp), it.top + px(12.dp)) }
        val canvas = rect(EditorTestTags.CANVAS)
        assertTrue("the handle is over the canvas", canvas.contains(handle))
        val area = rect(EditorTestTags.CANVAS_AREA).topLeft
        fun drag() = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput {
            swipe(handle - area, handle - area + Offset(px(200.dp), 0f))
        }
        drag()
        composeRule.waitForIdle()
        assertTrue("no stroke under the sheet", strokes.isEmpty())
        // Control: without the sheet the same drag draws.
        uiState.value = readyState(project, frameIndex = 0, frame = sampleFrameContent(project, 0))
        composeRule.waitForIdle()
        drag()
        composeRule.waitForIdle()
        assertEquals(1, strokes.size)
    }
}
