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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.LayerId
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Layers" sheet on [EditorScreen] (plan T-027, section 4; spec editor, KB-6): [sampleLayersProject], "Ball"
 * chosen, the sheet open. Row 0 is the top row (Ball), row 3 the bottom one (Background).
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorLayersSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(layersState())
    private var primaryContainer = 0
    private var surfaceContainerHigh = 0

    private var comingSoonCalls = 0
    private var dismissCalls = 0
    private val sheets = mutableListOf<EditorSheet>()
    private val added = mutableListOf<String>()
    private val selected = mutableListOf<LayerId>()
    private val moves = mutableListOf<Pair<LayerId, Int>>()
    private val toggles = mutableListOf<LayerId>()

    private fun layersState(project: com.vgl.draw.animation.core.project.model.Project = sampleLayersProject()) =
        readyState(project = project, sheet = EditorSheet.LAYERS).copy(activeLayerId = project.layers.last().id)

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primaryContainer = MaterialTheme.colorScheme.primaryContainer.toArgb()
                surfaceContainerHigh = MaterialTheme.colorScheme.surfaceContainerHigh.toArgb()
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
                            onSheetOpen = { sheets += it },
                            onLayerAdd = { added += it },
                            onLayerSelect = { selected += it },
                            onLayerMove = { id, to -> moves += id to to },
                            onLayerVisibilityToggle = { toggles += it },
                        ),
                        // The gate asks for an ad, as on the design: the line under the rows is the whole one (T-028).
                        layerUnlock = { _, _ -> LayerUnlock(adRequired = true) {} },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode()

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

    private fun textOf(tag: String): String =
        node(tag).config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()

    private fun rowName(display: Int): String = composeRule.onNodeWithTag(EditorTestTags.layerRow(display))
        .fetchSemanticsNode().let { row ->
            row.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                ?: row.children.flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }
                    .joinToString { it.text }
        }

    private fun description(tag: String): String = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        .config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes()
            .isNotEmpty()

    @Test
    fun sheet_showsCountRowsAndFreeLine() {
        show()
        assertTrue(hasText("Layers"))
        assertEquals("4 / 5", textOf(EditorTestTags.LAYERS_COUNT))
        assertEquals(listOf("Ball", "Shadow", "Sketch", "Background"), (0..3).map { rowName(it) })
        (0..3).forEach {
            node(EditorTestTags.layerHandle(it))
            node(EditorTestTags.layerVisibility(it))
        }
        assertEquals(
            listOf("Hide layer", "Hide layer", "Show layer", "Hide layer"),
            (0..3).map {
                description(EditorTestTags.layerVisibility(it))
            },
        )
        assertEquals(
            "5 layers are free. Layers 6 to 10 unlock for this project with one ad.",
            textOf(EditorTestTags.LAYERS_FREE),
        )

        // Control: layers 6 to 10 open, the limit is 10.
        uiState.value = layersState(sampleLayersProject(extraLayersUnlocked = true))
        composeRule.waitForIdle()
        assertEquals("4 / 10", textOf(EditorTestTags.LAYERS_COUNT))
    }

    @Test
    fun sheet_matchesDesignNumbers() {
        show()
        val row0 = rect(EditorTestTags.layerRow(0))
        val row1 = rect(EditorTestTags.layerRow(1))
        assertNear("row height", 56.dp, row0.height)
        assertNear("gap between rows", 4.dp, row1.top - row0.bottom)
        assertNear("row width", 363.dp, row0.width)
        assertNear("row from the left", 24.dp, row0.left)
        val thumb = rect(EditorTestTags.layerThumb(0))
        assertNear("thumbnail width", 40.dp, thumb.width)
        assertNear("thumbnail height", 40.dp, thumb.height)
        assertNear("thumbnail from the row's left", 44.dp, thumb.left - row0.left)
        val eye = rect(EditorTestTags.layerVisibility(0))
        assertNear("eye width", 48.dp, eye.width)
        assertNear("eye from the row's right", 4.dp, row0.right - eye.right)
        val add = rect(EditorTestTags.LAYER_ADD)
        assertNear("add width", 48.dp, add.width)
        assertNear("add height", 48.dp, add.height)
    }

    @Test
    fun selectedRow_isPrimaryContainer_onDrawnWindow() {
        show()
        val window = drawWindow()
        fun probe(display: Int): Offset {
            val thumb = rect(EditorTestTags.layerThumb(display))
            return Offset(thumb.right + px(6.dp), thumb.center.y)
        }
        assertColor("chosen row", primaryContainer, window.at(probe(0)))
        assertColor("other row", surfaceContainerHigh, window.at(probe(1)))
    }

    @Test
    fun hiddenRow_thumbnailFaded() {
        show()
        val window = drawWindow()
        val hidden = window.at(rect(EditorTestTags.layerThumb(2)).center)
        val shown = window.at(rect(EditorTestTags.layerThumb(1)).center)
        assertColor("shown thumbnail is paper", android.graphics.Color.WHITE, shown)
        assertNotEquals("hidden thumbnail is faded", shown, hidden)
    }

    @Test
    fun freeLine_notCut_en() {
        show()
        assertFreeLineWhole()
    }

    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-xxhdpi")
    fun freeLine_notCut_vi_small() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.LAYERS_FREE).performScrollTo()
        assertFreeLineWhole()
    }

    private fun assertFreeLineWhole() {
        val node = node(EditorTestTags.LAYERS_FREE)
        val layout = textLayout(node)
        (0 until layout.lineCount).forEach { line ->
            assertFalse("line $line cut", layout.isLineEllipsized(line))
            assertTrue("line $line inside", layout.getLineRight(line) <= node.size.width + 1f)
        }
    }

    @Test
    fun touchTargets_atLeast48dp() {
        show()
        val targets = listOf(EditorTestTags.LAYER_ADD) +
            (0..3).flatMap { listOf(EditorTestTags.layerVisibility(it), EditorTestTags.layerHandle(it)) }
        targets.forEach { tag ->
            val r = rect(tag)
            assertTrue(
                "$tag: ${dp(r.width)} x ${dp(r.height)} dp",
                r.width >= px(48.dp) - 1 && r.height >= px(48.dp) - 1,
            )
        }
    }

    @Test
    fun rowTap_selects_eyeTap_toggles_addAdds() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.layerRow(3)).performClick()
        assertEquals(listOf(sampleLayerId(1)), selected)
        composeRule.onNodeWithTag(EditorTestTags.layerVisibility(0)).performClick()
        assertEquals(listOf(sampleLayerId(4)), toggles)
        assertEquals(1, selected.size)
        composeRule.onNodeWithTag(EditorTestTags.LAYER_ADD).performClick()
        assertEquals(listOf("Layer 5"), added)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun dragHandle_upOneRow_reportsMove() {
        show()
        val top = rect(EditorTestTags.layerRow(0)).top
        composeRule.onNodeWithTag(EditorTestTags.layerHandle(1), useUnmergedTree = true).performTouchInput {
            down(center)
            repeat(6) { moveBy(Offset(0f, -px(10.dp))) }
            up()
        }
        composeRule.waitForIdle()
        // Shadow (index 2 of the project, bottom to top) goes to the top: index 3.
        assertEquals(listOf(sampleLayerId(3) to 3), moves)
        assertEquals(top, rect(EditorTestTags.layerRow(0)).top)
        assertTrue(selected.isEmpty())
    }

    @Test
    fun dragHandle_cancel_noMove() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.layerHandle(1), useUnmergedTree = true).performTouchInput {
            down(center)
            moveBy(Offset(0f, -px(60.dp)))
            cancel()
        }
        composeRule.waitForIdle()
        assertTrue(moves.isEmpty())
    }

    @Test
    fun layersCellAgain_closesSheet() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.LAYERS).performClick()
        assertEquals(1, dismissCalls)
        assertTrue(sheets.isEmpty())
    }

    @Test
    fun fiveLayers_countFiveOfFive() {
        show(layersState(sampleLayersProject(extraLayers = 1)))
        assertEquals("5 / 5", textOf(EditorTestTags.LAYERS_COUNT))
        assertFalse(hasText("Unlock"))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallScreen_layersSheet_allRowsReachable() {
        show(layersState(sampleLayersProject(extraLayers = 1)))
        val screen = rect(EditorTestTags.SCREEN)
        val add = rect(EditorTestTags.LAYER_ADD)
        assertTrue("add inside", add.top >= screen.top && add.bottom <= screen.bottom)
        composeRule.onNodeWithTag(EditorTestTags.LAYERS_FREE).performScrollTo()
        val free = node(EditorTestTags.LAYERS_FREE).boundsInRoot
        assertTrue("free line inside: $free", free.top >= screen.top && free.bottom <= screen.bottom + 1)
    }
}
