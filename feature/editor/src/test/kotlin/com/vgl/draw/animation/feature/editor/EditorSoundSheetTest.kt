package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The "Sound" sheet on the stateless [EditorScreen] (plan T-032, section 4; design/context/EditorScreen_sound_light.md):
 * the three sounds of the design, the three buttons, the line of the recording and the card of the settings.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorSoundSheetTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(designState())
    private lateinit var view: View
    private var primary = 0
    private var onPrimary = 0
    private var musicClicks = 0
    private val recordNames = mutableListOf<String>()
    private var stops = 0
    private var effectsClicks = 0
    private var settingsOpens = 0

    private fun designState(): EditorUiState.Ready =
        readyState(project = sampleProject(sounds = designSounds()), sheet = EditorSheet.SOUND)

    private fun show(state: EditorUiState.Ready = uiState.value) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                view = LocalView.current
                primary = MaterialTheme.colorScheme.primary.toArgb()
                onPrimary = MaterialTheme.colorScheme.onPrimary.toArgb()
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
                            onMusicClick = { musicClicks++ },
                            onRecordClick = { recordNames += it },
                            onStopRecording = { stops++ },
                            onEffectsClick = { effectsClicks++ },
                            onOpenMicSettings = { settingsOpens++ },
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

    private fun layoutOf(text: String): TextLayoutResult {
        val node = composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        return layouts.single()
    }

    @Test
    fun sheet_showsRowsInOrder_andThreeButtons() {
        show()
        val subtitles = listOf("Music · from 0:00 · 4.0 s", "Recorded · frames 8 to 20", "Sound effect · frame 12")
        val titles = listOf("Lofi beat.mp3", "Voice 1", "Boing")
        titles.zip(subtitles).forEach { (title, subtitle) ->
            assertTrue("\"$title\" shows", hasText(title))
            assertTrue("\"$subtitle\" shows", hasText(subtitle))
        }
        val tops = (0..2).map { node(EditorTestTags.soundRow(it)).positionInRoot.y }
        assertEquals("rows in the order the sounds were added", tops.sorted(), tops)
        for (tag in listOf(EditorTestTags.SOUND_MUSIC, EditorTestTags.SOUND_RECORD, EditorTestTags.SOUND_EFFECTS)) {
            val height = node(tag).size.height
            assertTrue("$tag: $height px", height >= px(48f) - 0.5f)
        }
        assertTrue(hasText("Music") && hasText("Record") && hasText("Effects"))
        // Every row and the buttons are below the title, inside the sheet.
        assertTrue(
            node(EditorTestTags.soundRow(2)).positionInRoot.y < node(EditorTestTags.SOUND_MUSIC).positionInRoot.y,
        )
    }

    @Test
    fun sheet_textsMatchDesignTable_notCut() {
        show()
        assertTrue(hasText("Sound"))
        for (text in listOf(
            "Lofi beat.mp3",
            "Music · from 0:00 · 4.0 s",
            "Voice 1",
            "Recorded · frames 8 to 20",
            "Boing",
            "Sound effect · frame 12",
        )) {
            val layout = layoutOf(text)
            assertEquals("$text: one line", 1, layout.lineCount)
            assertFalse("$text: not cut", layout.isLineEllipsized(0))
        }
    }

    /**
     * The longest names of the three buttons (Vietnamese "Hiệu ứng", "Ghi âm") at 150 % text on the low frame: every
     * character shows, none is cut by the third of the row the button has (plan T-032, review, note 13).
     */
    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-xxhdpi", fontScale = 1.5f)
    fun buttons_notCut_vi_largeText() {
        show()
        for (label in listOf("Nhạc", "Ghi âm", "Hiệu ứng")) {
            val layout = layoutOf(label)
            val shown = layout.getLineEnd(layout.lineCount - 1, visibleEnd = true)
            assertEquals("$label: every character shows (lines ${layout.lineCount})", label.length, shown)
            assertFalse("$label: not cut", layout.isLineEllipsized(layout.lineCount - 1))
        }
    }

    @Test
    fun voiceOfOneFrame_saysFrame() {
        show(readyState(project = sampleProject(sounds = listOf(sampleVoice(5, 10L))), sheet = EditorSheet.SOUND))
        assertTrue(hasText("Recorded · frame 5"))
    }

    @Test
    fun buttons_reportTaps_recordNamesTheNextVoice() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_MUSIC).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_RECORD).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_EFFECTS).performClick()
        composeRule.waitForIdle()
        assertEquals(1, musicClicks)
        // One voice already: the next is "Voice 2".
        assertEquals(listOf("Voice 2"), recordNames)
        assertEquals(1, effectsClicks)
        assertEquals(0, stops)
    }

    @Test
    fun recording_showsStopAndClock_musicOff() {
        show(designState().copy(recording = VoiceRecording(sampleFrameId(12), "Voice 2", 2_250L)))
        assertTrue(hasText("Stop"))
        assertTrue(hasText("Recording · 0:02"))
        assertTrue(exists(EditorTestTags.SOUND_TIMER))
        composeRule.onNodeWithTag(EditorTestTags.SOUND_MUSIC).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_RECORD).performClick()
        composeRule.waitForIdle()
        assertEquals(1, stops)
        assertTrue(recordNames.isEmpty())
    }

    /**
     * The screen turning itself off stops the activity, and a recording ends there: it stays on while recording, and
     * only then (review of RUN-20261221-01, point 1).
     */
    @Test
    fun recording_keepsTheScreenOn_onlyWhileRecording() {
        show()
        assertFalse("not recording", view.keepScreenOn)
        uiState.value = designState().copy(recording = VoiceRecording(sampleFrameId(12), "Voice 2", 0L))
        composeRule.waitForIdle()
        assertTrue("recording", view.keepScreenOn)
        uiState.value = designState()
        composeRule.waitForIdle()
        assertFalse("stopped", view.keepScreenOn)
    }

    @Test
    fun notRecording_noClock() {
        show()
        assertFalse(exists(EditorTestTags.SOUND_TIMER))
        assertFalse(hasText("Stop"))
    }

    @Test
    fun busy_musicAndRecordOff() {
        show(designState().copy(soundBusy = true))
        composeRule.onNodeWithTag(EditorTestTags.SOUND_MUSIC).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_RECORD).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_EFFECTS).assertIsEnabled()
    }

    @Test
    fun micBlocked_showsCard_andOpenSettingsButton() {
        show(designState().copy(micAccess = MicAccess.BLOCKED, showMicSettings = true))
        assertTrue(exists(EditorTestTags.MIC_SETTINGS_CARD))
        assertTrue(hasText("Microphone is off"))
        assertTrue(hasText("Allow the microphone in the app settings to record your voice."))
        composeRule.onNodeWithTag(EditorTestTags.MIC_SETTINGS_OPEN).performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, settingsOpens)
        // "Music" still works.
        composeRule.onNodeWithTag(EditorTestTags.SOUND_MUSIC).performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        assertEquals(1, musicClicks)
    }

    @Test
    fun micNotBlocked_noCard() {
        show(designState().copy(micAccess = MicAccess.BLOCKED, showMicSettings = false))
        assertFalse(exists(EditorTestTags.MIC_SETTINGS_CARD))
    }

    @Test
    fun micBlocked_settingsButton_textColor() {
        show(designState().copy(micAccess = MicAccess.BLOCKED, showMicSettings = true))
        composeRule.onNodeWithTag(EditorTestTags.MIC_SETTINGS_OPEN).performScrollTo()
        composeRule.waitForIdle()
        val label = composeRule.onAllNodesWithText(
            "Open settings",
            useUnmergedTree = true,
        ).fetchSemanticsNodes().single()
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val bounds = label.boundsInWindow
        val layout = layoutOf("Open settings")
        // The pixels of the letters, over the button: the one nearest onPrimary is a pixel of a letter.
        var bestToOnPrimary = Int.MAX_VALUE
        var background = 0
        val top = bounds.top.toInt() + 2
        val bottom = (bounds.top + layout.size.height).toInt() - 2
        for (y in top until bottom) {
            for (x in bounds.left.toInt() until (bounds.left + layout.getLineRight(0)).toInt()) {
                val pixel = bitmap.getPixel(x, y)
                bestToOnPrimary = minOf(bestToOnPrimary, distance(pixel, onPrimary))
                if (distance(pixel, primary) <= 2) background++
            }
        }
        // onPrimary letters on a primary button, not the primary letters a button on a card would take.
        assertTrue("the button is primary: $background pixels", background > 0)
        assertTrue("closest to onPrimary $bestToOnPrimary", bestToOnPrimary <= 12)
    }

    private fun distance(a: Int, b: Int): Int = maxOf(
        kotlin.math.abs(Color.red(a) - Color.red(b)),
        kotlin.math.abs(Color.green(a) - Color.green(b)),
        kotlin.math.abs(Color.blue(a) - Color.blue(b)),
    )

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallScreen_fourRows_buttonsReachable() {
        show(
            readyState(
                project = sampleProject(sounds = designSounds() + sampleVoice(20, 2_000L, n = 2)),
                sheet = EditorSheet.SOUND,
            ),
        )
        composeRule.onNodeWithTag(EditorTestTags.soundRow(3)).performScrollTo()
        composeRule.onNodeWithTag(EditorTestTags.SOUND_EFFECTS).performScrollTo()
        composeRule.waitForIdle()
        val root = composeRule.onRoot().fetchSemanticsNode().size.height
        for (tag in listOf(EditorTestTags.SOUND_MUSIC, EditorTestTags.SOUND_RECORD, EditorTestTags.SOUND_EFFECTS)) {
            val bottom = node(tag).boundsInRoot.bottom
            assertTrue("$tag bottom $bottom inside $root", bottom <= root + 0.5f)
        }
    }
}
