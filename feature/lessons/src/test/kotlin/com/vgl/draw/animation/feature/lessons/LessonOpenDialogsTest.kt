package com.vgl.draw.animation.feature.lessons

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.MotionEvent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** UI tests of [LessonOpenDialog], a window of its own. The spinner runs on, so its tests move the clock by hand. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class LessonOpenDialogsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private var cancels = 0
    private var retries = 0
    private var startOvers = 0
    private var primary = Color.Unspecified

    private fun show(state: LessonOpeningUi) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary
                LessonOpenDialog(
                    state,
                    onCancel = { cancels++ },
                    onRetry = { retries++ },
                    onStartOver = { startOvers++ },
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
    }

    private fun widthDp(): Float =
        composeRule.onNodeWithTag(LessonsTestTags.OPEN_DIALOG).fetchSemanticsNode().size.width /
            composeRule.density.density

    private fun decor(): View = ShadowDialog.getLatestDialog().window!!.decorView

    private fun tapOutside() {
        composeRule.runOnUiThread {
            for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                val event = MotionEvent.obtain(0L, 0L, action, -500f, -500f, 0)
                ShadowDialog.getLatestDialog().onTouchEvent(event)
                event.recycle()
            }
        }
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
    }

    @Test
    fun opening_textsSpinnerAndWidth() {
        show(OPENING)
        composeRule.onNodeWithText("Opening lesson…").assertIsDisplayed()
        composeRule.onNodeWithText("Bouncing ball").assertIsDisplayed()
        composeRule.onNodeWithTag(LessonsTestTags.OPEN_SPINNER).assertIsDisplayed()
        assertEquals(328f, widthDp(), 0.5f)
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun smallScreen_width() {
        show(FAILED)
        assertEquals(328f, widthDp(), 0.5f)
        composeRule.onNodeWithTag(LessonsTestTags.OPEN_CANCEL).assertIsDisplayed()
        composeRule.onNodeWithTag(LessonsTestTags.OPEN_RETRY).assertIsDisplayed()
    }

    @Test
    fun failed_textsAndButtons() {
        show(FAILED)
        composeRule.onNodeWithText("Couldn't open the lesson").assertIsDisplayed()
        composeRule.onNodeWithText("Check your connection and try again. Your other lessons are safe.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(1, retries)
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancels)
    }

    @Test
    fun broken_textsAndButtons() {
        show(BROKEN)
        composeRule.onNodeWithText("Couldn't open the lesson").assertIsDisplayed()
        composeRule.onNodeWithText(BROKEN_MESSAGE).assertIsDisplayed()
        composeRule.onNodeWithText("Try again").assertDoesNotExist()
        composeRule.onNodeWithText("Start over").performClick()
        assertEquals(1, startOvers)
        assertEquals(0, cancels)
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1, cancels)
        assertEquals(1, startOvers)
        assertEquals(0, retries)
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun broken_small_largeFont_buttonsReachable() =
        assertReadableAtLargeFont("Couldn't open the lesson", BROKEN_MESSAGE, "Cancel", "Start over")

    @Test
    @Config(qualifiers = "vi-w360dp-h640dp-xxhdpi")
    fun broken_small_largeFont_buttonsReachable_vi() = assertReadableAtLargeFont(
        "Chưa mở được bài học",
        "Tranh bạn vẽ trong bài này bị hỏng, không đọc được. Bạn có thể làm lại bài từ bước 1. Tranh hỏng sẽ bị xóa.",
        "Hủy",
        "Làm lại từ đầu",
    )

    /** The dialog is a window of its own and takes the font size from the activity, not from `LocalDensity`. */
    private fun assertReadableAtLargeFont(title: String, message: String, cancel: String, startOver: String) {
        RuntimeEnvironment.setFontScale(2f)
        composeRule.activityRule.scenario.recreate()
        show(BROKEN)
        // Nothing runs on in this state, and scrolling needs the clock.
        composeRule.mainClock.autoAdvance = true
        for (text in listOf(title, message, cancel, startOver)) {
            val layout = textLayout(composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode())
            assertEquals("control: the font size", 2f, layout.layoutInput.density.fontScale, 0.01f)
            (0 until layout.lineCount).forEach { line ->
                assertFalse("\"$text\" line $line cut", layout.isLineEllipsized(line))
                assertTrue("\"$text\" line $line", layout.getLineRight(line) <= layout.size.width + 0.5f)
            }
            assertTrue("\"$text\" height", layout.multiParagraph.height <= layout.size.height + 0.5f)
        }
        composeRule.onNodeWithText(cancel).performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, cancels)
        composeRule.onNodeWithText(startOver).performScrollTo().assertIsDisplayed().performClick()
        assertEquals(1, startOvers)
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    @Test
    fun opening_backCancels_outsideDoesNot() = assertBackOnly(OPENING)

    @Test
    fun failed_backCancels_outsideDoesNot() = assertBackOnly(FAILED)

    @Test
    fun broken_backCancels_outsideDoesNot() = assertBackOnly(BROKEN, button = "Start over")

    /** [button] is one that must show first: a dialog without content also closes on Back. */
    private fun assertBackOnly(state: LessonOpeningUi, button: String? = null) {
        show(state)
        if (button != null) composeRule.onNodeWithText(button).assertIsDisplayed()
        tapOutside()
        assertEquals("a tap outside", 0, cancels)
        assertEquals(1, composeRule.onAllNodesWithTag(LessonsTestTags.OPEN_DIALOG).fetchSemanticsNodes().size)
        Espresso.pressBack()
        composeRule.mainClock.advanceTimeBy(CLOCK_STEP)
        assertEquals("Back", 1, cancels)
    }

    @Test
    fun failed_cancelIsPrimary() = assertCancelIsPrimary(FAILED)

    @Test
    fun broken_cancelIsPrimary() = assertCancelIsPrimary(BROKEN)

    private fun assertCancelIsPrimary(state: LessonOpeningUi) {
        show(state)
        val bounds = composeRule.onNodeWithText("Cancel").fetchSemanticsNode().boundsInWindow
        val expected = primary.toArgb()
        val found = composeRule.runOnUiThread<Boolean> {
            val view = decor()
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            (bounds.left.toInt() until bounds.right.toInt()).any { x ->
                (bounds.top.toInt() until bounds.bottom.toInt()).any { y -> bitmap.getPixel(x, y) == expected }
            }
        }
        assertTrue("the text of Cancel has the primary color", found)
    }

    private companion object {
        const val CLOCK_STEP = 200L
        val OPENING = LessonOpeningUi.Opening("bouncing-ball", "Bouncing ball")
        val FAILED = LessonOpeningUi.Failed("bouncing-ball", "Bouncing ball")
        val BROKEN = LessonOpeningUi.Broken("bouncing-ball", "Bouncing ball")
        const val BROKEN_MESSAGE = "Your drawing in this lesson is damaged and can't be read. You can do the lesson " +
            "again from step 1. The damaged drawing will be deleted."
    }
}
