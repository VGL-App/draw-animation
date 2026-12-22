package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.feature.editor.data.BasicEffect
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
 * The basic set of effects in the "Sound" sheet, on the stateless [EditorScreen] (plan T-033, section 4): the rows of
 * the set, the line of the error with "Try again", the circle while loading, and the button back to the sounds.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorEffectsSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var primary = 0
    private var onPrimary = 0
    private val picked = mutableListOf<String>()
    private var retries = 0
    private var backs = 0
    private var musicClicks = 0
    private val recordNames = mutableListOf<String>()

    private fun state(effects: EffectsPanel?): EditorUiState.Ready =
        readyState(project = sampleProject(sounds = designSounds()), sheet = EditorSheet.SOUND).copy(effects = effects)

    private fun show(effects: EffectsPanel?) {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                onPrimary = MaterialTheme.colorScheme.onPrimary.toArgb()
                Box(Modifier.fillMaxSize()) {
                    EditorScreen(
                        uiState = state(effects),
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onRetry = {},
                        onToolClick = {},
                        onFrameClick = {},
                        onStroke = { _, _ -> },
                        onComingSoon = {},
                        sheetActions = EditorSheetActions(
                            onMusicClick = { musicClicks++ },
                            onRecordClick = { recordNames += it },
                            onEffectsRetry = { retries++ },
                            onEffectsBack = { backs++ },
                            onEffectPicked = { picked += it },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun px(dp: Float): Float = with(composeRule.density) { dp.dp.toPx() }

    private fun tap(tag: String) {
        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val node = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    @Test
    fun ready_showsTheSetInPlaceOfSounds_rowsWithNameAndLength() {
        show(EffectsPanel.Ready(sampleBasicEffects()))

        assertTrue(exists(EditorTestTags.EFFECTS_PANEL))
        assertTrue(hasText("Basic effects"))
        for ((title, length) in listOf("Boing" to "0.6 s", "Pop" to "0.2 s", "Swoosh" to "0.5 s")) {
            assertTrue("\"$title\" shows", hasText(title))
            assertTrue("\"$length\" shows", hasText(length))
            assertFalse("$title is not cut", layoutOf(title).isLineEllipsized(0))
        }
        val tops = listOf("boing", "pop", "swoosh").map { node(EditorTestTags.effectRow(it)).positionInRoot.y }
        assertEquals("rows in the order of the index", tops.sorted(), tops)
        for (id in listOf("boing", "pop", "swoosh")) {
            val height = node(EditorTestTags.effectRow(id)).size.height
            assertTrue("$id: $height px", height >= px(48f) - 0.5f)
        }
        assertFalse("the project's sounds are hidden", exists(EditorTestTags.soundRow(0)))
        assertFalse(hasText("Lofi beat.mp3"))
        assertTrue(exists(EditorTestTags.SOUND_MUSIC) && exists(EditorTestTags.SOUND_RECORD))
    }

    /** Ten effects on the low frame: the list scrolls by itself, "Music" and "Record" stay on the screen, whole. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun tenEffects_smallScreen_buttonsStayOnScreen_listScrolls() {
        val ten = (1..10).map { BasicEffect("e$it", "Effect $it", "m4a", 500L) }
        show(EffectsPanel.Ready(ten))

        val rootHeight = composeRule.onRoot().fetchSemanticsNode().size.height
        for (tag in listOf(EditorTestTags.SOUND_MUSIC, EditorTestTags.SOUND_RECORD, EditorTestTags.SOUND_EFFECTS)) {
            val button = node(tag)
            val bottom = button.positionInRoot.y + button.size.height
            assertTrue("$tag bottom $bottom of $rootHeight", bottom <= rootHeight + 0.5f)
        }
        composeRule.onNodeWithTag(EditorTestTags.effectRow("e10")).performScrollTo()
        composeRule.waitForIdle()
        val last = node(EditorTestTags.effectRow("e10"))
        assertTrue(
            "the last row shows above the buttons",
            last.positionInRoot.y + last.size.height <= node(EditorTestTags.SOUND_MUSIC).positionInRoot.y,
        )
    }

    /** The length is written as the length of music (T-032): one decimal, with the decimal mark of the language. */
    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun ready_vietnamese_lengthUsesDecimalComma() {
        show(EffectsPanel.Ready(sampleBasicEffects()))

        assertTrue("\"0,6 giây\" shows", hasText("0,6 giây"))
        assertFalse(hasText("0.6 giây"))
        assertTrue(hasText("0,2 giây"))
    }

    @Test
    fun ready_tapARow_picksThatEffect() {
        show(EffectsPanel.Ready(sampleBasicEffects()))

        tap(EditorTestTags.effectRow("pop"))

        assertEquals(listOf("pop"), picked)
    }

    @Test
    fun failed_showsLineAndTryAgain_musicAndRecordStillWork() {
        show(EffectsPanel.Failed)

        assertTrue(exists(EditorTestTags.EFFECTS_ERROR))
        assertTrue(hasText("Sound effects could not be loaded."))
        assertFalse(exists(EditorTestTags.effectRow("boing")))
        tap(EditorTestTags.EFFECTS_RETRY)
        assertEquals(1, retries)
        assertTrue(node(EditorTestTags.EFFECTS_RETRY).size.height >= px(48f) - 0.5f)

        composeRule.onNodeWithTag(EditorTestTags.SOUND_MUSIC).assertIsEnabled()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_RECORD).assertIsEnabled()
        tap(EditorTestTags.SOUND_MUSIC)
        tap(EditorTestTags.SOUND_RECORD)
        assertEquals(1, musicClicks)
        assertEquals(1, recordNames.size)
    }

    @Test
    fun loading_showsCircle_noRows() {
        composeRule.mainClock.autoAdvance = false
        show(EffectsPanel.Loading)
        composeRule.mainClock.advanceTimeBy(LOADING_FRAME_MILLIS)

        assertTrue(exists(EditorTestTags.EFFECTS_LOADING))
        assertFalse(exists(EditorTestTags.effectRow("boing")))
        assertFalse(exists(EditorTestTags.EFFECTS_ERROR))
    }

    @Test
    fun back_returnsToSounds_touchTargetIs48dp() {
        show(EffectsPanel.Ready(sampleBasicEffects()))

        tap(EditorTestTags.EFFECTS_BACK)

        assertEquals(1, backs)
        val size = node(EditorTestTags.EFFECTS_BACK).size
        assertTrue("back: $size", size.width >= px(48f) - 0.5f && size.height >= px(48f) - 0.5f)
    }

    @Test
    fun failed_tryAgain_textColor() {
        show(EffectsPanel.Failed)
        composeRule.onNodeWithTag(EditorTestTags.EFFECTS_RETRY).performScrollTo()
        composeRule.waitForIdle()
        val label = composeRule.onAllNodesWithText("Try again", useUnmergedTree = true).fetchSemanticsNodes().single()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val bounds = label.boundsInWindow
        val layout = layoutOf("Try again")
        var bestToOnPrimary = Int.MAX_VALUE
        var background = 0
        for (y in bounds.top.toInt() + 2 until (bounds.top + layout.size.height).toInt() - 2) {
            for (x in bounds.left.toInt() until (bounds.left + layout.getLineRight(0)).toInt()) {
                val pixel = bitmap.getPixel(x, y)
                bestToOnPrimary = minOf(bestToOnPrimary, distance(pixel, onPrimary))
                if (distance(pixel, primary) <= 2) background++
            }
        }
        assertTrue("the button is primary: $background pixels", background > 0)
        assertTrue("closest to onPrimary $bestToOnPrimary", bestToOnPrimary <= 12)
    }

    private fun distance(a: Int, b: Int): Int = maxOf(
        abs(Color.red(a) - Color.red(b)),
        abs(Color.green(a) - Color.green(b)),
        abs(Color.blue(a) - Color.blue(b)),
    )

    private companion object {
        const val LOADING_FRAME_MILLIS = 500L
    }
}
