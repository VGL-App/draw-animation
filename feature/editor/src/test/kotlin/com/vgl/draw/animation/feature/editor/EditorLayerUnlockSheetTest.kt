package com.vgl.draw.animation.feature.editor

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.ads.RewardedAdDialogCard
import com.vgl.draw.animation.core.ads.RewardedAdDialogTestTags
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
 * "Add layer" of the "Layers" sheet at the free limit, and the card of the rewarded dialog of layers 6 to 10 (plan
 * T-028, section 4; spec editor, KB-7). The [LayerUnlock] here is a fake: it counts [starts] and keeps the grant the
 * screen gives it in [grant], so the test grants the reward itself.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorLayerUnlockSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var starts = 0
    private var grant: ((Boolean) -> Unit)? = null
    private val unlockedSeen = mutableListOf<Boolean>()
    private val added = mutableListOf<String>()
    private val granted = mutableListOf<Pair<String, Boolean>>()

    private fun layersState(project: Project) =
        readyState(project = project, sheet = EditorSheet.LAYERS).copy(activeLayerId = project.layers.last().id)

    private val uiState = mutableStateOf(layersState(sampleLayersProject()))

    /** The gate of the fake: asks for an ad unless a test says otherwise. */
    private val adRequired = mutableStateOf<Boolean?>(true)
    private var shown = false

    /** Shows the sheet for [project]; a second call changes the state of the screen already shown. */
    private fun show(project: Project) {
        uiState.value = layersState(project)
        if (shown) {
            composeRule.waitForIdle()
            return
        }
        shown = true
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
                        onComingSoon = {},
                        sheetActions = EditorSheetActions(
                            onLayerAdd = { added += it },
                            onExtraLayersGranted = { name, watched -> granted += name to watched },
                        ),
                        layerUnlock = { unlocked, onGranted ->
                            unlockedSeen += unlocked
                            grant = onGranted
                            LayerUnlock(adRequired.value) { starts++ }
                        },
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun tapAdd() {
        composeRule.onNodeWithTag(EditorTestTags.LAYER_ADD).performClick()
        composeRule.waitForIdle()
    }

    private fun countText(): String = composeRule.onNodeWithTag(EditorTestTags.LAYERS_COUNT, useUnmergedTree = true)
        .fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }

    @Test
    fun addAtFive_notUnlocked_startsUnlock() {
        show(sampleLayersProject(extraLayers = 1))
        tapAdd()
        assertEquals(1, starts)
        assertTrue(added.isEmpty())
    }

    @Test
    fun addBelowFive_addsWithoutAsking() {
        show(sampleLayersProject())
        tapAdd()
        assertEquals(listOf("Layer 5"), added)
        assertEquals(0, starts)
    }

    @Test
    fun addAtFive_unlocked_addsWithoutAsking() {
        show(sampleLayersProject(extraLayers = 1, extraLayersUnlocked = true))
        tapAdd()
        assertEquals(listOf("Layer 6"), added)
        assertEquals(0, starts)
    }

    @Test
    fun unlockNotGranted_keepsFive() {
        show(sampleLayersProject(extraLayers = 1))
        tapAdd()
        // Asked, then "No, thanks" or the ad closed early: start() grants nothing.
        assertEquals(1, starts)
        assertTrue(added.isEmpty())
        assertTrue(granted.isEmpty())
        assertEquals("5 / 5", countText())
    }

    @Test
    fun grant_passesSixthName() {
        show(sampleLayersProject(extraLayers = 1))
        tapAdd()
        composeRule.runOnIdle { checkNotNull(grant)(true) }
        assertEquals(listOf("Layer 6" to true), granted)
    }

    @Test
    fun screen_passesUnlocked() {
        show(sampleLayersProject(extraLayers = 1, extraLayersUnlocked = true))
        assertTrue(unlockedSeen.isNotEmpty())
        assertTrue(unlockedSeen.last())

        // Control: a project not opened yet.
        unlockedSeen.clear()
        show(sampleLayersProject(extraLayers = 1))
        assertTrue(unlockedSeen.isNotEmpty())
        assertFalse(unlockedSeen.last())
    }

    @Test
    fun freeLine_hiddenOnceUnlocked() {
        show(sampleLayersProject(extraLayers = 2, extraLayersUnlocked = true))
        assertEquals("6 / 10", countText())
        assertTrue(composeRule.onAllNodesWithTag(EditorTestTags.LAYERS_FREE).fetchSemanticsNodes().isEmpty())

        // Control: a project not opened yet shows the line.
        show(sampleLayersProject(extraLayers = 1))
        composeRule.onNodeWithTag(EditorTestTags.LAYERS_FREE)
            .assertExists()
        assertTrue(
            composeRule.onAllNodesWithText("5 layers are free. Layers 6 to 10 unlock for this project with one ad.")
                .fetchSemanticsNodes().isNotEmpty(),
        )
    }

    private fun freeTexts(): List<String> = composeRule.onAllNodesWithTag(EditorTestTags.LAYERS_FREE)
        .fetchSemanticsNodes().flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }

    /** The line promises an ad only while "Add layer" would ask for one (R-08, as the locks of T-023). */
    @Test
    fun freeLine_followsAdGate() {
        val full = "5 layers are free. Layers 6 to 10 unlock for this project with one ad."
        val short = "5 layers are free."
        show(sampleLayersProject(extraLayers = 1))
        assertEquals(listOf(full), freeTexts())

        adRequired.value = false
        composeRule.waitForIdle()
        assertEquals(listOf(short), freeTexts())

        adRequired.value = null
        composeRule.waitForIdle()
        assertEquals(listOf(short), freeTexts())

        // Control: the gate asks again, the full line comes back.
        adRequired.value = true
        composeRule.waitForIdle()
        assertEquals(listOf(full), freeTexts())
    }

    private fun showCard() {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    RewardedAdDialogCard(
                        title = stringResource(R.string.editor_layer_unlock_title),
                        onWatch = {},
                        onNoThanks = {},
                    ) { LayerUnlockBody() }
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun dialogCard_showsInviteText() {
        showCard()
        composeRule.onNodeWithText("Unlock layers 6 to 10").assertExists()
        val body = "Watch one short ad to use up to 10 layers in this project."
        composeRule.onNodeWithText(body).assertExists()
        composeRule.onNodeWithTag(RewardedAdDialogTestTags.WATCH).assertExists()
        composeRule.onNodeWithText("Watch ad", useUnmergedTree = true).assertExists()

        val node = composeRule.onNodeWithText(body).fetchSemanticsNode()
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        val layout = results.single()
        assertEquals("two lines, as the design", 2, layout.lineCount)
        for (i in 0 until layout.lineCount) {
            assertTrue("line $i within the node", layout.getLineRight(i) <= node.size.width + 0.5f)
        }
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun dialogCard_vietnamese() {
        showCard()
        composeRule.onNodeWithText("Mở lớp 6 đến 10").assertExists()
        composeRule.onNodeWithText("Xem một quảng cáo ngắn để dùng tới 10 lớp trong dự án này.").assertExists()
    }
}
