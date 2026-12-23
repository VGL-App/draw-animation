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
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.FrameRate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Frame rate" sheet and the frame rate chip (plan T-031, section 4; spec editor, KB-9): [EditorScreen] without
 * state for the sheet, [EditorRoute] over a real [EditorViewModel] for the chip.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorFrameRateSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(sheet = EditorSheet.FRAME_RATE))
    private var comingSoonCalls = 0
    private val sheets = mutableListOf<EditorSheet>()
    private val rates = mutableListOf<FrameRate>()
    private var contentSet = false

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
                            onFrameRateChange = { rates += it },
                        ),
                        proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = false, start = {}) },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun showRoute(repository: FakeEditorRepository = FakeEditorRepository()): EditorViewModel {
        val viewModel = EditorViewModel(
            SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value)),
            repository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            RecordingAppLogger(),
            FakeSoundSource(),
            FakeVoiceRecorder(),
            FakeSoundPlayer(),
        )
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                EditorRoute(
                    onBack = {},
                    onDisabled = {},
                    onExport = {},
                    viewModel = viewModel,
                    proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = false, start = {}) },
                )
            }
        }
        composeRule.waitForIdle()
        return viewModel
    }

    private fun node(tag: String): SemanticsNode =
        composeRule.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

    private fun textOf(tag: String): String = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()

    private fun inSheet(text: String): Boolean =
        composeRule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag(EditorTestTags.SHEET)), true)
            .fetchSemanticsNodes()
            .isNotEmpty()

    @Test
    fun chip_opensFrameRateSheet_notComingSoon() {
        show(readyState())
        composeRule.onNodeWithTag(EditorTestTags.FPS).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorSheet.FRAME_RATE), sheets)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun chip_throughViewModel_opensSheet_choiceChangesChip() {
        val viewModel = showRoute()
        composeRule.onNodeWithTag(EditorTestTags.FPS).performClick()
        composeRule.waitForIdle()
        assertTrue(inSheet("Frame rate"))

        composeRule.onNodeWithTag(EditorTestTags.frameRate(FrameRate.FPS_24)).performClick()
        composeRule.waitForIdle()
        assertEquals(FrameRate.FPS_24, (viewModel.uiState.value as EditorUiState.Ready).project.frameRate)
        // The chip of the timeline, under the sheet, follows at once.
        assertEquals("24 fps", textOf(EditorTestTags.FPS))
        assertTrue(inSheet("24 frames per second · 48 frames play in 2.0 s"))
    }

    @Test
    fun sheet_showsDesignTexts_inOrder_currentSelected() {
        show()
        assertTrue(inSheet("Frame rate"))
        assertTrue(inSheet("12 frames per second · 48 frames play in 4.0 s"))
        val lefts = FrameRate.entries.map { rate ->
            assertEquals("$rate", rate.fps.toString(), textOf(EditorTestTags.frameRate(rate)))
            node(EditorTestTags.frameRate(rate)).boundsInWindow.left
        }
        assertEquals("6 to 30, left to right", lefts.sorted(), lefts)
        composeRule.onNodeWithTag(EditorTestTags.frameRate(FrameRate.FPS_12)).assertIsSelected()
        FrameRate.entries.filter { it != FrameRate.FPS_12 }.forEach {
            composeRule.onNodeWithTag(EditorTestTags.frameRate(it)).assertIsNotSelected()
        }
    }

    @Test
    fun choice_reportsRate() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.frameRate(FrameRate.FPS_30)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.frameRate(FrameRate.FPS_6)).performClick()
        assertEquals(listOf(FrameRate.FPS_30, FrameRate.FPS_6), rates)
    }

    @Test
    fun durationLine_followsRateFramesAndHolds() {
        val five = sampleProject(frameCount = 5).copy(frameRate = FrameRate.FPS_8)
        show(readyState(project = five, frameIndex = 0, sheet = EditorSheet.FRAME_RATE))
        assertTrue(inSheet("8 frames per second · 5 frames play in 0.6 s"))

        // Frame 2 held 4×: 8 beats.
        val held = five.copy(frames = five.frames.mapIndexed { i, f -> if (i == 1) f.copy(hold = 4) else f })
        show(readyState(project = held, frameIndex = 0, sheet = EditorSheet.FRAME_RATE))
        assertTrue(inSheet("8 frames per second · 5 frames play in 1.0 s"))

        // One frame: "frame".
        val one = sampleProject(frameCount = 1).copy(frameRate = FrameRate.FPS_6)
        show(readyState(project = one, frameIndex = 0, sheet = EditorSheet.FRAME_RATE))
        assertTrue(inSheet("6 frames per second · 1 frame plays in 0.2 s"))
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun sheet_vietnamese() {
        show()
        assertTrue(inSheet("Tốc độ khung"))
        assertTrue(inSheet("12 khung mỗi giây · 48 khung phát trong 4,0 giây"))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallWindow_everyChipAndLineWhole() {
        show()
        val window = node(EditorTestTags.SCREEN).boundsInWindow
        FrameRate.entries.forEach { rate ->
            val chip = node(EditorTestTags.frameRate(rate)).boundsInWindow
            assertTrue("$rate $chip inside $window", chip.left >= window.left && chip.right <= window.right)
        }
        val close = node(EditorTestTags.SHEET_CLOSE).boundsInWindow
        assertTrue("close $close inside $window", close.top >= window.top && close.bottom <= window.bottom)
        val results = mutableListOf<TextLayoutResult>()
        node(EditorTestTags.FRAME_RATE_DURATION).config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
        val layout = results.single()
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
    }
}
