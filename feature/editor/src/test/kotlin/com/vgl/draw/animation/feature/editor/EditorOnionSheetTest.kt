package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.OnionSkinSettings
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Onion skin" sheet, its chip and the onion skin on the canvas (plan T-029, section 4; spec editor, KB-8):
 * [EditorScreen] without state for the sheet and the canvas, [EditorRoute] over a real [EditorViewModel] for the chip.
 * NATIVE graphics: colors are read from the window drawn into a bitmap.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorOnionSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState(sheet = EditorSheet.ONION))
    private var comingSoonCalls = 0
    private val sheets = mutableListOf<EditorSheet>()
    private val changes = mutableListOf<OnionSkinSettings>()

    private val dark = mutableStateOf(false)
    private var contentSet = false

    /** Shows [state]; the content is set once a test, later calls change what it shows. */
    private fun show(state: EditorUiState.Ready = uiState.value, darkTheme: Boolean = false) {
        uiState.value = state
        dark.value = darkTheme
        if (contentSet) {
            composeRule.waitForIdle()
            return
        }
        contentSet = true
        composeRule.setContent {
            AppTheme(darkTheme = dark.value) {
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
                            onOnionChange = { changes += it },
                        ),
                        proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = false, start = {}) },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** [EditorRoute] over a real view model and [repository]; the view model is returned. */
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

    /** The texts of the node of [tag] with those of what it merges (a slider, a chip). */
    private fun textOf(tag: String): String = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()

    private fun inSheet(text: String): Boolean = composeRule.onAllNodesWithText(text, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .isNotEmpty() &&
        composeRule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag(EditorTestTags.SHEET)), true)
            .fetchSemanticsNodes()
            .isNotEmpty()

    private fun drawWindow(): Bitmap {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap
    }

    private fun Bitmap.at(point: Offset): Int = getPixel(point.x.toInt(), point.y.toInt())

    private fun assertColor(message: String, expected: Int, actual: Int, tolerance: Int = 2) {
        val close = abs(android.graphics.Color.red(expected) - android.graphics.Color.red(actual)) <= tolerance &&
            abs(android.graphics.Color.green(expected) - android.graphics.Color.green(actual)) <= tolerance &&
            abs(android.graphics.Color.blue(expected) - android.graphics.Color.blue(actual)) <= tolerance
        assertTrue("%s: expected #%08X, was #%08X".format(message, expected, actual), close)
    }

    @Test
    fun chip_opensOnionSheet() {
        show(readyState())
        composeRule.onNodeWithTag(EditorTestTags.ONION).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(EditorSheet.ONION), sheets)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun chip_throughViewModel_opensSheet() {
        showRoute()
        composeRule.onNodeWithTag(EditorTestTags.ONION).performClick()
        composeRule.waitForIdle()
        assertTrue(inSheet("Onion skin"))
        assertTrue(inSheet("Show onion skin"))
    }

    @Test
    fun sheet_showsDesignTexts() {
        show()
        listOf(
            "Onion skin",
            "Show onion skin",
            "Frames before",
            "Frames after",
            "Opacity",
            "45%",
            "Before",
            "After",
            "Loop at the ends",
        ).forEach { assertTrue("\"$it\" in the sheet", inSheet(it)) }
        // The timeline has numbers too: each one is looked for in its slider only.
        assertTrue(textOf(EditorTestTags.ONION_BEFORE).contains("2"))
        assertTrue(textOf(EditorTestTags.ONION_AFTER).contains("1"))
        composeRule.onNodeWithTag(EditorTestTags.ONION_SHOW).assertIsOn()
        composeRule.onNodeWithTag(EditorTestTags.ONION_LOOP).assertIsOff()
    }

    @Test
    fun controls_reportChange() {
        show()
        val start = uiState.value.project.onionSkin
        composeRule.onNodeWithTag(EditorTestTags.ONION_SHOW).performClick()
        assertEquals(start.copy(enabled = false), changes.last())

        composeRule.onNodeWithTag(EditorTestTags.ONION_BEFORE).performTouchInput { swipeRight(endX = right) }
        assertEquals(start.copy(framesBefore = 5), changes.last())

        composeRule.onNodeWithTag(EditorTestTags.ONION_LOOP).performScrollTo().performClick()
        assertEquals(start.copy(loop = true), changes.last())
    }

    @Test
    fun chip_followsSettings() {
        val viewModel = showRoute()
        composeRule.runOnIdle {
            viewModel.onOnionChange(OnionSkinSettings(enabled = true, framesBefore = 3, framesAfter = 0))
        }
        composeRule.waitForIdle()
        assertEquals("Onion 3 · 0", textOf(EditorTestTags.ONION))
    }

    @Test
    fun swatches_showThemeColors() {
        for (dark in listOf(false, true)) {
            show(darkTheme = dark)
            val window = drawWindow()
            fun center(tag: String): Offset = node(tag).boundsInWindow.center
            assertColor("before, dark=$dark", 0xFFFF5A5F.toInt(), window.at(center(EditorTestTags.ONION_BEFORE_COLOR)))
            assertColor("after, dark=$dark", 0xFF3D8BFF.toInt(), window.at(center(EditorTestTags.ONION_AFTER_COLOR)))
        }
    }

    @Test
    fun canvas_drawsOnionUnderFrame() {
        val frame = sampleFrameContent()
        // The left half of the canvas drawn on the frames before; alpha only, as the repository makes it.
        val left = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ALPHA_8).apply {
            Canvas(this).drawRect(
                0f,
                0f,
                frame.width / 2f,
                frame.height.toFloat(),
                android.graphics.Paint().apply { color = android.graphics.Color.BLACK },
            )
        }
        val project = sampleProject().let { it.copy(onionSkin = it.onionSkin.copy(opacityPercent = 100)) }
        val on = readyState(project = project, frame = frame).copy(onion = OnionImages(before = left, after = null))
        show(on)
        val canvas: Rect = node(EditorTestTags.CANVAS).boundsInWindow
        val leftPoint = Offset(canvas.left + canvas.width / 4f, canvas.center.y)
        val rightPoint = Offset(canvas.left + canvas.width * 3f / 4f, canvas.center.y)
        val window = drawWindow()
        assertColor("left, on", 0xFFFF5A5F.toInt(), window.at(leftPoint), tolerance = 3)
        assertColor("right, on", android.graphics.Color.WHITE, window.at(rightPoint))

        // Control: the same images, the onion skin off.
        show(on.copy(project = project.copy(onionSkin = project.onionSkin.copy(enabled = false))))
        assertColor("left, off", android.graphics.Color.WHITE, drawWindow().at(leftPoint))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallWindow_loopReachable() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.ONION_LOOP).performScrollTo()
        composeRule.waitForIdle()
        val loop = node(EditorTestTags.ONION_LOOP).boundsInWindow
        val window = node(EditorTestTags.SCREEN).boundsInWindow
        assertTrue("loop row $loop inside $window", loop.top >= window.top && loop.bottom <= window.bottom)
        val close = node(EditorTestTags.SHEET_CLOSE).boundsInWindow
        assertTrue("close $close inside $window", close.top >= window.top && close.bottom <= window.bottom)
    }
}
