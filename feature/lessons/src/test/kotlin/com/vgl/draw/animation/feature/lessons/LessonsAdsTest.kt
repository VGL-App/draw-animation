package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.ads.AdFormat
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.NativeAdAssets
import com.vgl.draw.animation.core.ads.NativeAdCard
import com.vgl.draw.animation.core.ads.NativeAdSize
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The ads of the lesson list (lessons spec, KB-9; plan T-051), with the fixed ads of [FakeLessonsAdSlots]. The window
 * is high enough for the whole library, 18 cards and 4 ad cells, to be in the tree; the screen gets [area] of it. All
 * numbers in dp, read from `positionInRoot` and `size`, which the scrolling parents do not clip.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w900dp-h3000dp-xxhdpi")
class LessonsAdsTest {
    @get:Rule
    val composeRule = createComposeRule()

    private var uiState by mutableStateOf<LessonsUiState>(readyState())
    private var area by mutableStateOf(DpSize(411.dp, 3000.dp))
    private var slots by mutableStateOf<LessonsAdSlots>(FakeLessonsAdSlots())

    /** Not null: only an ad card of this size, tagged [CONTROL_TAG], instead of the screen. */
    private var control by mutableStateOf<DpSize?>(null)
    private lateinit var grid: LazyGridState

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            Box(Modifier.fillMaxSize()) {
                val size = control
                if (size == null) {
                    Box(Modifier.size(area.width, area.height)) {
                        LessonsScreen(
                            uiState = uiState,
                            thumbnails = emptyMap(),
                            onSelectGroup = {},
                            onLessonClick = {},
                            onRetry = {},
                            onThumbnailNeeded = {},
                            gridState = rememberLazyGridState().also { grid = it },
                            adSlots = slots,
                        )
                    }
                } else {
                    NativeAdCard(
                        controlAssets,
                        NativeAdSize.CARD,
                        Modifier.width(size.width).testTag(CONTROL_TAG),
                        cardHeight = size.height,
                    )
                }
            }
        }
    }

    private fun show() {
        composeRule.setContent { Content() }
        composeRule.waitForIdle()
    }

    private fun rectOf(node: SemanticsNode): Rect {
        val density = composeRule.density.density
        val size = node.size.toSize()
        val left = node.positionInRoot.x / density
        val top = node.positionInRoot.y / density
        return Rect(left, top, left + size.width / density, top + size.height / density)
    }

    private fun rect(tag: String): Rect = rectOf(composeRule.onNodeWithTag(tag).fetchSemanticsNode())

    private fun count(tag: String): Int = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().size

    private fun tagOf(node: SemanticsNode): String? = node.config.getOrNull(SemanticsProperties.TestTag)

    private val isAd = SemanticsMatcher("an ad cell") { tagOf(it)?.startsWith("lessons_grid_ad_") == true }
    private val isCell = SemanticsMatcher("a card or an ad cell") {
        tagOf(it)?.startsWith("lesson_card_") == true || tagOf(it)?.startsWith("lessons_grid_ad_") == true
    }

    /** Tags of the cards and the ad cells as they are read: row by row, from the left. */
    private fun cellsInReadingOrder(): List<String> = composeRule.onAllNodes(isCell).fetchSemanticsNodes()
        .sortedWith(compareBy({ it.positionInRoot.y }, { it.positionInRoot.x }))
        .map { tagOf(it)!! }

    private fun adPlaces(): List<Int> =
        cellsInReadingOrder().mapIndexedNotNull { i, tag -> i.takeIf { tag.startsWith("lessons_grid_ad_") } }

    private fun adCount(): Int = composeRule.onAllNodes(isAd).fetchSemanticsNodes().size

    private fun scrollToEnd() {
        composeRule.onNodeWithTag(LessonsTestTags.GRID).performSemanticsAction(SemanticsActions.ScrollBy) {
            it(0f, END_PX)
        }
        composeRule.waitForIdle()
    }

    private fun mediaHeightIn(tag: String): Float = rectOf(
        composeRule.onNode(hasTestTag(MEDIA_TAG) and hasAnyAncestor(hasTestTag(tag)), useUnmergedTree = true)
            .fetchSemanticsNode(),
    ).height

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertTrue("$message: expected $expected dp, was $actual dp", abs(expected - actual) <= 1f)
    }

    private fun section(id: String, cards: Int) = LessonSectionUi(
        id = id,
        title = id,
        doneCount = 0,
        lessonCount = cards,
        cards = (1..cards).map { cardOf(entry("$id-$it", id, "$id $it", 5, 12), number = it, groupTitle = id) },
    )

    /** H header, C card, A ad cell. */
    private fun shape(entries: List<LessonsGridEntry>): String = entries.joinToString("") {
        when (it) {
            is LessonsGridEntry.Header -> "H"
            is LessonsGridEntry.Card -> "C"
            is LessonsGridEntry.Ad -> "A"
        }
    }

    @Test
    fun entries_headersNotCounted() {
        val twoGroups = listOf(section("a", 2), section("b", 1))
        assertEquals("HCCAHC", shape(lessonsGridEntries(twoGroups, listOf(2))))

        val nine = lessonsGridEntries(listOf(section("a", 9)), listOf(4, 9))
        assertEquals("HCCCCACCCCAC", shape(nine))
        assertEquals("every key once: ${nine.map { it.key }}", nine.size, nine.map { it.key }.toSet().size)
        assertEquals(listOf("ad_0", "ad_1"), nine.filterIsInstance<LessonsGridEntry.Ad>().map { it.key })

        val none = lessonsGridEntries(twoGroups, emptyList())
        assertEquals(listOf("header_a", "lesson_a-1", "lesson_a-2", "header_b", "lesson_b-1"), none.map { it.key })
    }

    @Test
    fun gridAd_afterEveryFourthCard_headersNotCounted() {
        show()
        listOf(411.dp, 577.dp).forEach { width ->
            area = DpSize(width, 3000.dp)
            composeRule.waitForIdle()
            val cells = cellsInReadingOrder()
            assertEquals("cells at $width: $cells", 22, cells.size)
            assertEquals("places of the ads at $width", listOf(4, 9, 14, 19), adPlaces())
            // The cards keep their order around the ads.
            assertEquals(
                testLessons.map { LessonsTestTags.card(it.id) },
                cells.filter { it.startsWith("lesson_card_") },
            )
            // A header takes the whole row: its count ends at the edge of the grid.
            val counts = listOf("0 of 5", "0 of 4").flatMap { text ->
                composeRule.onAllNodes(hasText(text) and hasAnyAncestor(hasTestTag(LessonsTestTags.GRID)))
                    .fetchSemanticsNodes()
            }
            assertEquals(4, counts.size)
            counts.forEach { assertNear("end of a header at $width", width.value - 16f, rectOf(it).right) }
        }
    }

    @Test
    fun gridAd_countsTheFilteredList() {
        uiState = readyState("basics")
        show()
        assertEquals(6, cellsInReadingOrder().size)
        assertEquals(listOf(4), adPlaces())
        uiState = readyState("motion")
        composeRule.waitForIdle()
        assertEquals(4, cellsInReadingOrder().size)
        assertEquals(emptyList<Int>(), adPlaces())
    }

    @Test
    fun gridAd_mediaFloor() {
        show()
        val ad = LessonsTestTags.gridAd(0)
        var cell = DpSize.Zero
        listOf(360.dp, 411.dp, 504.dp, 577.dp).forEach { width ->
            area = DpSize(width, 3000.dp)
            composeRule.waitForIdle()
            val adRect = rect(ad)
            assertNear("ad cell at $width", 228f, adRect.height)
            val media = mediaHeightIn(ad)
            assertTrue("media at $width is $media dp high", media >= 119.5f)
            cell = DpSize(adRect.width.dp, rect(LessonsTestTags.card("bouncing-ball")).height.dp)
        }
        // Control: in an ad cell only as high as a lesson card the media is under the floor.
        control = cell
        composeRule.waitForIdle()
        val media = mediaHeightIn(CONTROL_TAG)
        assertTrue("control: media in a cell of $cell is $media dp high", media < 119.5f)
    }

    @Test
    fun bottomBar_onlyInList_lastCardAbove() {
        area = SMALL
        show()
        assertEquals("bars in the list", 1, count(FAKE_BOTTOM_BAR_TAG))
        val bar = rect(FAKE_BOTTOM_BAR_TAG)
        assertNear("bar ends 16 dp over the app's navigation bar", area.height.value - 16f, bar.bottom)
        // Before a scroll: the whole first row over the bar.
        listOf("bouncing-ball", "squash-and-stretch").forEach { id ->
            val card = rect(LessonsTestTags.card(id))
            assertTrue("$id ends at ${card.bottom}, bar starts at ${bar.top}", card.bottom <= bar.top)
        }
        scrollToEnd()
        val last = rect(LessonsTestTags.card("fireworks"))
        assertTrue("last card ends at ${last.bottom}, bar starts at ${bar.top}", last.bottom <= bar.top + 0.5f)

        listOf(LessonsUiState.Loading, LessonsUiState.Error, LessonsUiState.Starting).forEach { state ->
            uiState = state
            composeRule.waitForIdle()
            assertEquals("bars in $state", 0, count(FAKE_BOTTOM_BAR_TAG))
            assertEquals("ad cells in $state", 0, adCount())
        }
    }

    @Test
    fun low_noBottomBar_scrollKept() {
        area = DpSize(411.dp, 700.dp)
        show()
        composeRule.onNodeWithTag(LessonsTestTags.GRID)
            .performScrollToNode(hasTestTag(LessonsTestTags.card("rain")))
        composeRule.waitForIdle()
        // Control: a bar before the phone is turned, and a list scrolled far down.
        assertEquals(1, count(FAKE_BOTTOM_BAR_TAG))
        val before = composeRule.runOnIdle { grid.firstVisibleItemIndex }
        assertTrue("scrolled to item $before", before >= 10)

        area = DpSize(640.dp, 232.dp)
        composeRule.waitForIdle()
        assertEquals(0, count(FAKE_BOTTOM_BAR_TAG))
        val after = composeRule.runOnIdle { grid.firstVisibleItemIndex }
        assertTrue("first item was $before, is $after", abs(before - after) <= 2)
    }

    @Test
    fun bottomBar_fromHeight360() {
        area = DpSize(360.dp, 359.dp)
        show()
        assertEquals("bars at 359 dp", 0, count(FAKE_BOTTOM_BAR_TAG))
        area = DpSize(360.dp, 360.dp)
        composeRule.waitForIdle()
        assertEquals("bars at 360 dp", 1, count(FAKE_BOTTOM_BAR_TAG))
    }

    private fun spaceUnderLastCard(): Dp {
        scrollToEnd()
        return (rect(LessonsTestTags.GRID).bottom - rect(LessonsTestTags.card("fireworks")).bottom).dp
    }

    @Test
    fun placementsOff_nothingKept() {
        // No ads controller in tests: the app's own slots are off.
        slots = DefaultLessonsAdSlots
        area = SMALL
        show()
        assertEquals(0, adCount())
        assertNear("space under the last card", 16f, spaceUnderLastCard().value)
        // Control: the same measure sees the space of a bar.
        slots = FakeLessonsAdSlots()
        composeRule.waitForIdle()
        assertNear("space under the last card with a bar", 138f, spaceUnderLastCard().value)
    }

    @Test
    fun placements_matchSpec() {
        assertEquals(AdFormat.NATIVE_IN_COLLECTION, AdPlacement.LESSONS_GRID.format)
        assertEquals(4, AdPlacement.LESSONS_GRID.nativeEvery)
        assertTrue("keeps its space", AdPlacement.LESSONS_GRID.keepSpaceWhenPoolEmpty)
        assertEquals(AdFormat.NATIVE_SMALL, AdPlacement.LESSONS_BOTTOM.format)
        assertEquals(listOf(AdPlacement.LESSONS_GRID), lessonsInContentAds())
    }

    private companion object {
        const val CONTROL_TAG = "control_ad"

        /** Tag of the media area inside `NativeAdCard` (internal to :core:ads). */
        const val MEDIA_TAG = "native_ad_media"
        const val END_PX = 100_000f

        /** What the app shell leaves on a 360 x 640 phone. */
        val SMALL = DpSize(360.dp, 488.dp)
        val controlAssets = NativeAdAssets(
            headline = "Sponsored app name",
            advertiser = "Advertiser",
            body = null,
            callToAction = "Install",
            icon = null,
            hasMedia = true,
        )
    }
}
