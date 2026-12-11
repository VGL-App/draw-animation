package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.feature.editor.drawing.ShapeKind
import com.vgl.draw.animation.feature.editor.drawing.TextFont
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
 * The "Shape" and "Text" sheets on the stateless [EditorScreen] (plan T-025, section 4; spec editor, KB-5, criteria
 * 3 and 4). Numbers are the design's (design/context/EditorScreen_tool-shape_light.md, EditorScreen_tool-text_light.md)
 * on its 411 x 891 frame; places come from `positionInRoot` and `size`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorShapeTextSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(tool = EditorTool.SHAPE, sheet = EditorSheet.SHAPE))

    private val kinds = mutableListOf<ShapeKind>()
    private val strokes = mutableListOf<Int>()
    private val filled = mutableListOf<Boolean>()
    private val typed = mutableListOf<String>()
    private val fonts = mutableListOf<TextFont>()
    private val sizes = mutableListOf<Int>()
    private val textColors = mutableListOf<Int>()
    private var doneCalls = 0
    private var dismissCalls = 0
    private var primary = 0

    private val textState = readyState(
        tool = EditorTool.TEXT,
        sheet = EditorSheet.TEXT,
        draft = TextDraft("BOING!", 540f, 384f),
    )

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                // The padding the shell (AppNavHost) gives the drawing screen: the system bars, never the keyboard.
                Box(
                    Modifier.fillMaxSize().windowInsetsPadding(
                        WindowInsets.systemBars.union(WindowInsets.displayCutout),
                    ),
                ) {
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
                            onDismiss = { dismissCalls++ },
                            onShapeKindChange = { kinds += it },
                            onShapeStrokeChange = { strokes += it },
                            onShapeFilledChange = { filled += it },
                            onTextChange = { typed += it },
                            onTextFontChange = { fonts += it },
                            onTextSizeChange = { sizes += it },
                            onTextColorChange = { textColors += it },
                            onTextDone = { doneCalls++ },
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

    private fun string(id: Int, vararg args: Any): String = composeRule.activity.getString(id, *args)

    @Test
    fun shapeSheet_hasTheDesignControls_andReportsChanges() {
        show()
        assertTrue("title", hasTextAnywhere("Shape"))
        for (text in listOf("Line", "Rectangle", "Ellipse", "Arrow")) assertTrue(text, hasTextAnywhere(text))
        composeRule.onNodeWithTag(EditorTestTags.shapeKind(ShapeKind.RECTANGLE)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_STROKE).assert(hasText("Stroke")).assert(hasText("6 px"))
        composeRule.onNodeWithTag(EditorTestTags.FILL_SHAPE).assert(hasText("Fill shape"))
            .assert(hasText("Use the selected color inside the shape.")).assertIsOff()
        assertFalse("control: not the text sheet", exists(EditorTestTags.TEXT_FIELD))

        composeRule.onNodeWithTag(EditorTestTags.shapeKind(ShapeKind.ARROW)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_STROKE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(20f) }
        composeRule.onNodeWithTag(EditorTestTags.FILL_SHAPE).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(ShapeKind.ARROW), kinds)
        assertEquals(listOf(20), strokes)
        assertEquals(listOf(true), filled)
        assertEquals(1, dismissCalls)
    }

    @Test
    fun shapeSheet_matchesDesignNumbers() {
        show()
        val screen = rect(EditorTestTags.SCREEN)
        val sheet = rect(EditorTestTags.SHEET)
        // 270 on the design, plus 6 for the 48 dp row of the switch (42 on the design).
        assertNear("sheet height", 276.dp, sheet.height)
        assertNear("sheet bottom", 0.dp, screen.bottom - sheet.bottom)
        val line = rect(EditorTestTags.shapeKind(ShapeKind.LINE))
        val rectangle = rect(EditorTestTags.shapeKind(ShapeKind.RECTANGLE))
        assertNear("shapes from the top of the sheet", 96.dp, line.top - sheet.top)
        assertNear("shapes from the left", 24.dp, line.left)
        assertNear("chip height", 28.dp, line.height)
        assertNear("chip gap", 8.dp, rectangle.left - line.right)
        assertNear("stroke from the top of the sheet", 140.dp, rect(EditorTestTags.SLIDER_STROKE).top - sheet.top)
        val fill = rect(EditorTestTags.FILL_SHAPE)
        assertNear("fill shape from the top of the sheet", 204.dp, fill.top - sheet.top)
        assertNear("fill shape to the bottom of the sheet", 24.dp, sheet.bottom - fill.bottom)
    }

    @Test
    fun textSheet_hasTheDesignControls_andReportsChanges() {
        show(textState)
        assertTrue("title", hasTextAnywhere("Text"))
        assertTrue("the typed text in the field", hasTextAnywhere("BOING!"))
        for (text in listOf("Space Grotesk", "Inter", "Marker", "Done")) assertTrue(text, hasTextAnywhere(text))
        composeRule.onNodeWithTag(EditorTestTags.textFont(TextFont.SPACE_GROTESK)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_TEXT_SIZE).assert(hasText("Size")).assert(hasText("44 pt"))
        for (index in 0 until 5) assertTrue("color $index", exists(EditorTestTags.textColor(index)))
        composeRule.onNodeWithTag(EditorTestTags.textColor(0)).assertIsSelected()
        assertFalse("no close button: Done closes", exists(EditorTestTags.SHEET_CLOSE))

        composeRule.onNodeWithTag(EditorTestTags.TEXT_FIELD).performTextInput("X")
        composeRule.onNodeWithTag(EditorTestTags.textFont(TextFont.MARKER)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_TEXT_SIZE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(60f) }
        composeRule.onNodeWithTag(EditorTestTags.textColor(3)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.TEXT_DONE).performClick()
        composeRule.waitForIdle()
        assertTrue("typed: $typed", typed.single().contains("X"))
        assertEquals(listOf(TextFont.MARKER), fonts)
        assertEquals(listOf(60), sizes)
        assertEquals(listOf(3), textColors)
        assertEquals(1, doneCalls)
    }

    @Test
    fun textSheet_matchesDesignNumbers() {
        show(textState)
        val sheet = rect(EditorTestTags.SHEET)
        // 346 on the design, plus 12 for the 48 dp touch targets of the colors (36 on the design).
        assertNear("sheet height", 358.dp, sheet.height)
        val done = rect(EditorTestTags.TEXT_DONE)
        assertNear("done from the top of the sheet", 36.dp, done.top - sheet.top)
        assertNear("done right edge", 399.dp, done.right)
        assertNear("done height", 48.dp, done.height)
        val field = rect(EditorTestTags.TEXT_FIELD)
        assertNear("field from the top of the sheet", 96.dp, field.top - sheet.top)
        assertNear("field height", 66.dp, field.height)
        assertNear("field width", 363.dp, field.width)
        val font = rect(EditorTestTags.textFont(TextFont.SPACE_GROTESK))
        assertNear("fonts from the top of the sheet", 178.dp, font.top - sheet.top)
        assertNear("size from the top of the sheet", 222.dp, rect(EditorTestTags.SLIDER_TEXT_SIZE).top - sheet.top)
        val color = rect(EditorTestTags.textColor(0))
        assertNear("colors from the top of the sheet", 286.dp, color.top - sheet.top)
        assertNear("first color in line with the text above", 18.dp, color.left)
    }

    /** "Done" sits on the sheet's surfaceContainerHigh: its color is set, never the button's own (CLAUDE.md, step 10). */
    @Test
    fun done_textIsPrimary_onDrawnWindow() {
        show(textState)
        val view = composeRule.activity.window.decorView
        val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(image))
        val done = node(EditorTestTags.TEXT_DONE).boundsInWindow
        val title = composeRule.onAllNodesWithText("Text", useUnmergedTree = true).fetchSemanticsNodes()
            .minBy { it.boundsInWindow.top }.boundsInWindow
        assertTrue("primary in Done", countNear(image, done, primary) > 20)
        assertEquals("control: none in the title", 0, countNear(image, title, primary))
    }

    private fun countNear(image: Bitmap, area: Rect, argb: Int): Int {
        var count = 0
        for (y in area.top.toInt() until area.bottom.toInt()) {
            for (x in area.left.toInt() until area.right.toInt()) {
                val pixel = image.getPixel(x, y)
                val close = listOf(16, 8, 0).all { abs((pixel shr it and 0xFF) - (argb shr it and 0xFF)) <= 12 }
                if (close) count++
            }
        }
        return count
    }

    @Test
    fun touchTargets_atLeast48dp() {
        show()
        for (kind in ShapeKind.entries) {
            val touch = node(EditorTestTags.shapeKind(kind)).touchBoundsInRoot
            assertTrue("$kind: ${dp(touch.height)} dp", touch.height >= px(48.dp) - 0.5f)
        }
        uiState.value = textState
        composeRule.waitForIdle()
        for (font in TextFont.entries) {
            val touch = node(EditorTestTags.textFont(font)).touchBoundsInRoot
            assertTrue("$font: ${dp(touch.height)} dp", touch.height >= px(48.dp) - 0.5f)
        }
        for (index in 0 until 5) assertNear("color $index", 48.dp, rect(EditorTestTags.textColor(index)).height)
    }

    @Test
    fun texts_matchDesignTable() {
        show()
        assertEquals("Shape", string(R.string.editor_sheet_shape))
        assertEquals("Line", string(R.string.editor_shape_line))
        assertEquals("Rectangle", string(R.string.editor_shape_rectangle))
        assertEquals("Ellipse", string(R.string.editor_shape_ellipse))
        assertEquals("Arrow", string(R.string.editor_shape_arrow))
        assertEquals("Stroke", string(R.string.editor_slider_stroke))
        assertEquals("Fill shape", string(R.string.editor_fill_shape))
        assertEquals("Use the selected color inside the shape.", string(R.string.editor_fill_shape_hint))
        assertEquals("Text", string(R.string.editor_sheet_text))
        assertEquals("Done", string(R.string.editor_text_done))
        assertEquals("44 pt", string(R.string.editor_size_pt, 44))
    }

    /** "Stroke" and "Size": the highest value is the widest line and the largest text, never the thinnest. */
    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun vi_wordsKeepTheirDirection() {
        show()
        assertEquals("Nét", string(R.string.editor_slider_stroke))
        assertEquals("Cỡ", string(R.string.editor_slider_size))
        for (id in listOf(R.string.editor_slider_stroke, R.string.editor_slider_size)) {
            val word = string(id).lowercase()
            assertFalse(word, listOf("mảnh", "mỏng", "nhỏ").any { it in word })
        }
    }

    /**
     * The keyboard open, [keyboard] high (spec editor, KB-5, criterion 4: the text shows on the canvas while it is
     * typed): the "Text" sheet keeps only its field and "Done", above the keyboard, and the box of a new text, where
     * the view model puts it (the middle across, a fifth down), stays wholly above the sheet; the canvas keeps its
     * size and place. The keyboard is given to the window, drawn edge to edge as `MainActivity` draws it, as an inset
     * of the IME, and the screen sits in the padding the shell gives it ([show]).
     */
    private fun assertDraftSeenWithKeyboard(keyboard: Dp) {
        show(textState.copy(draft = TextDraft("BOING!", 540f, 384f)))
        // The keyboard's inset is counted from the bottom of the window, so it holds the navigation bar too.
        val navigation = 21.dp
        sendBottomInsets(navigation, 0.dp)
        val canvasBefore = rect(EditorTestTags.CANVAS)
        val screenBefore = rect(EditorTestTags.SCREEN)
        val windowBottom = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        assertNear("control: the screen ends above the navigation bar", navigation, windowBottom - screenBefore.bottom)
        sendBottomInsets(navigation, keyboard)
        assertEquals("the canvas keeps its place and size", canvasBefore, rect(EditorTestTags.CANVAS))
        assertEquals("the screen keeps its place and size", screenBefore, rect(EditorTestTags.SCREEN))
        val sheet = rect(EditorTestTags.SHEET)
        assertNear("the sheet sits right on the keyboard", keyboard, windowBottom - sheet.bottom)
        assertTrue("field still there", exists(EditorTestTags.TEXT_FIELD))
        assertTrue("Done still there", exists(EditorTestTags.TEXT_DONE))
        assertFalse("fonts hidden while the keyboard is open", exists(EditorTestTags.textFont(TextFont.INTER)))
        assertFalse("size hidden", exists(EditorTestTags.SLIDER_TEXT_SIZE))
        assertFalse("colors hidden", exists(EditorTestTags.textColor(0)))
        val canvas = rect(EditorTestTags.CANVAS)
        // 44 pt is 44 / 288 of the canvas's width high; the box reaches about 0.8 of that above and below the middle.
        val middle = canvas.top + canvas.height * 384f / 1920f
        val reach = canvas.width * 44f / 288f * 0.8f
        assertTrue(
            "box of the text ${dp(middle - reach)}..${dp(middle + reach)} dp above the sheet at ${dp(sheet.top)} dp",
            middle + reach <= sheet.top,
        )
        assertTrue("and below the top of the canvas", middle - reach >= canvas.top)

        // Control: the keyboard closed, the whole sheet is back.
        sendBottomInsets(navigation, 0.dp)
        assertTrue("fonts back", exists(EditorTestTags.textFont(TextFont.INTER)))
    }

    /**
     * A navigation bar [navigation] high at the bottom and, when [keyboard] is not 0, a keyboard that tall, given to
     * the window drawn edge to edge as `MainActivity` draws it.
     */
    private fun sendBottomInsets(navigation: Dp, keyboard: Dp) {
        val window = composeRule.activity.window
        val insets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, px(navigation).toInt()))
            .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px(keyboard).toInt()))
            .setVisible(WindowInsetsCompat.Type.ime(), keyboard > 0.dp)
            .build()
        composeRule.runOnUiThread {
            WindowCompat.setDecorFitsSystemWindows(window, false)
            ViewCompat.dispatchApplyWindowInsets(window.decorView, insets)
        }
        composeRule.waitForIdle()
    }

    @Test
    fun keyboardOpen_textSheetShrinks_newTextSeen() {
        assertDraftSeenWithKeyboard(300.dp)
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallScreen_keyboardOpen_newTextSeen() {
        assertDraftSeenWithKeyboard(260.dp)
    }

    /** The Vietnamese labels of the "Shape" sheet fit their chips and rows, never cut (plan T-025). */
    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun labels_notCut_vi() {
        show()
        for (kind in ShapeKind.entries) {
            assertNear(
                "$kind chip height",
                28.dp,
                rect(EditorTestTags.shapeKind(kind)).height,
            )
        }
        val labels =
            listOf("Đường", "Chữ nhật", "Elip", "Mũi tên", "Tô kín hình", "Tô màu đang chọn vào bên trong hình.")
        for (text in labels) {
            val node = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()
            val layouts = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
            val layout = layouts.single()
            assertEquals("\"$text\" on one line", 1, layout.lineCount)
            assertFalse("\"$text\" cut", layout.isLineEllipsized(0))
            assertTrue(
                "\"$text\" fits: line right ${layout.getLineRight(0)}, node ${node.size.width}",
                layout.getLineRight(0) <= node.size.width + 0.5f,
            )
        }
    }

    /** The low phone: the "Text" sheet stays under the top bar, "Done" and the field are wholly seen. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallScreen_textSheet_doneAndFieldSeen() {
        show(textState)
        val sheet = node(EditorTestTags.SHEET).boundsInRoot
        assertTrue("sheet lower than the top bar: ${dp(sheet.top)}", sheet.top >= px(48.dp))
        assertNear("done wholly seen", 48.dp, node(EditorTestTags.TEXT_DONE).boundsInRoot.height)
        assertNear("field wholly seen", 66.dp, node(EditorTestTags.TEXT_FIELD).boundsInRoot.height)
        assertTrue("canvas above the sheet", node(EditorTestTags.CANVAS_AREA).boundsInRoot.top < sheet.top)
    }
}
