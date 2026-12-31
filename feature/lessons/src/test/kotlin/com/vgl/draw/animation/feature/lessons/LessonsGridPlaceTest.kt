package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The lesson grid stays where the user left it, while its ad cells come later than the screen (plan T-051). */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w900dp-h900dp-xxhdpi")
class LessonsGridPlaceTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val restoration = StateRestorationTester(composeRule)
    private var area by mutableStateOf(TWO_COLUMNS)
    private var uiState by mutableStateOf<LessonsUiState>(readyState())
    private lateinit var grid: LazyGridState

    @Composable
    private fun Content(slots: LessonsAdSlots) {
        AppTheme(darkTheme = false) {
            Box(Modifier.fillMaxSize()) {
                Box(Modifier.size(area.width, area.height)) {
                    LessonsScreen(
                        uiState = uiState,
                        thumbnails = emptyMap(),
                        onSelectGroup = { uiState = readyState(it) },
                        onLessonClick = {},
                        onRetry = {},
                        onThumbnailNeeded = {},
                        gridState = rememberLazyGridState().also { grid = it },
                        adSlots = slots,
                    )
                }
            }
        }
    }

    private fun show(slots: FakeLessonsAdSlots) {
        restoration.setContent { Content(slots) }
        composeRule.waitForIdle()
    }

    /** Key of the first item on screen, and how far it is scrolled off, in px. */
    private fun place(): Pair<Any, Int> = composeRule.runOnIdle {
        val first = grid.layoutInfo.visibleItemsInfo.first { it.index == grid.firstVisibleItemIndex }
        first.key to grid.firstVisibleItemScrollOffset
    }

    private fun scrollBy(dp: Float) {
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, dp * composeRule.density.density)
        }
        composeRule.waitForIdle()
    }

    private fun assertEveryPlaceKept(extraDp: Float) {
        val slots = FakeLessonsAdSlots(lateFrames = 2, lateBarFrames = 4)
        show(slots)
        val places = mutableSetOf<Any>()
        repeat(ENTRIES) { index ->
            composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(index)
            composeRule.waitForIdle()
            if (extraDp != 0f) scrollBy(extraDp)
            val before = place()
            places += before
            repeat(2) {
                val without = slots.builtWithoutAds
                restoration.emulateSavedInstanceStateRestore()
                composeRule.waitForIdle()
                assertTrue("the ads came late", slots.builtWithoutAds > without)
                assertEquals("scrolled to item $index", before, place())
            }
        }
        assertTrue("several places tried: $places", places.size >= MIN_PLACES)
    }

    @Test
    fun builtAgain_everyRow_twoColumns() = assertEveryPlaceKept(extraDp = 0f)

    @Test
    fun builtAgain_everyRow_threeColumns() {
        area = THREE_COLUMNS
        assertEveryPlaceKept(extraDp = 0f)
    }

    /** Scrolled off by more than a card is high: only the row of an ad cell is that high. */
    @Test
    fun builtAgain_partOfARowOff_twoColumns() = assertEveryPlaceKept(extraDp = 205f)

    @Test
    fun builtAgain_partOfARowOff_threeColumns() {
        area = THREE_COLUMNS
        assertEveryPlaceKept(extraDp = 205f)
    }

    private fun scrollTo(index: Int) {
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(index)
        composeRule.waitForIdle()
    }

    /** At the end of the list the space of the bar is part of the place, also with no ad cell in the grid. */
    @Test
    fun builtAgain_atTheEnd_barOnly() {
        val slots = FakeLessonsAdSlots(lateBarFrames = 4)
        slots.adsOn = false
        show(slots)
        scrollBy(END)
        val before = place()
        repeat(2) {
            restoration.emulateSavedInstanceStateRestore()
            composeRule.waitForIdle()
            assertEquals(before, place())
        }
    }

    @Test
    fun barGoesAndComesBack_atTheEnd_samePlace() {
        val slots = FakeLessonsAdSlots()
        show(slots)
        scrollBy(END)
        val before = place()
        slots.barOn = false
        composeRule.waitForIdle()
        assertNotEquals("the grid ends lower without the bar", before, place())
        slots.barOn = true
        composeRule.waitForIdle()
        assertEquals(before, place())
    }

    /**
     * The app's navigation bar goes while the drawing screen opens over the list: the grid is higher for its last
     * frames and its end moves. That is no scroll of the user.
     */
    @Test
    fun higherWhileLeaving_atTheEnd_samePlaceBack() {
        show(FakeLessonsAdSlots(lateFrames = 2, lateBarFrames = 4))
        scrollBy(END)
        val before = place()
        area = DpSize(TWO_COLUMNS.width, TWO_COLUMNS.height + NAVIGATION_BAR)
        composeRule.waitForIdle()
        assertNotEquals("the higher grid ends elsewhere", before, place())
        area = TWO_COLUMNS
        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertEquals(before, place())
    }

    @Test
    fun builtAgain_filteredGroup_keepsPlace() {
        uiState = readyState("characters")
        area = DpSize(411.dp, 400.dp)
        show(FakeLessonsAdSlots(lateFrames = 2, lateBarFrames = 4))
        scrollTo(3)
        val before = place()
        assertNotEquals("header_characters", before.first)
        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertEquals(before, place())
    }

    /** An ad cell is the first item and goes: the card after it is first; the cell comes back: the cell again. */
    @Test
    fun adCellFirst_goesAndComesBack() {
        val slots = FakeLessonsAdSlots()
        show(slots)
        scrollTo(5)
        assertEquals("ad_0" to 0, place())
        scrollBy(30f)
        val before = place()
        slots.adsOn = false
        composeRule.waitForIdle()
        assertEquals("lesson_flip-book-loop" to 0, place())
        slots.adsOn = true
        composeRule.waitForIdle()
        assertEquals(before, place())
    }

    /** The ads come under the user's finger: the drag goes on from where it is. */
    @Test
    fun adsComeDuringADrag_dragGoesOn() {
        val slots = FakeLessonsAdSlots()
        slots.adsOn = false
        show(slots)
        scrollTo(8)
        val gridNode = composeRule.onNodeWithTag(LessonsTestTags.GRID)
        gridNode.performTouchInput {
            down(center)
            moveBy(Offset(0f, -DRAG_PX))
            moveBy(Offset(0f, -DRAG_PX))
        }
        composeRule.waitForIdle()
        slots.adsOn = true
        composeRule.waitForIdle()
        val top = topOf("lesson_falling-leaf")
        gridNode.performTouchInput { moveBy(Offset(0f, -DRAG_PX)) }
        composeRule.waitForIdle()
        assertEquals(top - DRAG_PX, topOf("lesson_falling-leaf").toFloat(), 2f)
        gridNode.performTouchInput { up() }
    }

    /** The ads come while the list still rolls after a swipe: it is not stopped. */
    @Test
    fun adsComeDuringAFling_flingGoesOn() {
        val slots = FakeLessonsAdSlots()
        slots.adsOn = false
        show(slots)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performTouchInput { swipeUp(durationMillis = 80) }
        composeRule.mainClock.advanceTimeByFrame()
        assertTrue("the list rolls", grid.isScrollInProgress)
        slots.adsOn = true
        repeat(3) { composeRule.mainClock.advanceTimeByFrame() }
        assertTrue("the ads are in the grid", grid.layoutInfo.totalItemsCount == ENTRIES)
        assertTrue("the list still rolls", grid.isScrollInProgress)
    }

    private fun topOf(key: String): Int = composeRule.runOnIdle {
        grid.layoutInfo.visibleItemsInfo.first { it.key == key }.offset.y
    }

    /** Back from a finished lesson: its card changed, the list did not move. */
    @Test
    fun cardChanges_samePlace() {
        show(FakeLessonsAdSlots())
        scrollTo(12)
        val before = place()
        uiState = readyState { if (it.lessonId == "bouncing-ball") it.copy(done = true) else it }
        composeRule.waitForIdle()
        assertEquals(before, place())
    }

    /** The user scrolls before the ads are there: the ads do not pull the list back to the old place. */
    @Test
    fun scrolledBeforeTheAds_notPulledBack() {
        val slots = FakeLessonsAdSlots()
        show(slots)
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(12)
        composeRule.waitForIdle()
        slots.adsOn = false
        restoration.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(5)
        composeRule.waitForIdle()
        val (key, _) = place()
        slots.adsOn = true
        composeRule.waitForIdle()
        val visible = composeRule.runOnIdle { grid.layoutInfo.visibleItemsInfo }
        val top = visible.first { it.index == grid.firstVisibleItemIndex }.offset.y
        assertEquals("$key is on the first row", top, visible.first { it.key == key }.offset.y)
    }

    /** Turned to three columns and back without a scroll: the same place. */
    @Test
    fun columnsChangeAndBack_samePlace() {
        show(FakeLessonsAdSlots())
        repeat(ENTRIES) { index ->
            composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(index)
            composeRule.waitForIdle()
            val before = place()
            area = THREE_COLUMNS
            composeRule.waitForIdle()
            area = TWO_COLUMNS
            composeRule.waitForIdle()
            assertEquals("scrolled to item $index", before, place())
        }
    }

    @Test
    fun filter_startsAtTheTop() {
        show(FakeLessonsAdSlots(lateFrames = 2))
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(12)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(LessonsTestTags.filter("characters")).performClick()
        composeRule.waitForIdle()
        assertEquals("header_characters" to 0, place())
        composeRule.onNodeWithTag(LessonsTestTags.FILTER_ALL).performClick()
        composeRule.waitForIdle()
        assertEquals("header_basics" to 0, place())
    }

    private companion object {
        val TWO_COLUMNS = DpSize(411.dp, 700.dp)
        val THREE_COLUMNS = DpSize(577.dp, 700.dp)
        val NAVIGATION_BAR = 80.dp

        /** 4 headers, 18 cards, 4 ad cells. */
        const val ENTRIES = 26
        const val MIN_PLACES = 5
        const val END = 10_000f
        const val DRAG_PX = 90f
    }
}
