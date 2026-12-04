package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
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
 * Layout tests of the stateless [LessonsScreen]. The screen sits in a box of the size the app shell leaves it ([area],
 * at the top left of a larger window): 360 x 488 on a 360 x 640 phone, 411 x 783 on the design's phone, 577 x 793
 * beside the navigation rail of an unfolded phone, 640 x 232 on a phone on its side, 360 x 216 in split screen.
 * Positions are read from `positionInRoot` and `size`, which the scrolling parents do not clip; all numbers in dp.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w900dp-h900dp-xxhdpi")
class LessonsScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var uiState by mutableStateOf<LessonsUiState>(readyState())
    private var area by mutableStateOf(SMALL)
    private var fontScale by mutableStateOf(1f)
    private val selected = mutableListOf<String?>()
    private val clicked = mutableListOf<String>()
    private val thumbnailsAsked = mutableListOf<String>()
    private var retries = 0

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.size(area.width, area.height)) {
                        LessonsScreen(
                            uiState = uiState,
                            thumbnails = emptyMap(),
                            onSelectGroup = { selected += it },
                            onLessonClick = { clicked += it },
                            onRetry = { retries++ },
                            onThumbnailNeeded = { thumbnailsAsked += it.thumbnailKey },
                        )
                    }
                }
            }
        }
    }

    private fun show() {
        composeRule.setContent { Content() }
        composeRule.waitForIdle()
    }

    private fun toDp(px: Float): Float = px / composeRule.density.density

    /** Position and size in the root, in dp, not clipped by a scrolling parent. */
    private fun rectOf(node: SemanticsNode): Rect {
        val size = node.size.toSize()
        return Rect(
            toDp(node.positionInRoot.x),
            toDp(node.positionInRoot.y),
            toDp(node.positionInRoot.x + size.width),
            toDp(node.positionInRoot.y + size.height),
        )
    }

    private fun rectOf(node: SemanticsNodeInteraction): Rect = rectOf(node.fetchSemanticsNode())

    private fun rect(tag: String, unmerged: Boolean = false): Rect =
        rectOf(composeRule.onNodeWithTag(tag, useUnmergedTree = unmerged))

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun assertNear(message: String, expected: Float, actual: Float, tolerance: Float = 1f) {
        assertTrue("$message: expected $expected dp, was $actual dp", abs(expected - actual) <= tolerance)
    }

    private val isCard = SemanticsMatcher("a lesson card") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("lesson_card_") == true
    }

    private val isFilter = SemanticsMatcher("a filter button") { node ->
        node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("lessons_filter_") == true
    }

    private val hasTextLayout = SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult)

    /** How many cards on screen are on the row of the topmost one. */
    private fun firstRowCount(): Int {
        val tops = composeRule.onAllNodes(isCard).fetchSemanticsNodes()
            .filter { composeRule.onNodeWithTag(it.config[SemanticsProperties.TestTag]).isDisplayed() }
            .map { it.positionInRoot.y }
        assertTrue("cards on screen", tops.isNotEmpty())
        val top = tops.min()
        return tops.count { abs(it - top) < 1f }
    }

    /**
     * Scrolls the grid as far down as it goes. `performScrollToNode` puts the top of a card that is higher than the
     * grid (a low window) at the top of the grid, which is not yet the end.
     */
    private fun scrollGridToEnd() {
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performSemanticsAction(SemanticsActions.ScrollBy) { scrollBy ->
            scrollBy(0f, GRID_END_PX)
        }
        composeRule.waitForIdle()
    }

    private fun scrollGridToCard(lessonId: String) {
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToNode(hasTestTag(LessonsTestTags.card(lessonId)))
        composeRule.waitForIdle()
    }

    private fun assertWithinArea(message: String, rect: Rect) {
        assertTrue("$message $rect starts in the area", rect.left >= -0.5f && rect.top >= -0.5f)
        assertTrue(
            "$message $rect ends in the area $area",
            rect.right <= area.width.value + 0.5f && rect.bottom <= area.height.value + 0.5f,
        )
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun textOf(node: SemanticsNode): String = node.config[SemanticsProperties.Text].joinToString { it.text }

    @Test
    fun card_showsTexts() {
        uiState = designState()
        area = PHONE
        show()
        val ball = LessonsTestTags.card("bouncing-ball")
        val squash = LessonsTestTags.card("squash-and-stretch")
        composeRule.onNode(hasTestTag(ball) and hasText("Basics · 1")).assertExists()
        composeRule.onNode(hasTestTag(ball) and hasText("Bouncing ball")).assertExists()
        composeRule.onNode(hasTestTag(ball) and hasText("5 min · 12 frames")).assertExists()
        composeRule.onNode(hasTestTag(squash) and hasText("Basics · 2")).assertExists()
        composeRule.onNode(hasTestTag(squash) and hasText("6 min · 16 frames")).assertExists()
        composeRule.onNode(hasTestTag(LessonsTestTags.card("stick-figure-walk")) and hasText("Motion · 1"))
            .assertExists()
        composeRule.onNodeWithText("1 of 5").assertExists()
        composeRule.onNodeWithText("0 of 4").assertExists()

        // "Done" only on the lesson done, the progress bar only on the lesson in progress.
        composeRule.onAllNodes(hasText("Done"), useUnmergedTree = true).assertCountEquals(1)
        composeRule.onNode(hasText("Done") and hasAnyAncestor(hasTestTag(ball)), useUnmergedTree = true).assertExists()
        val progressTags = listOf("bouncing-ball", "squash-and-stretch", "stick-figure-walk", "blink-and-look")
            .filter { id ->
                composeRule.onAllNodesWithTag(LessonsTestTags.progress(id), useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        assertEquals(listOf("squash-and-stretch"), progressTags)

        // Where the design has them (design/context/LessonsScreen_list_light.md, minus its 28 dp status bar).
        val title = rectOf(composeRule.onNodeWithText("Lessons"))
        assertNear("title left", 20f, title.left)
        assertNear("title top", 16f, title.top)
        val all = rect(LessonsTestTags.FILTER_ALL)
        assertNear("All left", 16f, all.left)
        assertNear("All height", 48f, all.height)
        assertNear("All centre", 78f, all.center.y)
        assertNear("gap to Basics", 8f, rect(LessonsTestTags.filter("basics")).left - all.right)
        val header = rectOf(
            composeRule.onNode(hasText("Basics") and hasAnyAncestor(hasTestTag(LessonsTestTags.GRID))),
        )
        assertNear("header top", 108f, header.top)
        val ballRect = rect(ball)
        val squashRect = rect(squash)
        assertNear("card 1 left", 16f, ballRect.left)
        assertNear("card 1 top", 148f, ballRect.top)
        assertNear("card 1 width", 183.5f, ballRect.width)
        assertNear("card 1 height", 183.7f, ballRect.height)
        assertNear("card 2 left", 211.5f, squashRect.left)
        assertNear("card 2 top", 148f, squashRect.top)
        assertNear("card 2 height", 193.7f, squashRect.height)
        val bar = rect(LessonsTestTags.progress("squash-and-stretch"), unmerged = true)
        assertNear("bar height", 4f, bar.height, tolerance = 0.2f)
        assertNear("bar left", squashRect.left + 8f, bar.left)
        assertNear("bar width", squashRect.width - 16f, bar.width)
        assertNear("bar bottom", squashRect.bottom - 12f, bar.bottom)
        val walk = rect(LessonsTestTags.card("stick-figure-walk"))
        assertNear("second group card top", 394f, walk.top)

        // Every card on screen asked for its image.
        assertEquals(
            setOf("v1/bouncing-ball", "v1/squash-and-stretch", "v1/stick-figure-walk", "v1/blink-and-look"),
            thumbnailsAsked.toSet(),
        )
    }

    @Test
    fun oneFrame_singular() {
        uiState =
            readyState { card ->
                if (card.lessonId ==
                    "bouncing-ball"
                ) {
                    card.copy(minutes = 3, frameCount = 1)
                } else {
                    card
                }
            }
        show()
        composeRule.onNode(hasTestTag(LessonsTestTags.card("bouncing-ball")) and hasText("3 min · 1 frame"))
            .assertExists()
        composeRule.onAllNodesWithText("3 min · 1 frames").assertCountEquals(0)
        // Control: more than one frame reads "frames".
        composeRule.onNode(hasTestTag(LessonsTestTags.card("squash-and-stretch")) and hasText("6 min · 16 frames"))
            .assertExists()
    }

    @Test
    fun small_oneRowVisible() {
        area = SMALL
        show()
        val filters = listOf(LessonsTestTags.FILTER_ALL) + testGroups.map { LessonsTestTags.filter(it.id) }
        filters.forEach { tag -> assertNear("$tag height", 48f, rect(tag).height, tolerance = 0.5f) }

        val grid = rect(LessonsTestTags.GRID)
        assertNear("grid top", 102f, grid.top)
        listOf("bouncing-ball", "squash-and-stretch").forEach { id ->
            val card = rect(LessonsTestTags.card(id))
            composeRule.onNodeWithTag(LessonsTestTags.card(id)).assertIsDisplayed()
            assertTrue("$id $card under the filters", card.top >= grid.top)
            assertWithinArea(id, card)
        }

        // The last card can be reached.
        assertFalse(exists(LessonsTestTags.card("fireworks")))
        scrollGridToCard("fireworks")
        composeRule.onNodeWithTag(LessonsTestTags.card("fireworks")).assertIsDisplayed()
        val last = rect(LessonsTestTags.card("fireworks"))
        assertTrue("last card $last under the filters", last.top >= grid.top)
        assertWithinArea("last card", last)

        // So can the last filter button, which starts beyond the edge.
        val effects = LessonsTestTags.filter("effects")
        assertTrue("Effects ${rect(effects)} reaches beyond the edge", rect(effects).right > area.width.value)
        composeRule.onNodeWithTag(effects).performScrollTo()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(effects).assertIsDisplayed()
        assertWithinArea("Effects", rect(effects))
    }

    @Test
    fun low_titleAndFiltersShareRow() {
        // Control: with enough height the filters are under the title and the grid starts at 102 dp.
        area = SMALL
        show()
        assertNear("grid top", 102f, rect(LessonsTestTags.GRID).top)
        val titleHigh = rectOf(composeRule.onNodeWithText("Lessons"))
        assertTrue("filters under the title", rect(LessonsTestTags.FILTER_ALL).top >= titleHigh.bottom)

        listOf(LANDSCAPE, SPLIT).forEach { low ->
            area = low
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(0)
            composeRule.waitForIdle()
            assertNear("$low: grid top", 48f, rect(LessonsTestTags.GRID).top)
            val title = rectOf(composeRule.onNodeWithText("Lessons"))
            val all = rect(LessonsTestTags.FILTER_ALL)
            assertWithinArea("$low: title", title)
            assertTrue("$low: title $title in the first 48 dp", title.bottom <= 48.5f)
            assertTrue("$low: filter $all beside the title $title", all.left >= title.right)
            assertNear("$low: filter top", 0f, all.top)
            assertNear("$low: filter height", 48f, all.height, tolerance = 0.5f)

            scrollGridToCard("fireworks")
            scrollGridToEnd()
            composeRule.onNodeWithTag(LessonsTestTags.card("fireworks")).assertIsDisplayed()
            val last = rect(LessonsTestTags.card("fireworks"))
            assertNear("$low: last card ends 16 dp above the bottom", low.height.value - 16f, last.bottom)
        }
    }

    @Test
    fun cardTexts_notCut() {
        area = SMALL
        uiState = readyState { card -> if (card.lessonId == SQUASH) card.copy(progress = 0.5f) else card }
        show()
        listOf(1f, 2f).forEach { scale ->
            fontScale = scale
            composeRule.waitForIdle()
            scrollGridToCard(SQUASH)
            val card = composeRule.onNodeWithTag(LessonsTestTags.card(SQUASH)).fetchSemanticsNode()
            val texts = composeRule
                .onAllNodes(hasTextLayout and hasAnyAncestor(hasTestTag(LessonsTestTags.card(SQUASH))), true)
                .fetchSemanticsNodes()
                .sortedBy { it.positionInRoot.y }
            assertEquals(
                "scale $scale",
                listOf("Basics · 2", "Squash and stretch", "6 min · 16 frames"),
                texts.map { textOf(it) },
            )
            texts.forEach { node ->
                val text = textOf(node)
                val layout = textLayout(node)
                assertTrue(
                    "scale $scale, \"$text\": ${layout.multiParagraph.height} px of text in ${node.size.height} px",
                    layout.multiParagraph.height <= node.size.height + 0.5f,
                )
                (0 until layout.lineCount).forEach { line ->
                    assertTrue(
                        "scale $scale, \"$text\" line $line: right ${layout.getLineRight(line)} in ${node.size.width}",
                        layout.getLineRight(line) <= node.size.width + 0.5f,
                    )
                    // The title has at most two lines and may end with an ellipsis at a large font size.
                    if (scale == 1f || text != "Squash and stretch") {
                        assertFalse("scale $scale, \"$text\" line $line cut", layout.isLineEllipsized(line))
                    }
                }
            }
            assertTrue("scale $scale: at most two title lines", textLayout(texts[1]).lineCount <= 2)
            // One under the other, and the progress bar under them, all inside the card.
            texts.zipWithNext().forEach { (upper, lower) ->
                assertTrue(
                    "scale $scale: \"${textOf(lower)}\" under \"${textOf(upper)}\"",
                    lower.positionInRoot.y >= upper.positionInRoot.y + upper.size.height,
                )
            }
            val bar = composeRule.onNodeWithTag(LessonsTestTags.progress(SQUASH), useUnmergedTree = true)
                .fetchSemanticsNode()
            val lastText = texts.last()
            assertTrue(
                "scale $scale: bar under the texts",
                bar.positionInRoot.y >= lastText.positionInRoot.y + lastText.size.height,
            )
            assertTrue(
                "scale $scale: bar inside the card",
                bar.positionInRoot.y + bar.size.height <= card.positionInRoot.y + card.size.height,
            )
        }
    }

    @Test
    fun columns_followWidth() {
        show()
        val expected = listOf(
            DpSize(577.dp, 793.dp) to 3,
            DpSize(504.dp, 793.dp) to 3,
            DpSize(503.dp, 793.dp) to 2,
            PHONE to 2,
            SMALL to 2,
        )
        expected.forEach { (size, columns) ->
            area = size
            composeRule.waitForIdle()
            assertEquals("cards on the first row at $size", columns, firstRowCount())
            // The cards share the row: equal widths, 12 dp apart, 16 dp from the edges.
            val first = rect(LessonsTestTags.card("bouncing-ball"))
            val width = (size.width.value - 32f - 12f * (columns - 1)) / columns
            assertNear("card width at $size", width, first.width)
            assertNear("card left at $size", 16f, first.left)
        }
    }

    @Test
    fun restored_afterLoading_keepsScroll() {
        area = SMALL
        val restorationTester = StateRestorationTester(composeRule)
        restorationTester.setContent { Content() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performScrollToIndex(14)
        composeRule.onNodeWithTag(LessonsTestTags.filter("effects")).performScrollTo()
        composeRule.waitForIdle()
        // Control: the grid and the filter row are scrolled.
        assertFalse(exists(LessonsTestTags.card("bouncing-ball")))
        val cardBefore = rect(LessonsTestTags.card("run-cycle"))
        val filterBefore = rect(LessonsTestTags.FILTER_ALL)
        composeRule.onNodeWithTag(LessonsTestTags.card("run-cycle")).assertIsDisplayed()
        assertTrue("filters scrolled: $filterBefore", filterBefore.left < 16f)

        // The system stops the app; the new process reads the list on the device, then waits for the download.
        uiState = LessonsUiState.Starting
        restorationTester.emulateSavedInstanceStateRestore()
        composeRule.waitForIdle()
        assertFalse(exists(LessonsTestTags.GRID))
        assertFalse(exists(LessonsTestTags.FILTERS))
        uiState = LessonsUiState.Loading
        composeRule.waitForIdle()
        assertTrue(exists(LessonsTestTags.SKELETON))
        assertFalse(exists(LessonsTestTags.GRID))

        uiState = readyState()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(LessonsTestTags.card("run-cycle")).assertIsDisplayed()
        val cardAfter = rect(LessonsTestTags.card("run-cycle"))
        assertNear("card top", cardBefore.top, cardAfter.top, tolerance = 0.5f)
        assertNear("card left", cardBefore.left, cardAfter.left, tolerance = 0.5f)
        assertFalse(exists(LessonsTestTags.card("bouncing-ball")))
        assertNear("filter left", filterBefore.left, rect(LessonsTestTags.FILTER_ALL).left, tolerance = 0.5f)
    }

    @Test
    fun starting_onlyTitle() {
        uiState = LessonsUiState.Starting
        show()
        composeRule.onNodeWithText("Lessons").assertIsDisplayed()
        assertFalse(exists(LessonsTestTags.FILTERS))
        assertFalse(exists(LessonsTestTags.SKELETON))
        assertFalse(exists(LessonsTestTags.GRID))
        assertFalse(exists(LessonsTestTags.ERROR))
    }

    @Test
    fun loading_nothingToTap() {
        uiState = LessonsUiState.Loading
        show()
        assertTrue(exists(LessonsTestTags.SKELETON))
        composeRule.onNodeWithTag(LessonsTestTags.SKELETON).assertIsDisplayed()
        assertFalse(exists(LessonsTestTags.GRID))
        composeRule.onAllNodes(isCard).assertCountEquals(0)
        composeRule.onAllNodes(isFilter).assertCountEquals(5)
        listOf("All", "Basics", "Motion", "Characters", "Effects").forEach { text ->
            composeRule.onNode(isFilter and hasText(text)).assertExists().assertIsNotEnabled()
        }
        composeRule.onNodeWithTag(LessonsTestTags.FILTER_ALL).assertIsSelected()
        composeRule.onAllNodes(isFilter).fetchSemanticsNodes().forEach { node ->
            composeRule.onNodeWithTag(node.config[SemanticsProperties.TestTag]).performClick()
        }
        composeRule.waitForIdle()
        assertEquals(emptyList<String?>(), selected)
        assertEquals(emptyList<String>(), clicked)

        // Control: on the list the same buttons report the group, and "All" reports null.
        uiState = readyState()
        composeRule.waitForIdle()
        assertFalse(exists(LessonsTestTags.SKELETON))
        composeRule.onAllNodes(isFilter).assertCountEquals(5)
        composeRule.onNodeWithTag(LessonsTestTags.FILTER_ALL).assertIsSelected()
        composeRule.onNodeWithTag(LessonsTestTags.filter("motion")).assertIsNotSelected().performClick()
        composeRule.onNodeWithTag(LessonsTestTags.FILTER_ALL).performClick()
        assertEquals(listOf("motion", null), selected)

        // The button of the group chosen is the selected one.
        uiState = readyState(selectedGroup = "motion")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(LessonsTestTags.filter("motion")).assertIsSelected()
        composeRule.onNodeWithTag(LessonsTestTags.FILTER_ALL).assertIsNotSelected()
        composeRule.onAllNodes(isCard).assertCountEquals(4)
    }

    @Test
    fun error_retryFullyVisible() {
        uiState = LessonsUiState.Error
        area = SMALL
        show()
        listOf(SMALL, LANDSCAPE).forEachIndexed { i, size ->
            area = size
            composeRule.waitForIdle()
            assertTrue(exists(LessonsTestTags.ERROR))
            assertFalse(exists(LessonsTestTags.FILTERS))
            assertFalse(exists(LessonsTestTags.GRID))
            val heading = rectOf(composeRule.onNodeWithText("Lessons didn't load"))
            val message = rectOf(
                composeRule.onNodeWithText("The lesson server is not responding. Your projects still work."),
            )
            val retry = rect(LessonsTestTags.RETRY)
            val title = rectOf(composeRule.onNodeWithText("Lessons"))
            composeRule.onNodeWithTag(LessonsTestTags.RETRY).assertIsDisplayed()
            composeRule.onNodeWithText("Try again").assertIsDisplayed()
            assertTrue("$size: heading $heading under the title $title", heading.top >= title.bottom)
            assertTrue("$size: message $message under the heading $heading", message.top >= heading.bottom)
            assertTrue("$size: button $retry under the message $message", retry.top >= message.bottom)
            assertTrue("$size: button $retry at least 48 dp high", retry.height >= 48f)
            assertWithinArea("$size: heading", heading)
            assertWithinArea("$size: button", retry)

            assertEquals(i, retries)
            composeRule.onNodeWithTag(LessonsTestTags.RETRY).performClick()
            assertEquals(i + 1, retries)
        }
    }

    @Test
    fun cardClick_reportsLesson() {
        show()
        // Control: nothing reported before the tap.
        assertEquals(emptyList<String>(), clicked)
        composeRule.onNodeWithTag(LessonsTestTags.card("squash-and-stretch")).performClick()
        assertEquals(listOf("squash-and-stretch"), clicked)
        scrollGridToCard("fireworks")
        composeRule.onNodeWithTag(LessonsTestTags.card("fireworks")).performClick()
        assertEquals(listOf("squash-and-stretch", "fireworks"), clicked)
        assertEquals(emptyList<String?>(), selected)
    }

    private companion object {
        const val SQUASH = "squash-and-stretch"

        /** More than the whole list is high, in px. */
        const val GRID_END_PX = 100_000f
        val SMALL = DpSize(360.dp, 488.dp)
        val PHONE = DpSize(411.dp, 783.dp)
        val LANDSCAPE = DpSize(640.dp, 232.dp)
        val SPLIT = DpSize(360.dp, 216.dp)
    }
}
