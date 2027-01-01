package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.FrameId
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
 * The timeline of [EditorScreen] with frames added, duplicated, pasted and selected (plan T-030, section 4; spec
 * editor, KB-9): the gesture that selects a range (a long press, then a drag, the strip scrolling by itself at its
 * edges), the bar of the selection and the checks. The state is the test's; the callbacks write down what they get.
 * A 9:16 project: 8 thumbnails show at 411 dp.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorTimelineSelectionTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf<EditorUiState>(readyState())
    private var secondary = 0
    private var comingSoon = 0
    private val clicks = mutableListOf<Int>()
    private val longPresses = mutableListOf<Int>()
    private val ranges = mutableListOf<Pair<Int, Int>>()
    private val toggles = mutableListOf<Int>()
    private val actions = mutableListOf<String>()

    private fun state(frames: Int = 20, current: Int = 0, selected: IntRange? = null, copied: Int = 0) =
        readyState(project = sampleProject(frameCount = frames), frameIndex = current).let { ready ->
            val ids = selected?.map { ready.project.frames[it].id }?.toSet()
            ready.copy(
                frameSelection = ids?.let { FrameSelection(it, anchor = it.first()) },
                copiedFrames = copied,
            )
        }

    private fun show(state: EditorUiState.Ready = state()) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                secondary = MaterialTheme.colorScheme.secondary.toArgb()
                EditorScreen(
                    uiState = uiState.value,
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onRetry = {},
                    onToolClick = {},
                    onFrameClick = { clicks += it },
                    onStroke = { _, _ -> },
                    onComingSoon = { comingSoon++ },
                    timelineActions = EditorTimelineActions(
                        onAddFrame = { actions += "add" },
                        onDuplicateFrame = { actions += "duplicate" },
                        onFramesPaste = { actions += "paste" },
                        onFrameLongPress = { longPresses += it },
                        onFrameRangeSelect = { anchor, index -> ranges += anchor to index },
                        onFrameToggle = { toggles += it },
                        onFrameSelectionClose = { actions += "close" },
                        onFramesCopy = { actions += "copy" },
                        onFramesDuplicate = { actions += "duplicateFrames" },
                        onFramesDelete = { actions += "delete" },
                    ),
                    // The hold button opens the "Hold frame" sheet (plan T-031).
                    sheetActions = EditorSheetActions(onSheetOpen = { actions += "sheet ${it.name}" }),
                )
            }
        }
        composeRule.waitForIdle()
    }

    /** In the unmerged tree: the check sits inside the thumbnail, whose semantics merge it. */
    private fun exists(tag: String): Boolean =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun rootRect(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    /** The center of thumbnail [index] in the strip's own coordinates, for a finger on the strip. */
    private fun centerInStrip(index: Int): Offset {
        val strip = rootRect(EditorTestTags.FRAMES)
        return rootRect(EditorTestTags.frame(index)).center - strip.topLeft
    }

    private fun stripWidth(): Float = rootRect(EditorTestTags.FRAMES).width

    @Test
    fun addAndDuplicate_callTheirCallbacks_notComingSoon() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.ADD_FRAME).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.DUPLICATE).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("add", "duplicate"), actions)
        assertEquals(0, comingSoon)
    }

    @Test
    fun longPress_callsOnFrameLongPress() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.FRAMES).performTouchInput {
            down(centerInStrip(2))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(2), longPresses)
        assertTrue("no tap after a long press", clicks.isEmpty())
    }

    @Test
    fun longPress_nearLeftEdgeOfFrame3_selectsFrame3() {
        show()
        val frame = rootRect(EditorTestTags.frame(3))
        val strip = rootRect(EditorTestTags.FRAMES)
        composeRule.onNodeWithTag(EditorTestTags.FRAMES).performTouchInput {
            down(Offset(frame.left - strip.left + px(4.dp), frame.center.y - strip.top))
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        composeRule.waitForIdle()
        assertEquals(listOf(3), longPresses)
    }

    @Test
    fun tap_isFrameClick_notSelection() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.frame(3)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(3), clicks)
        assertTrue(longPresses.isEmpty())
        assertTrue(toggles.isEmpty())
    }

    @Test
    fun tapInSelection_togglesCheck_notCurrent() {
        show(state(selected = 1..2))
        composeRule.onNodeWithTag(EditorTestTags.frame(5)).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(5), toggles)
        assertTrue(clicks.isEmpty())
    }

    @Test
    fun swipe_scrollsStrip_withoutSelecting() {
        show()
        assertTrue(exists(EditorTestTags.frame(0)))
        composeRule.onNodeWithTag(EditorTestTags.FRAMES).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertFalse("the strip scrolled past frame 1", exists(EditorTestTags.frame(0)))
        assertTrue(longPresses.isEmpty())
        assertTrue(ranges.isEmpty())
        assertTrue(clicks.isEmpty())
    }

    /**
     * Ten frames in one gesture (KB-9): a long press on frame 1, the finger held near the right edge while the strip
     * scrolls by itself, then back to the middle of frame 10. The clock is the test's: the strip scrolls every frame
     * while the finger is held, so Compose is never idle (plan T-030, section 4.1).
     */
    @Test
    fun longPressDrag_selectsTenFrames_withAutoScroll() {
        show()
        val strip = composeRule.onNodeWithTag(EditorTestTags.FRAMES)
        val start = centerInStrip(0)
        composeRule.mainClock.autoAdvance = false
        strip.performTouchInput { down(start) }
        composeRule.mainClock.advanceTimeBy(LONG_PRESS_WAIT)
        strip.performTouchInput { moveTo(Offset(stripWidth() - px(10.dp), start.y)) }
        repeat(25) {
            composeRule.mainClock.advanceTimeBy(FRAME_MILLIS)
            strip.performTouchInput { moveBy(Offset(if (it % 2 == 0) 1f else -1f, 0f)) }
        }
        assertEquals(listOf(0), longPresses)
        val far = ranges.last()
        assertEquals(0, far.first)
        assertTrue("the strip scrolled on by itself, range ${far.second}", far.second >= 9)
        assertFalse("frame 1 scrolled out of the strip, the gesture went on", exists(EditorTestTags.frame(0)))
        // Back to the middle of the strip, away from both edges: the range shrinks to the frame there.
        val shown = (0 until 20).filter { exists(EditorTestTags.frame(it)) }
        val back = shown[shown.size / 2]
        strip.performTouchInput { moveTo(Offset(centerInStrip(back).x, start.y)) }
        composeRule.mainClock.advanceTimeBy(FRAME_MILLIS)
        strip.performTouchInput { up() }
        composeRule.mainClock.advanceTimeBy(FRAME_MILLIS)
        assertTrue("$back before ${far.second}, shown $shown", back < far.second)
        assertEquals("back to frame ${back + 1}, the range shrinks", 0 to back, ranges.last())
        assertTrue("no tap", clicks.isEmpty())
        assertTrue(toggles.isEmpty())
    }

    @Test
    fun selectionBar_showsCountAndButtons() {
        show(state(selected = 2..5))
        assertTrue(exists(EditorTestTags.FRAME_SELECTION_BAR))
        assertTrue(hasText("4 frames selected"))
        listOf(
            EditorTestTags.FRAMES_CLOSE to "Close selection",
            EditorTestTags.FRAMES_COPY to "Copy frames",
            EditorTestTags.FRAMES_DUPLICATE to "Duplicate frames",
            EditorTestTags.FRAMES_HOLD to "Hold frame",
            EditorTestTags.FRAMES_DELETE to "Delete frames",
        ).forEach { (tag, description) ->
            composeRule.onNodeWithTag(tag).assertContentDescriptionEquals(description)
        }
        assertFalse("the row of buttons is replaced", exists(EditorTestTags.ONION))
        assertFalse(exists(EditorTestTags.PLAY))
    }

    @Test
    fun selectionBar_oneFrame_saysFrame() {
        show(state(selected = 4..4))
        // The bar and the title both: one frame is no range (not "Frames 5 to 5 selected").
        assertEquals(2, composeRule.onAllNodesWithText("1 frame selected").fetchSemanticsNodes().size)
        assertFalse(hasText("Frames 5 to 5 selected"))
    }

    /**
     * The current frame half out of the strip, chosen again: the strip does not jump (it scrolls only to a current
     * frame wholly out of it).
     */
    @Test
    fun partlyShownCurrent_stripStays() {
        show(state(frames = 20, current = 1))
        val strip = composeRule.onNodeWithTag(EditorTestTags.FRAMES)
        // A slow drag of 20 dp to the left, no fling: frame 1 is cut by the left edge of the strip.
        strip.performTouchInput {
            down(centerInStrip(4))
            repeat(10) { moveBy(Offset(-px(2.dp), 0f)) }
            moveBy(Offset(-px(20.dp), 0f), delayMillis = 1000)
            up()
        }
        composeRule.waitForIdle()
        val stripLeft = rootRect(EditorTestTags.FRAMES).left
        val before = rootRect(EditorTestTags.frame(0)).left
        val cut = composeRule.onNodeWithTag(EditorTestTags.frame(0)).fetchSemanticsNode().positionInRoot.x
        assertTrue("frame 1 is cut: $cut < $stripLeft", cut < stripLeft)
        uiState.value = state(frames = 20, current = 0)
        composeRule.waitForIdle()
        assertEquals("the strip stayed", before, rootRect(EditorTestTags.frame(0)).left)
        assertEquals(cut, composeRule.onNodeWithTag(EditorTestTags.frame(0)).fetchSemanticsNode().positionInRoot.x)
    }

    @Test
    fun title_showsRangeSubtitle() {
        show(state(selected = 2..5))
        assertTrue(hasText("Frames 3 to 6 selected"))
        assertFalse("not the save status", hasText("Frame 1 / 20 · saved"))
        // Frames apart: the count, as the bar (question 4).
        uiState.value = state().let { it.copy(frameSelection = FrameSelection(setOf(it.ids(1), it.ids(3)), it.ids(1))) }
        composeRule.waitForIdle()
        assertEquals(2, composeRule.onAllNodesWithText("2 frames selected").fetchSemanticsNodes().size)
        // Control: without a selection the status shows again.
        uiState.value = state()
        composeRule.waitForIdle()
        assertTrue(hasText("Frame 1 / 20 · saved"))
    }

    private fun EditorUiState.Ready.ids(index: Int): FrameId = project.frames[index].id

    @Test
    fun selectedFrame_hasCheck_inSecondary() {
        show(state(frames = 8, current = 2, selected = 2..5))
        (2..5).forEach { assertTrue("check on frame $it", exists(EditorTestTags.frameCheck(it))) }
        listOf(0, 1, 6).forEach { assertFalse("no check on frame $it", exists(EditorTestTags.frameCheck(it))) }
        val view = (composeRule as AndroidComposeTestRule<*, *>).activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val check = composeRule.onNodeWithTag(EditorTestTags.frameCheck(2), useUnmergedTree = true)
            .fetchSemanticsNode().boundsInWindow
        // Up and left of the middle, off the white tick.
        val at = check.center - Offset(px(2.dp), px(2.dp))
        val actual = bitmap.getPixel(at.x.toInt(), at.y.toInt())
        assertClose("the round of the check", secondary, actual)
        // The border of a selected frame, 1 dp in from its left edge, halfway down.
        val frame = composeRule.onNodeWithTag(EditorTestTags.frame(3)).fetchSemanticsNode().boundsInWindow
        assertClose("the border", secondary, bitmap.getPixel((frame.left + px(1.dp)).toInt(), frame.center.y.toInt()))
    }

    private fun assertClose(message: String, expected: Int, actual: Int) {
        val close = (0..2).all { shift ->
            abs((expected shr (shift * 8) and 0xFF) - (actual shr (shift * 8) and 0xFF)) <= 2
        }
        assertTrue(
            "$message: expected #${Integer.toHexString(expected)}, was #${Integer.toHexString(actual)}",
            close,
        )
    }

    @Test
    fun pasteButton_onlyWhenCopied() {
        show(state(copied = 0))
        assertFalse(exists(EditorTestTags.PASTE_FRAMES))
        uiState.value = state(copied = 3)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.PASTE_FRAMES).assertContentDescriptionEquals("Paste frames")
        composeRule.onNodeWithTag(EditorTestTags.PASTE_FRAMES).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf("paste"), actions)
    }

    @Test
    fun deleteDisabled_whenEveryFrameSelected() {
        show(state(frames = 3, selected = 0..2))
        composeRule.onNodeWithTag(EditorTestTags.FRAMES_DELETE).assertIsNotEnabled()
    }

    @Test
    fun deleteEnabled_whenSomeSelected() {
        show(state(frames = 3, selected = 0..1))
        composeRule.onNodeWithTag(EditorTestTags.FRAMES_DELETE).assertIsEnabled()
    }

    @Test
    fun selectionBar_buttonsCallTheirCallbacks() {
        show(state(selected = 2..5))
        listOf(
            EditorTestTags.FRAMES_COPY,
            EditorTestTags.FRAMES_DUPLICATE,
            EditorTestTags.FRAMES_DELETE,
            EditorTestTags.FRAMES_HOLD,
            EditorTestTags.FRAMES_CLOSE,
        ).forEach {
            composeRule.onNodeWithTag(it).performClick()
            composeRule.waitForIdle()
        }
        assertEquals(listOf("copy", "duplicateFrames", "delete", "sheet HOLD", "close"), actions)
        assertEquals("hold frame opens its sheet (plan T-031)", 0, comingSoon)
    }

    private fun composeView(view: View): View? {
        if (view.accessibilityNodeProvider != null) return view
        if (view !is ViewGroup) return null
        return (0 until view.childCount).firstNotNullOfOrNull { composeView(view.getChildAt(it)) }
    }

    /** What a screen reader gets for thumbnail [index]. */
    private fun info(index: Int): AccessibilityNodeInfo {
        val root = (composeRule as AndroidComposeTestRule<*, *>).activity.window.decorView
        val id = composeRule.onNodeWithTag(EditorTestTags.frame(index)).fetchSemanticsNode().id
        return checkNotNull(composeView(root)?.accessibilityNodeProvider?.createAccessibilityNodeInfo(id))
    }

    private fun action(index: Int, id: Int) = info(index).actionList.firstOrNull { it.id == id }

    private fun frame(index: Int): SemanticsNodeInteraction = composeRule.onNodeWithTag(EditorTestTags.frame(index))

    private fun longClickLabel(index: Int): String? =
        frame(index).fetchSemanticsNode().config.getOrNull(SemanticsActions.OnLongClick)?.label

    /** A screen reader cannot hold and drag: it selects through an action of the thumbnail (plan T-066). */
    @Test
    fun longClickAction_callsOnFrameLongPress() {
        show()
        assertEquals("Select frames", longClickLabel(2))
        listOf(0, 2).forEach {
            val longClick = action(it, AccessibilityNodeInfo.ACTION_LONG_CLICK)
            assertEquals("frame $it", "Select frames", longClick?.label?.toString())
        }
        frame(2).performSemanticsAction(SemanticsActions.OnLongClick)
        composeRule.waitForIdle()
        assertEquals(listOf(2), longPresses)
        assertTrue(clicks.isEmpty())
    }

    /** Compose takes the click away from a selected tab, so a screen reader could not uncheck a frame. */
    @Test
    fun screenReader_togglesEveryFrameWhileSelecting() {
        show(state(selected = 2..3))
        listOf(2, 5).forEach {
            assertTrue("frame $it has a click", action(it, AccessibilityNodeInfo.ACTION_CLICK) != null)
            frame(it).performSemanticsAction(SemanticsActions.OnClick)
            composeRule.waitForIdle()
        }
        assertEquals(listOf(2, 5), toggles)
        assertTrue(clicks.isEmpty())
    }

    @Test
    fun screenReader_readsSelectedOnce() {
        show(state(selected = 2..3))
        frame(2).assertIsSelected().assertContentDescriptionEquals("Frame 3")
        info(2).let {
            assertTrue("checkable", it.isCheckable)
            assertTrue("checked", it.isChecked)
            assertFalse("not read as selected too", it.isSelected)
        }
        frame(5).assertIsNotSelected().assertContentDescriptionEquals("Frame 6")
        info(5).let {
            assertTrue("checkable", it.isCheckable)
            assertFalse("not checked", it.isChecked)
        }
        frame(0).assertIsNotSelected()
        assertEquals("no long press while selecting", null, longClickLabel(2))
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun screenReader_vietnamese() {
        show(state(selected = 2..3))
        assertEquals("Đã chọn", info(2).stateDescription?.toString())
        assertEquals("Chưa chọn", info(5).stateDescription?.toString())
        frame(2).assertContentDescriptionEquals("Khung 3")
        uiState.value = state()
        composeRule.waitForIdle()
        assertEquals("Chọn nhiều khung", longClickLabel(2))
    }

    @Test
    fun addFrame_atLastVisible_stripShowsCurrent() {
        show(state(frames = 20, current = 3))
        uiState.value = state(frames = 20, current = 7)
        composeRule.waitForIdle()
        assertTrue(exists(EditorTestTags.frame(7)))
        uiState.value = state(frames = 21, current = 8)
        composeRule.waitForIdle()
        assertTrue("the new current frame is in the strip", exists(EditorTestTags.frame(8)))
        val strip = rootRect(EditorTestTags.FRAMES)
        val frame = composeRule.onNodeWithTag(EditorTestTags.frame(8)).fetchSemanticsNode().boundsInRoot
        assertTrue("wholly shown: $frame in $strip", frame.right <= strip.right + 1f && frame.width > px(35.dp))
    }

    @Test
    @Config(qualifiers = "vi-w411dp-h891dp-xxhdpi")
    fun selectionBar_vietnamese() {
        show(state(selected = 2..5))
        assertTrue(hasText("Đã chọn 4 khung"))
        assertTrue(hasText("Đã chọn khung 3 đến 6"))
        assertEquals(1, composeRule.onAllNodesWithContentDescription("Xóa các khung").fetchSemanticsNodes().size)
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_barButtonsWhole_countInTitle() {
        show(state(selected = 9..11))
        // At 360 dp the five buttons would not fit beside the count: the title says it, whole, on one line.
        assertFalse(exists(EditorTestTags.FRAMES_COUNT))
        val layouts = mutableListOf<TextLayoutResult>()
        val node = composeRule.onNodeWithTag(EditorTestTags.STATUS, useUnmergedTree = true).fetchSemanticsNode()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.single()
        assertEquals("Frames 10 to 12 selected", layout.layoutInput.text.text)
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
        // Every button of the bar in the window, none cut.
        val window = composeRule.onNodeWithTag(EditorTestTags.SCREEN).fetchSemanticsNode().boundsInRoot
        listOf(EditorTestTags.FRAMES_CLOSE, EditorTestTags.FRAMES_DELETE).forEach {
            val button = rootRect(it)
            assertTrue("$it whole: $button", button.left >= window.left && button.right <= window.right + 1f)
        }
    }

    @Test
    fun count_notEllipsized() {
        show(state(selected = 2..5))
        val layouts = mutableListOf<TextLayoutResult>()
        val node = composeRule.onNodeWithTag(EditorTestTags.FRAMES_COUNT, useUnmergedTree = true).fetchSemanticsNode()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.single()
        assertEquals(1, layout.lineCount)
        assertFalse(layout.isLineEllipsized(0))
    }

    private companion object {
        /** Past the long press timeout of the test's device (500 ms). */
        const val LONG_PRESS_WAIT = 600L
        const val FRAME_MILLIS = 16L
    }
}
