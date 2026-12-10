package com.vgl.draw.animation.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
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
 * The "Fill" sheet on the stateless [EditorScreen] (plan T-024, section 4; spec editor, KB-4, criterion 1). Numbers are
 * the design's (design/context/EditorScreen_tool-fill_light.md) on its 411 x 891 frame; places come from
 * `positionInRoot` and `size`.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorFillSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(tool = EditorTool.FILL, sheet = EditorSheet.FILL))

    private var dismissCalls = 0
    private var comingSoonCalls = 0
    private val gaps = mutableListOf<GapLevel>()
    private val tolerances = mutableListOf<Int>()
    private val underLines = mutableListOf<Boolean>()

    private fun show(state: EditorUiState.Ready = uiState.value) {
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
                        onStroke = { _, _ -> },
                        onComingSoon = { comingSoonCalls++ },
                        sheetActions = EditorSheetActions(
                            onDismiss = { dismissCalls++ },
                            onGapsChange = { gaps += it },
                            onToleranceChange = { tolerances += it },
                            onUnderLinesChange = { underLines += it },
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

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun string(id: Int, vararg args: Any): String = composeRule.activity.getString(id, *args)

    @Test
    fun fillSheet_hasTheDesignControls_andReportsChanges() {
        show()
        assertTrue("title", hasTextAnywhere("Fill"))
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_GAPS).assert(hasText("Close gaps"))
            .assert(hasText("Medium · 4 px"))
        composeRule.onNodeWithTag(EditorTestTags.GAPS_HINT, useUnmergedTree = true)
            .assert(hasText("Small gaps in your lines close automatically, so the color stays inside."))
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_TOLERANCE).assert(hasText("Tolerance")).assert(hasText("20%"))
        composeRule.onNodeWithTag(EditorTestTags.UNDER_LINES).assert(hasText("Fill under lines"))
            .assert(hasText("No white edge between the line and the color")).assertIsOn()
        // Control: the other sheets' controls are not there.
        assertFalse(exists(EditorTestTags.SLIDER_SIZE))
        assertFalse(exists(EditorTestTags.ERASE_ALL))

        composeRule.onNodeWithTag(EditorTestTags.SLIDER_GAPS)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(3f) }
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_GAPS)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_TOLERANCE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(35f) }
        composeRule.onNodeWithTag(EditorTestTags.UNDER_LINES).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(GapLevel.LARGE, GapLevel.OFF), gaps)
        assertEquals(listOf(35), tolerances)
        assertEquals(listOf(false), underLines)
        assertEquals(1, dismissCalls)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun gapsSlider_showsEveryLevel_switchFollowsState() {
        show()
        val names = mapOf(
            GapLevel.OFF to "Off",
            GapLevel.SMALL to "Small · 2 px",
            GapLevel.MEDIUM to "Medium · 4 px",
            GapLevel.LARGE to "Large · 8 px",
        )
        for ((level, name) in names) {
            uiState.value = readyState(tool = EditorTool.FILL, sheet = EditorSheet.FILL).copy(
                fill = FillSettings(gaps = level, tolerancePercent = 45, underLines = false),
            )
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(EditorTestTags.SLIDER_GAPS).assert(hasText(name))
        }
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_TOLERANCE).assert(hasText("45%"))
        composeRule.onNodeWithTag(EditorTestTags.UNDER_LINES).assertIsOff()
    }

    @Test
    fun fillSheet_matchesDesignNumbers() {
        show()
        val screen = rect(EditorTestTags.SCREEN)
        val sheet = rect(EditorTestTags.SHEET)
        // 338 on the design, plus 6 for the 48 dp row of the switch (42 on the design).
        assertNear("sheet height", 344.dp, sheet.height)
        assertNear("sheet bottom", 0.dp, screen.bottom - sheet.bottom)
        val gapsSlider = rect(EditorTestTags.SLIDER_GAPS)
        val hint = node(EditorTestTags.GAPS_HINT).let {
            Rect(it.positionInRoot, Size(it.size.width.toFloat(), it.size.height.toFloat()))
        }
        val tolerance = rect(EditorTestTags.SLIDER_TOLERANCE)
        val under = rect(EditorTestTags.UNDER_LINES)
        assertNear("close gaps from the top of the sheet", 96.dp, gapsSlider.top - sheet.top)
        assertNear("close gaps from the left", 24.dp, gapsSlider.left)
        assertNear("close gaps width", 363.dp, gapsSlider.width)
        assertNear("close gaps height", 48.dp, gapsSlider.height)
        assertNear("line from the top of the sheet", 160.dp, hint.top - sheet.top)
        assertNear("line height: two lines", 32.dp, hint.height)
        assertNear("tolerance from the top of the sheet", 208.dp, tolerance.top - sheet.top)
        assertNear("switch row from the top of the sheet", 272.dp, under.top - sheet.top)
        assertNear("switch row height", 48.dp, under.height)
        assertNear("switch row to the bottom of the sheet", 24.dp, sheet.bottom - under.bottom)
    }

    @Test
    fun texts_matchDesignTable() {
        show()
        assertEquals("Fill", string(R.string.editor_sheet_fill))
        assertEquals("Close gaps", string(R.string.editor_slider_gaps))
        assertEquals("Off", string(R.string.editor_gaps_off))
        assertEquals("Small · 2 px", string(R.string.editor_gaps_small))
        assertEquals("Medium · 4 px", string(R.string.editor_gaps_medium))
        assertEquals("Large · 8 px", string(R.string.editor_gaps_large))
        assertEquals(
            "Small gaps in your lines close automatically, so the color stays inside.",
            string(R.string.editor_gaps_hint),
        )
        assertEquals("Tolerance", string(R.string.editor_slider_tolerance))
        assertEquals("Fill under lines", string(R.string.editor_under_lines))
        assertEquals("No white edge between the line and the color", string(R.string.editor_under_lines_hint))
        assertEquals(listOf(0, 2, 4, 8), GapLevel.entries.map { it.px })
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
        show(readyState(tool = EditorTool.FILL, sheet = EditorSheet.FILL).copy(fill = FillSettings(GapLevel.LARGE)))
        for (text in listOf(string(R.string.editor_gaps_large), string(R.string.editor_under_lines_hint))) {
            val node = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().first()
            val layout = textLayout(node)
            assertEquals("\"$text\" on one line", 1, layout.lineCount)
            assertFalse("\"$text\" cut", layout.isLineEllipsized(0))
            assertTrue(
                "\"$text\" fits: line right ${layout.getLineRight(0)}, node ${node.size.width}",
                layout.getLineRight(0) <= node.size.width + 0.5f,
            )
        }
        val hint = composeRule.onAllNodesWithText(string(R.string.editor_gaps_hint), useUnmergedTree = true)
            .fetchSemanticsNodes().first()
        val layout = textLayout(hint)
        for (line in 0 until layout.lineCount) assertFalse("line cut", layout.isLineEllipsized(line))
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun vi_wordsKeepTheirDirection() {
        show()
        assertEquals("Tô màu", string(R.string.editor_sheet_fill))
        // 100 % fills the most: a word for how far a color may differ, never one for how exact it must be.
        assertEquals("Độ chênh màu", string(R.string.editor_slider_tolerance))
        assertEquals("Vừa · 4 px", string(R.string.editor_gaps_medium))
        assertEquals("Tắt", string(R.string.editor_gaps_off))
    }

    /** The low phone: the sheet stays under the top bar, its body scrolls to the switch, the close button stays. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallScreen_bodyScrolls_closeStays() {
        show()
        val sheet = node(EditorTestTags.SHEET).boundsInRoot
        assertTrue("sheet lower than the top bar: ${dp(sheet.top)}", sheet.top >= px(48.dp))
        assertNear("close button wholly seen", 48.dp, node(EditorTestTags.SHEET_CLOSE).boundsInRoot.height)
        composeRule.onNodeWithTag(EditorTestTags.UNDER_LINES).performScrollTo()
        composeRule.waitForIdle()
        // On 360 dp its second line wraps: the row is taller than 48 dp, and wholly seen once scrolled to.
        val row = node(EditorTestTags.UNDER_LINES)
        assertTrue("switch row at least 48 dp: ${dp(row.size.height.toFloat())}", row.size.height >= px(48.dp) - 0.5f)
        assertNear("switch row wholly seen", dp(row.size.height.toFloat()).dp, row.boundsInRoot.height)
        composeRule.onNodeWithTag(EditorTestTags.UNDER_LINES).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(false), underLines)
    }
}
