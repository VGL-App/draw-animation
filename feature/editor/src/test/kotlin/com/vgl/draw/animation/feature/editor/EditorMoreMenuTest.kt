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
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.feature.editor.drawing.Ruler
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
 * The six rows of the menu of "more", the chips under the canvas, and the ruler and the axis drawn over the canvas,
 * on the stateless [EditorScreen] (plan T-026, section 4; spec editor, KB-5, criteria 5 and 6). Numbers are the
 * design's (design/context/EditorScreen_more-menu_light.md, EditorScreen_ruler_light.md,
 * EditorScreen_symmetry_light.md). Places come from `positionInRoot` and `size`; colors from the window drawn into a
 * bitmap.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorMoreMenuTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(sheet = EditorSheet.MORE))
    private var primaryContainer = 0
    private var onPrimaryContainer = 0

    private val rulerToggles = mutableListOf<Boolean>()
    private val symmetryToggles = mutableListOf<Boolean>()
    private var comingSoon = 0
    private var soundOpens = 0
    private var imports = 0

    private val rows = listOf(
        EditorTestTags.EYEDROPPER,
        EditorTestTags.RULER,
        EditorTestTags.SYMMETRY,
        EditorTestTags.IMPORT,
        EditorTestTags.SOUND,
        EditorTestTags.REPLAY_TOUR,
    )

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primaryContainer = MaterialTheme.colorScheme.primaryContainer.toArgb()
                onPrimaryContainer = MaterialTheme.colorScheme.onPrimaryContainer.toArgb()
                Box(Modifier.fillMaxSize()) {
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
                            onRulerToggle = { rulerToggles += it },
                            onSymmetryToggle = { symmetryToggles += it },
                            onMoreComingSoon = { comingSoon++ },
                            onSoundOpen = { soundOpens++ },
                            onImportClick = { imports++ },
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
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun Bitmap.at(point: Offset): Int = getPixel(point.x.toInt(), point.y.toInt())

    private fun close(expected: Int, actual: Int, tolerance: Int): Boolean =
        abs(android.graphics.Color.red(expected) - android.graphics.Color.red(actual)) <= tolerance &&
            abs(android.graphics.Color.green(expected) - android.graphics.Color.green(actual)) <= tolerance &&
            abs(android.graphics.Color.blue(expected) - android.graphics.Color.blue(actual)) <= tolerance

    /** A pixel with some of the blue `secondary` in it, over the white canvas. */
    private fun bluish(color: Int): Boolean =
        android.graphics.Color.blue(color) - android.graphics.Color.red(color) > 20

    private fun white(color: Int): Boolean = close(android.graphics.Color.WHITE, color, 2)

    /** Where point ([x], [y]) of the 1080 x 1920 canvas is in the window. */
    private fun onCanvas(x: Float, y: Float): Offset {
        val canvas = node(EditorTestTags.CANVAS)
        return canvas.positionInWindow + Offset(x * canvas.size.width / 1080f, y * canvas.size.height / 1920f)
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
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

    private fun string(id: Int): String = composeRule.activity.getString(id)

    @Test
    fun moreMenu_sixRows_inDesignOrder_withText() {
        show()
        val places = rows.map { rect(it) }
        places.forEachIndexed { index, row ->
            assertNear("${rows[index]} width", 296.dp, row.width)
            assertNear("${rows[index]} height", 58.dp, row.height)
            if (index >
                0
            ) {
                assertNear("${rows[index]} right under the row above", 0.dp, row.top - places[index - 1].bottom)
            }
        }
        val texts = mapOf(
            EditorTestTags.RULER to ("Ruler" to "Lines follow a straight edge"),
            EditorTestTags.SYMMETRY to ("Symmetry" to "Mirror strokes left to right"),
            EditorTestTags.IMPORT to ("Import photo or video" to "Trace over it, not exported"),
            EditorTestTags.SOUND to ("Sound" to "Music, voice and effects"),
            EditorTestTags.REPLAY_TOUR to ("Replay tour" to "Show the drawing tips again"),
        )
        for ((tag, text) in texts) {
            composeRule.onNodeWithTag(tag).assert(hasText(text.first)).assert(hasText(text.second))
        }
    }

    @Test
    fun moreMenu_switches_reflectState_toggle() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.RULER).assertIsOff()
        composeRule.onNodeWithTag(EditorTestTags.SYMMETRY).assertIsOff()
        composeRule.onNodeWithTag(EditorTestTags.RULER).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(true), rulerToggles)

        uiState.value = readyState(sheet = EditorSheet.MORE, ruler = Ruler.default(1080, 1920), symmetry = true)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.RULER).assertIsOn()
        composeRule.onNodeWithTag(EditorTestTags.SYMMETRY).assertIsOn()
        composeRule.onNodeWithTag(EditorTestTags.SYMMETRY).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(false), symmetryToggles)
    }

    @Test
    fun moreMenu_unbuiltRows_callComingSoon() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.REPLAY_TOUR).performClick()
        composeRule.waitForIdle()
        assertEquals(1, comingSoon)
        // "Sound" opens its sheet now (plan T-032), "Import" the photo picker (plan T-036), not "Coming soon".
        composeRule.onNodeWithTag(EditorTestTags.SOUND).performClick()
        composeRule.onNodeWithTag(EditorTestTags.IMPORT).performClick()
        composeRule.waitForIdle()
        assertEquals(1, soundOpens)
        assertEquals(1, imports)
        assertEquals(1, comingSoon)
        assertTrue("no switch turned", rulerToggles.isEmpty() && symmetryToggles.isEmpty())
    }

    /**
     * The frame of the emulator of CI (320 x 640 px at 160 dpi): "Sound", fifth of six rows, may lie under the edge of
     * the menu, which scrolls; scrolled to, it is whole inside the window and opens the sheet (plan T-032, review).
     */
    @Test
    @Config(qualifiers = "en-w320dp-h640dp-mdpi")
    fun moreMenu_ciEmulatorWindow_soundRowReachable() {
        show()
        val window = composeRule.onRoot().fetchSemanticsNode().size.height
        val before = node(EditorTestTags.SOUND).boundsInRoot.bottom
        println("T-032 measure: sound row bottom before scrolling $before of $window px")
        composeRule.onNodeWithTag(EditorTestTags.SOUND).performScrollTo()
        composeRule.waitForIdle()
        val bounds = node(EditorTestTags.SOUND).boundsInRoot
        assertTrue(
            "sound row ${bounds.top}..${bounds.bottom} inside $window",
            bounds.top >= 0f && bounds.bottom <= window,
        )
        composeRule.onNodeWithTag(EditorTestTags.SOUND).performClick()
        composeRule.waitForIdle()
        assertEquals(1, soundOpens)
    }

    @Test
    fun moreMenu_soundRow_callsSoundOpen() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.SOUND).performClick()
        composeRule.waitForIdle()
        assertEquals(1, soundOpens)
        assertEquals(0, comingSoon)
    }

    @Test
    fun moreMenu_rowsAtLeast48() {
        show()
        for (tag in rows) assertTrue("$tag: ${dp(rect(tag).height)} dp", rect(tag).height >= px(48.dp) - 0.5f)
    }

    @Test
    fun moreMenu_toolbarDoesNotMove() {
        show(readyState())
        val closed = rect(EditorTestTags.TOOLBAR).top
        uiState.value = readyState(sheet = EditorSheet.MORE)
        composeRule.waitForIdle()
        assertTrue("the menu is open", exists(EditorTestTags.MORE_MENU))
        val open = rect(EditorTestTags.TOOLBAR).top
        assertTrue("toolbar top: ${dp(closed)} closed, ${dp(open)} open", abs(open - closed) <= px(0.5.dp))
    }

    @Test
    fun labels_notCut() {
        show()
        assertLabelsOneLine()
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun labels_notCut_vi() {
        show()
        assertLabelsOneLine()
    }

    private fun assertLabelsOneLine() {
        val labels = listOf(
            R.string.editor_eyedropper, R.string.editor_eyedropper_hint,
            R.string.editor_ruler, R.string.editor_ruler_hint,
            R.string.editor_symmetry, R.string.editor_symmetry_hint,
            R.string.editor_import, R.string.editor_import_hint,
            R.string.editor_sound, R.string.editor_sound_hint,
            R.string.editor_replay_tour, R.string.editor_replay_tour_hint,
        ).map(::string)
        assertOneLine(*labels.toTypedArray())
        uiState.value = readyState(ruler = Ruler.default(1080, 1920), symmetry = true)
        composeRule.waitForIdle()
        assertOneLine(string(R.string.editor_ruler_chip), string(R.string.editor_symmetry_chip))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun moreMenu_small_scrollsToLastRow() {
        show(readyState())
        val closed = rect(EditorTestTags.TOOLBAR).top
        uiState.value = readyState(sheet = EditorSheet.MORE)
        composeRule.waitForIdle()
        val toolbar = rect(EditorTestTags.TOOLBAR)
        assertTrue(
            "toolbar top: ${dp(closed)} closed, ${dp(toolbar.top)} open",
            abs(toolbar.top - closed) <= px(0.5.dp),
        )
        val menu = rect(EditorTestTags.MORE_MENU)
        assertTrue(
            "menu bottom ${dp(menu.bottom)} over toolbar ${dp(toolbar.bottom)}",
            menu.bottom <= toolbar.bottom + 0.5f,
        )
        val area = rect(EditorTestTags.CANVAS_AREA)
        assertTrue("menu bottom ${dp(menu.bottom)} over the area ${dp(area.bottom)}", menu.bottom <= area.bottom + 0.5f)

        composeRule.onNodeWithTag(EditorTestTags.REPLAY_TOUR).performScrollTo()
        composeRule.waitForIdle()
        val last = rect(EditorTestTags.REPLAY_TOUR)
        assertTrue(
            "last row inside the card: $last, card $menu",
            last.top >= menu.top - 0.5f && last.bottom <= menu.bottom + 0.5f,
        )
        composeRule.onNodeWithTag(EditorTestTags.REPLAY_TOUR).performClick()
        composeRule.waitForIdle()
        assertEquals(1, comingSoon)
    }

    @Test
    fun rulerChip_designTextAndPlace_tapTurnsOff() {
        show(readyState(ruler = Ruler.default(1080, 1920)))
        assertChip(EditorTestTags.RULER_CHIP, "Ruler on · tap to turn off")
        composeRule.onNodeWithTag(EditorTestTags.RULER_CHIP).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(false), rulerToggles)
    }

    @Test
    fun symmetryChip_designTextAndPlace_tapTurnsOff() {
        show(readyState(symmetry = true))
        assertChip(EditorTestTags.SYMMETRY_CHIP, "Symmetry on · tap to turn off")
        composeRule.onNodeWithTag(EditorTestTags.SYMMETRY_CHIP).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(false), symmetryToggles)
    }

    private fun assertChip(tag: String, text: String) {
        composeRule.onNodeWithTag(tag).assert(hasText(text))
        val chip = rect(tag)
        assertNear("$tag height", 30.dp, chip.height)
        val canvas = rect(EditorTestTags.CANVAS)
        val timeline = rect(EditorTestTags.TIMELINE)
        assertTrue("$tag top ${dp(chip.top)} under the canvas ${dp(canvas.bottom)}", chip.top >= canvas.bottom - 0.5f)
        assertTrue(
            "$tag bottom ${dp(chip.bottom)} over the timeline ${dp(timeline.top)}",
            chip.bottom <= timeline.top + 0.5f,
        )
        val screen = rect(EditorTestTags.SCREEN)
        assertTrue("$tag centered", abs(chip.center.x - screen.center.x) <= px(1.dp))
        val touch = node(tag).touchBoundsInRoot
        assertTrue("$tag touch: ${dp(touch.height)} dp", touch.height >= px(48.dp) - 0.5f)
    }

    @Test
    fun chips_hiddenWhenOff_andUnderBottomSheet() {
        show(readyState())
        assertFalse(exists(EditorTestTags.RULER_CHIP))
        assertFalse(exists(EditorTestTags.SYMMETRY_CHIP))
        uiState.value = readyState(ruler = Ruler.default(1080, 1920))
        composeRule.waitForIdle()
        assertTrue("control: the chip shows", exists(EditorTestTags.RULER_CHIP))
        uiState.value = readyState(ruler = Ruler.default(1080, 1920), sheet = EditorSheet.BRUSH)
        composeRule.waitForIdle()
        assertFalse("hidden under the sheet", exists(EditorTestTags.RULER_CHIP))
    }

    @Test
    fun chips_both_stacked_noOverlap() {
        show(readyState(ruler = Ruler.default(1080, 1920), symmetry = true))
        val ruler = rect(EditorTestTags.RULER_CHIP)
        val symmetry = rect(EditorTestTags.SYMMETRY_CHIP)
        assertFalse("overlap: $ruler, $symmetry", ruler.overlaps(symmetry))
        assertTrue("the ruler's on top", ruler.bottom <= symmetry.top)
    }

    @Test
    fun chip_colors() {
        show(readyState(ruler = Ruler.default(1080, 1920)))
        val chip = rect(EditorTestTags.RULER_CHIP)
        val window = drawWindow()
        val background = window.at(Offset(chip.left + px(4.dp), chip.center.y))
        assertTrue(
            "chip: expected #%08X, was #%08X".format(primaryContainer, background),
            close(primaryContainer, background, 2),
        )
        val label = composeRule.onAllNodesWithText("Ruler on · tap to turn off", useUnmergedTree = true)
            .fetchSemanticsNodes().first()
        val box = label.boundsInWindow
        var darkest = android.graphics.Color.WHITE
        var darkestSum = Int.MAX_VALUE
        for (y in box.top.toInt() until box.bottom.toInt()) {
            for (x in box.left.toInt() until box.right.toInt()) {
                val color = window.getPixel(x, y)
                val sum = android.graphics.Color.red(color) + android.graphics.Color.green(color) +
                    android.graphics.Color.blue(color)
                if (sum < darkestSum) {
                    darkestSum = sum
                    darkest = color
                }
            }
        }
        assertTrue(
            "text: expected #%08X, was #%08X".format(onPrimaryContainer, darkest),
            close(onPrimaryContainer, darkest, 40),
        )
    }

    @Test
    fun ruler_drawnOverCanvas() {
        val ruler = Ruler.default(1080, 1920)
        show(readyState(frame = sampleFrameContent()))
        val middle = onCanvas(ruler.cx, ruler.cy)
        // Control: nothing there without the ruler.
        assertTrue("white without the ruler", white(drawWindow().at(middle)))
        uiState.value = readyState(frame = sampleFrameContent(), ruler = ruler)
        val color = drawWindow().at(middle)
        assertTrue("the ruler over the canvas: #%08X".format(color), bluish(color) && !white(color))
    }

    @Test
    fun symmetryAxis_dashedAtMiddle() {
        show(readyState(frame = sampleFrameContent()))
        val canvas = rect(EditorTestTags.CANVAS)
        val column = (0 until px(40.dp).toInt()).map { Offset(canvas.center.x, canvas.top + 1f + it) }
        val off = drawWindow()
        assertTrue("control: white without symmetry", column.all { white(off.at(it)) })
        uiState.value = readyState(frame = sampleFrameContent(), symmetry = true)
        val on = drawWindow()
        assertTrue("the axis shows", column.any { bluish(on.at(it)) })
        assertTrue("dashed: white between", column.any { white(on.at(it)) })
    }
}
