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
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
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
 * The "Eraser" and "Color" sheets, the cells of the options column, "more" and its menu on the stateless
 * [EditorScreen] (plan T-060, section 4; spec editor, KB-2). Numbers are the design's
 * (design/context/EditorScreen_tool-eraser_light.md, EditorScreen_color-picker_light.md, EditorScreen_more-menu_light.md)
 * on its 411 x 891 frame. Places come from `positionInRoot` and `size`; colors from the window drawn into a bitmap.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorEraserColorSheetsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(tool = EditorTool.ERASER, sheet = EditorSheet.ERASER))
    private var surfaceContainer = 0
    private var surfaceContainerHigh = 0
    private var onSurface = 0
    private var primary = 0
    private var secondary = 0

    private var comingSoonCalls = 0
    private var dismissCalls = 0
    private var eyedropperClicks = 0
    private var eyedropperCancels = 0
    private val sheets = mutableListOf<EditorSheet>()
    private val eraserSizes = mutableListOf<Int>()
    private val softnesses = mutableListOf<Int>()
    private val eraseAllChanges = mutableListOf<Boolean>()
    private val colors = mutableListOf<Int>()
    private val strokes = mutableListOf<Stroke>()

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                val scheme = MaterialTheme.colorScheme
                surfaceContainer = scheme.surfaceContainer.toArgb()
                surfaceContainerHigh = scheme.surfaceContainerHigh.toArgb()
                onSurface = scheme.onSurface.toArgb()
                primary = scheme.primary.toArgb()
                secondary = scheme.secondary.toArgb()
                Box(Modifier.fillMaxSize()) {
                    EditorScreen(
                        uiState = uiState.value,
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onRetry = {},
                        onToolClick = {},
                        onFrameClick = {},
                        onStroke = { _, stroke -> strokes += stroke },
                        onComingSoon = { comingSoonCalls++ },
                        sheetActions = EditorSheetActions(
                            onDismiss = { dismissCalls++ },
                            onSheetOpen = { sheets += it },
                            onEraserSizeChange = { eraserSizes += it },
                            onSoftnessChange = { softnesses += it },
                            onEraseAllChange = { eraseAllChanges += it },
                            onColorClick = { colors += it },
                            onEyedropperClick = { eyedropperClicks++ },
                            onEyedropperCancel = { eyedropperCancels++ },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasTextAnywhere(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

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

    private fun Bitmap.at(point: Offset): Int = getPixel(point.x.toInt(), point.y.toInt())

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

    private fun selected(tag: String): Boolean = node(tag).config.getOrNull(SemanticsProperties.Selected) == true

    @Test
    fun eraserSheet_hasSizeSoftnessAndAllLayers() {
        show()
        assertTrue("title", hasTextAnywhere("Eraser"))
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SIZE).assert(hasText("Size")).assert(hasText("24 px"))
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SOFTNESS).assert(hasText("Softness")).assert(hasText("0%"))
        composeRule.onNodeWithTag(EditorTestTags.ERASE_ALL).assert(hasText("Erase on all layers"))
            .assert(hasText("Off erases only the selected layer.")).assertIsOff()
        // Control: the brush sheet's own controls are not there.
        assertFalse(exists(EditorTestTags.SLIDER_STABILIZER))
        assertFalse(exists(EditorTestTags.PRESSURE))

        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SIZE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SOFTNESS)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        composeRule.onNodeWithTag(EditorTestTags.ERASE_ALL).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(40), eraserSizes)
        assertEquals(listOf(30), softnesses)
        assertEquals(listOf(true), eraseAllChanges)
        assertEquals(1, dismissCalls)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun eraserSheet_matchesDesignNumbers() {
        show()
        val screen = rect(EditorTestTags.SCREEN)
        val sheet = rect(EditorTestTags.SHEET)
        // 290 on the design, plus 6 for the 48 dp row of the switch (42 on the design).
        assertNear("sheet height", 296.dp, sheet.height)
        assertNear("sheet bottom", 0.dp, screen.bottom - sheet.bottom)
        val size = rect(EditorTestTags.SLIDER_SIZE)
        val softness = rect(EditorTestTags.SLIDER_SOFTNESS)
        val eraseAll = rect(EditorTestTags.ERASE_ALL)
        assertNear("size slider from the top of the sheet", 96.dp, size.top - sheet.top)
        assertNear("size slider from the left", 24.dp, size.left)
        assertNear("size slider width", 363.dp, size.width)
        assertNear("softness below size", 16.dp, softness.top - size.bottom)
        assertNear("switch row below softness", 16.dp, eraseAll.top - softness.bottom)
        assertNear("switch row height", 48.dp, eraseAll.height)
    }

    @Test
    fun colorSheet_twelveSwatchesAndOpacity() {
        show(readyState(sheet = EditorSheet.COLOR, brush = BrushSettings(argb = BLUE)))
        assertTrue("title", hasTextAnywhere("Color"))
        assertEquals(12, (0 until 12).count { exists(EditorTestTags.swatch(it)) })
        assertFalse(exists(EditorTestTags.swatch(12)))
        assertEquals(
            "only the chosen color has the ring",
            listOf(8),
            (0 until 12).filter {
                selected(EditorTestTags.swatch(it))
            },
        )
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_OPACITY).assert(hasText("Opacity")).assert(hasText("100%"))
        assertTrue("tip", hasTextAnywhere(string(R.string.editor_color_tip)))

        val window = drawWindow()
        val red = rect(EditorTestTags.swatch(2))
        val blue = rect(EditorTestTags.swatch(8))
        assertColor("swatch 2", RED, window.at(red.center))
        assertColor("swatch 8", BLUE, window.at(blue.center))
        // 17 dp right of the middle: the ring of the chosen swatch, the sheet beside the other.
        assertColor("ring", onSurface, window.at(blue.center + Offset(px(17.dp), 0f)))
        assertColor("no ring", surfaceContainerHigh, window.at(red.center + Offset(px(17.dp), 0f)))

        composeRule.onNodeWithTag(EditorTestTags.swatch(2)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(RED), colors)

        // Control: before the user chooses a color, no swatch is chosen.
        uiState.value = readyState(sheet = EditorSheet.COLOR)
        composeRule.waitForIdle()
        assertTrue((0 until 12).none { selected(EditorTestTags.swatch(it)) })
    }

    @Test
    fun colorSheet_matchesDesignNumbers() {
        show(readyState(sheet = EditorSheet.COLOR, brush = BrushSettings(argb = BLUE)))
        val sheet = rect(EditorTestTags.SHEET)
        val first = rect(EditorTestTags.swatch(0))
        val second = rect(EditorTestTags.swatch(1))
        // The 36 dp swatch starts 24 dp from the left, inside its 48 dp touch target.
        assertNear("first swatch from the left", 24.dp, first.center.x - px(18.dp))
        assertNear("touch target", 48.dp, first.width)
        assertNear("12 dp between two swatches", 48.dp, second.center.x - first.center.x)
        assertNear("seven on the first row", 0.dp, rect(EditorTestTags.swatch(6)).top - first.top)
        assertNear("the eighth starts the second row", 48.dp, rect(EditorTestTags.swatch(7)).top - first.top)
        assertNear("eighth under the first", 0.dp, rect(EditorTestTags.swatch(7)).left - first.left)
        assertNear("first swatch from the top of the sheet", 102.dp, first.center.y - px(18.dp) - sheet.top)
        val opacity = rect(EditorTestTags.SLIDER_OPACITY)
        assertNear("opacity below the swatches", 16.dp, opacity.top - rect(EditorTestTags.swatch(7)).bottom)
        // 316 on the design, plus 12 for the 48 dp touch targets of the two rows of swatches.
        assertNear("sheet height", 328.dp, sheet.height)
    }

    @Test
    fun optionsColumn_opensSheets_showsColor() {
        show(readyState(brush = BrushSettings(argb = RED)))
        assertColor("swatch of the column", RED, drawWindow().at(rect(EditorTestTags.COLOR).center))
        composeRule.onNodeWithTag(EditorTestTags.COLOR).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SIZE).performClick()
        composeRule.onNodeWithTag(EditorTestTags.OPACITY).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorSheet.COLOR, EditorSheet.BRUSH, EditorSheet.COLOR), sheets)

        uiState.value = readyState(tool = EditorTool.ERASER)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.SIZE).performClick()
        composeRule.onNodeWithTag(EditorTestTags.LAYERS).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorSheet.ERASER, EditorSheet.LAYERS), sheets.takeLast(2))
        assertEquals("layers: opens the Layers sheet", 0, comingSoonCalls)
        // Control: no color chosen, the swatch is the theme's secondary, as before.
        assertColor("default swatch", secondary, drawWindow().at(rect(EditorTestTags.COLOR).center))
    }

    @Test
    fun moreMenu_hasEyedropper_matchesDesign() {
        show(readyState(sheet = EditorSheet.MORE))
        // The menu is not a sheet at the bottom: no bottom sheet shows with it, messages stay at the bottom.
        assertFalse(EditorSheet.MORE.atBottom)
        assertFalse("no bottom sheet", exists(EditorTestTags.SHEET))
        val menu = rect(EditorTestTags.MORE_MENU)
        val row = rect(EditorTestTags.EYEDROPPER)
        val toolbar = rect(EditorTestTags.TOOLBAR)
        assertNear("menu width", 296.dp, menu.width)
        assertNear("menu from the left", 64.dp, menu.left)
        assertNear("menu below the top of the toolbar", 6.dp, menu.top - toolbar.top)
        assertNear("row width", 296.dp, row.width)
        assertNear("row height", 58.dp, row.height)
        assertNear("card padding", 8.dp, row.top - menu.top)
        assertNear("card height", 364.dp, menu.height)
        composeRule.onNodeWithTag(EditorTestTags.EYEDROPPER).assert(hasText("Eyedropper"))
            .assert(hasText("Pick a color from the canvas"))
        val window = drawWindow()
        assertColor("row", surfaceContainer, window.at(Offset(row.left + px(6.dp), row.center.y)))
        assertColor("card", surfaceContainerHigh, window.at(Offset(menu.center.x, menu.top + px(4.dp))))
        assertColor(
            "more shows as chosen",
            primary,
            window.at(rect(EditorTestTags.MORE).center + Offset(px(16.dp), 0f)),
        )

        composeRule.onNodeWithTag(EditorTestTags.EYEDROPPER).performClick()
        composeRule.waitForIdle()
        assertEquals(1, eyedropperClicks)
        // Control: no menu without its sheet.
        uiState.value = readyState()
        composeRule.waitForIdle()
        assertFalse(exists(EditorTestTags.MORE_MENU))
    }

    @Test
    fun moreButton_opensClosesAndCancels() {
        show(readyState())
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorSheet.MORE), sheets)
        uiState.value = readyState(sheet = EditorSheet.MORE)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        assertEquals("open: closes", 1, dismissCalls)
        uiState.value = readyState(eyedropper = true)
        composeRule.waitForIdle()
        assertColor(
            "picking: more shows as chosen",
            primary,
            drawWindow().at(
                rect(EditorTestTags.MORE).center + Offset(px(16.dp), 0f),
            ),
        )
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        assertEquals("picking: cancels", 1, eyedropperCancels)
        assertEquals(listOf(EditorSheet.MORE), sheets)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun moreMenu_tapOutside_dismisses_noStroke() {
        val project = sampleProject()
        val frame = sampleFrameContent(project, 0)
        show(readyState(project, frameIndex = 0, frame = frame, sheet = EditorSheet.MORE))
        val canvas = rect(EditorTestTags.CANVAS)
        val area = rect(EditorTestTags.CANVAS_AREA).topLeft
        val from = Offset(canvas.center.x, canvas.bottom - px(40.dp)) - area
        fun drag() = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput {
            swipe(from, from + Offset(px(80.dp), 0f))
        }
        drag()
        composeRule.onNodeWithTag(EditorTestTags.MORE_SCRIM).performTouchInput { click(from) }
        composeRule.onNodeWithTag(EditorTestTags.COLOR).performClick()
        composeRule.waitForIdle()
        assertTrue("nothing drawn under the menu", strokes.isEmpty())
        assertTrue("the swatch does not open its sheet", sheets.isEmpty())
        // The drag, the tap and the tap on the swatch each close the menu: a drag that nobody consumes ends as a tap.
        assertEquals(3, dismissCalls)
        // Control: without the menu the same drag draws.
        uiState.value = readyState(project, frameIndex = 0, frame = frame)
        composeRule.waitForIdle()
        drag()
        composeRule.waitForIdle()
        assertEquals(1, strokes.size)
    }

    @Test
    fun touchTargets_atLeast48dp() {
        show()
        val eraserTags = listOf(EditorTestTags.SLIDER_SIZE, EditorTestTags.SLIDER_SOFTNESS, EditorTestTags.ERASE_ALL)
        uiState.value = readyState(sheet = EditorSheet.COLOR)
        composeRule.waitForIdle()
        val colorTags = (0 until 12).map { EditorTestTags.swatch(it) } + EditorTestTags.SLIDER_OPACITY
        val swatches = (0 until 12).map { rect(EditorTestTags.swatch(it)) }
        for (i in swatches.indices) {
            for (j in i + 1 until swatches.size) {
                assertFalse(
                    "swatches $i and $j overlap",
                    swatches[i].overlaps(swatches[j]),
                )
            }
        }
        for (tag in colorTags) assertAtLeast48(tag)
        uiState.value = readyState(sheet = EditorSheet.MORE)
        composeRule.waitForIdle()
        assertAtLeast48(EditorTestTags.EYEDROPPER)
        uiState.value = readyState(tool = EditorTool.ERASER, sheet = EditorSheet.ERASER)
        composeRule.waitForIdle()
        for (tag in eraserTags) assertAtLeast48(tag)
    }

    private fun assertAtLeast48(tag: String) {
        val rect = rect(tag)
        assertTrue("$tag: ${dp(rect.width)} x ${dp(rect.height)}", rect.width >= px(48.dp) - 0.5f)
        assertTrue("$tag: ${dp(rect.width)} x ${dp(rect.height)}", rect.height >= px(48.dp) - 0.5f)
    }

    /**
     * A phone on its side: 304 dp under the top bar. The 12 colors make one row on 640 dp, so the "Color" sheet fits
     * whole; the "Eraser" sheet too. Nothing is cut, nothing needs scrolling.
     */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun lowWindow_colorAndEraserSheetsFit() {
        show(readyState(sheet = EditorSheet.COLOR))
        val screen = rect(EditorTestTags.SCREEN)
        val sheet = node(EditorTestTags.SHEET).boundsInRoot
        assertTrue("sheet lower than the top bar", sheet.top >= px(48.dp))
        assertTrue("sheet ends on the screen", sheet.bottom <= screen.bottom + 0.5f)
        val first = rect(EditorTestTags.swatch(0))
        assertTrue("one row", (1 until 12).all { abs(rect(EditorTestTags.swatch(it)).top - first.top) < 1f })
        assertNear("close button wholly seen", 48.dp, node(EditorTestTags.SHEET_CLOSE).boundsInRoot.height)
        assertNear("opacity wholly seen", 48.dp, node(EditorTestTags.SLIDER_OPACITY).boundsInRoot.height)

        uiState.value = readyState(tool = EditorTool.ERASER, sheet = EditorSheet.ERASER)
        composeRule.waitForIdle()
        assertTrue(node(EditorTestTags.SHEET).boundsInRoot.top >= px(48.dp))
        assertNear("switch row wholly seen", 48.dp, node(EditorTestTags.ERASE_ALL).boundsInRoot.height)
    }

    @Test
    fun labels_notCut() {
        assertLabelsNotCut()
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun labels_notCut_vi() {
        assertLabelsNotCut()
    }

    private fun assertLabelsNotCut() {
        show()
        assertOneLine(string(R.string.editor_erase_all), string(R.string.editor_erase_all_off))
        uiState.value = readyState(sheet = EditorSheet.MORE)
        composeRule.waitForIdle()
        assertOneLine(string(R.string.editor_eyedropper), string(R.string.editor_eyedropper_hint))
        uiState.value = readyState(sheet = EditorSheet.COLOR)
        composeRule.waitForIdle()
        val tip = composeRule.onAllNodesWithText(string(R.string.editor_color_tip), useUnmergedTree = true)
            .fetchSemanticsNodes().first()
        val layout = textLayout(tip)
        for (line in 0 until layout.lineCount) assertFalse("tip cut", layout.isLineEllipsized(line))
    }

    private fun assertOneLine(vararg texts: String) {
        for (text in texts) {
            val node = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()
            val layout = textLayout(node)
            assertEquals("\"$text\" on one line", 1, layout.lineCount)
            assertFalse("\"$text\" cut", layout.isLineEllipsized(0))
            assertTrue(
                "\"$text\" fits: line right ${layout.getLineRight(0)}, node ${node.size.width}",
                layout.getLineRight(0) <= node.size.width + 0.5f,
            )
        }
    }

    @Test
    fun texts_matchDesignTable() {
        show()
        assertEquals("Eraser", string(R.string.editor_sheet_eraser))
        assertEquals("Size", string(R.string.editor_slider_size))
        assertEquals("24 px", string(R.string.editor_size_px, 24))
        assertEquals("Softness", string(R.string.editor_slider_softness))
        assertEquals("0%", string(R.string.editor_percent, 0))
        assertEquals("Erase on all layers", string(R.string.editor_erase_all))
        assertEquals("Off erases only the selected layer.", string(R.string.editor_erase_all_off))
        assertEquals("Color", string(R.string.editor_sheet_color))
        assertEquals("Opacity", string(R.string.editor_slider_opacity))
        assertEquals(
            "Tip: use the eyedropper in the More menu to pick a color from the canvas.",
            string(R.string.editor_color_tip),
        )
        assertEquals("Eyedropper", string(R.string.editor_eyedropper))
        assertEquals("Pick a color from the canvas", string(R.string.editor_eyedropper_hint))
        assertEquals(
            listOf(
                0xF4F1EA, 0x1E1E24, 0xE5484D, 0xF76B15, 0xFFC53D, 0x8BD450,
                0x30A46C, 0x12A594, 0x3E9BF5, 0x3E63DD, 0x8E4EC6, 0xD6409F,
            ),
            EditorPalette.colors.map { it and 0xFFFFFF },
        )
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun vi_sliderWordsKeepTheirDirection() {
        show()
        // 100 % is the softest edge: "Độ mềm", never a word for hardness.
        assertEquals("Độ mềm", string(R.string.editor_slider_softness))
        assertFalse(string(R.string.editor_slider_softness).contains("cứng"))
        assertEquals("Tẩy", string(R.string.editor_sheet_eraser))
        assertEquals("Màu", string(R.string.editor_sheet_color))
        // The menu is "Công cụ khác" on the screen: the tip names it so.
        assertTrue(string(R.string.editor_color_tip).contains(string(R.string.editor_more_tools)))
        assertTrue(string(R.string.editor_color_tip).contains(string(R.string.editor_eyedropper)))
    }

    private companion object {
        const val RED = 0xFFE5484D.toInt()
        const val BLUE = 0xFF3E9BF5.toInt()
    }
}
