package com.vgl.draw.animation.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.Project
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Hold frame" sheet and the hold button of the selection bar (plan T-031, section 4; spec editor, KB-9):
 * [EditorScreen] without state. Frames 2 to 5 (indexes 1 to 4) of [sampleProject] are selected, held 2× unless told
 * otherwise.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorHoldSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(holdState())
    private var comingSoonCalls = 0
    private val sheets = mutableListOf<EditorSheet>()
    private val holds = mutableListOf<Int>()
    private var contentSet = false

    /** [sampleProject] with frames of [selected] held as [holdOf] says, those frames selected, [sheet] open. */
    private fun holdState(
        selected: List<Int> = listOf(1, 2, 3, 4),
        holdOf: (Int) -> Int = { if (it in selected) 2 else 1 },
        sheet: EditorSheet? = EditorSheet.HOLD,
    ): EditorUiState.Ready {
        val base = sampleProject()
        val project: Project = base.copy(frames = base.frames.mapIndexed { i, f -> f.copy(hold = holdOf(i)) })
        val ids = selected.map { project.frames[it].id }.toSet()
        return readyState(project = project, sheet = sheet)
            .copy(frameSelection = FrameSelection(ids = ids, anchor = project.frames[selected.first()].id))
    }

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        if (contentSet) {
            composeRule.waitForIdle()
            return
        }
        contentSet = true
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
                            onSheetOpen = { sheets += it },
                            onHoldChange = { holds += it },
                        ),
                        proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = false, start = {}) },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

    private fun textOf(tag: String): String = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()

    private fun inSheet(text: String): Boolean =
        composeRule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag(EditorTestTags.SHEET)), true)
            .fetchSemanticsNodes()
            .isNotEmpty()

    private fun exists(tag: String): Boolean =
        composeRule.onAllNodes(hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    @Test
    fun holdButton_opensHoldSheet_notComingSoon() {
        show(holdState(sheet = null))
        composeRule.onNodeWithTag(EditorTestTags.FRAMES_HOLD).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorSheet.HOLD), sheets)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun sheet_showsDesignTexts_commonHoldSelected() {
        show()
        assertTrue(inSheet("Hold frame"))
        assertTrue(inSheet("The 4 selected frames stay on screen for"))
        assertTrue(inSheet("A held frame plays longer without drawing it again."))
        val lefts = (1..4).map { h ->
            assertEquals("$h×", textOf(EditorTestTags.hold(h)))
            node(EditorTestTags.hold(h)).boundsInWindow.left
        }
        assertEquals("1× to 4×, left to right", lefts.sorted(), lefts)
        composeRule.onNodeWithTag(EditorTestTags.hold(2)).assertIsSelected()
        listOf(1, 3, 4).forEach { composeRule.onNodeWithTag(EditorTestTags.hold(it)).assertIsNotSelected() }
    }

    @Test
    fun oneFrame_saysFrame() {
        show(holdState(selected = listOf(3)))
        assertTrue(inSheet("The selected frame stays on screen for"))
    }

    @Test
    fun mixedHolds_noneSelected() {
        show(holdState(selected = listOf(1, 2), holdOf = { if (it == 1) 1 else 3 }))
        (1..4).forEach { composeRule.onNodeWithTag(EditorTestTags.hold(it)).assertIsNotSelected() }
        // Control: the same frames held alike show their hold.
        show(holdState(selected = listOf(1, 2), holdOf = { 3 }))
        composeRule.onNodeWithTag(EditorTestTags.hold(3)).assertIsSelected()
    }

    @Test
    fun choice_reportsHold() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.hold(3)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.hold(1)).performClick()
        assertEquals(listOf(3, 1), holds)
    }

    @Test
    fun noSelection_drawsNoSheet() {
        show(holdState().copy(frameSelection = null))
        assertFalse(exists(EditorTestTags.SHEET))
        // Control: with frames selected it shows.
        show(holdState())
        assertTrue(exists(EditorTestTags.SHEET))
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun sheet_vietnamese() {
        show()
        assertTrue(inSheet("Giữ khung"))
        assertTrue(inSheet("4 khung đã chọn hiện trên màn trong"))
        assertEquals("2×", textOf(EditorTestTags.hold(2)))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallWindow_everyChipAndLineWhole() {
        show()
        val window = node(EditorTestTags.SCREEN).boundsInWindow
        (1..4).forEach { h ->
            val chip = node(EditorTestTags.hold(h)).boundsInWindow
            assertTrue("$h× $chip inside $window", chip.left >= window.left && chip.right <= window.right)
        }
        val close = node(EditorTestTags.SHEET_CLOSE).boundsInWindow
        assertTrue("close $close inside $window", close.top >= window.top && close.bottom <= window.bottom)
        val results = mutableListOf<TextLayoutResult>()
        node(EditorTestTags.HOLD_SELECTED).config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
    }
}
