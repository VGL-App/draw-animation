package com.vgl.draw.animation.feature.onboarding

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.ads.NativeStepAdDefaults
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * [OnboardingScreen] with the page held by the test as the route holds it in its view model: each callback changes
 * the page the way [OnboardingViewModel] does. The step ad is a fake that records the step it receives. Positions of
 * content that may be scrolled are read with `positionInRoot` and `size`, because `boundsInWindow` is clipped to
 * what is visible.
 */
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val page = mutableIntStateOf(0)
    private val adAllowed = mutableStateOf(true)
    private val emptyAd = mutableStateOf(false)
    private val fontScale = mutableFloatStateOf(1f)

    /** Changing it builds the screen again, as a new entry into it. */
    private val run = mutableIntStateOf(0)

    private var nextCalls = 0
    private var backCalls = 0
    private var startCalls = 0
    private val settled = mutableListOf<Int>()
    private val steps = mutableListOf<Int>()
    private var adCalls = 0
    private var adHeight: Dp = 0.dp

    private fun show() {
        composeRule.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale.floatValue)) {
                AppTheme(darkTheme = false) {
                    adHeight = NativeStepAdDefaults.height()
                    key(run.intValue) {
                        OnboardingScreen(
                            page = page.intValue,
                            adAllowed = adAllowed.value,
                            onNext = {
                                nextCalls++
                                page.intValue = min(page.intValue + 1, LAST_PAGE)
                            },
                            onBack = {
                                backCalls++
                                page.intValue = max(page.intValue - 1, 0)
                            },
                            onPageSettled = {
                                settled += it
                                page.intValue = it
                            },
                            onStartDrawing = { startCalls++ },
                            stepAd = { step, modifier ->
                                adCalls++
                                steps += step
                                // Every ad source empty: the card draws nothing.
                                if (!emptyAd.value) Box(modifier.background(Color.Gray))
                            },
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    /** Builds the screen again on [startPage], with the clock stopped. */
    private fun restartAt(startPage: Int) {
        page.intValue = startPage
        nextCalls = 0
        backCalls = 0
        run.intValue++
        frame()
    }

    /** One frame of the stopped clock; without the idle waits, a page change does not reach the screen. */
    private fun frame() {
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.waitForIdle()
    }

    private fun runFor(millis: Long) = repeat((millis / FRAME_MILLIS).toInt()) { frame() }

    private fun tap() {
        composeRule.onNodeWithTag(OnboardingTestTags.BUTTON).performClick()
    }

    private fun back() {
        composeRule.runOnUiThread { composeRule.activity.onBackPressedDispatcher.onBackPressed() }
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean = composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun counter(page: Int) = "${page + 1} / $PAGE_COUNT"

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow

    /** Unclipped rectangle of a node, in root coordinates. */
    private fun SemanticsNode.fullRect(): Rect =
        Rect(positionInRoot, androidx.compose.ui.geometry.Size(size.width.toFloat(), size.height.toFloat()))

    private fun fullRect(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().fullRect()

    private fun fullRectOfText(text: String): Rect =
        composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().fullRect()

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun windowRect(): Rect = composeRule.onRoot().fetchSemanticsNode().boundsInWindow

    /** The x of the illustration of a page centered in the pager; the same for every page. */
    private fun illustrationX(page: Int): Float =
        composeRule.onNodeWithTag(OnboardingTestTags.illustration(page)).fetchSemanticsNode().positionInRoot.x

    /** The page whose illustration sits where a centered page's illustration does, or null while between pages. */
    private fun centeredPage(referenceX: Float): Int? = (0 until PAGE_COUNT).firstOrNull { p ->
        composeRule.onAllNodesWithTag(OnboardingTestTags.illustration(p)).fetchSemanticsNodes()
            .any { abs(it.positionInRoot.x - referenceX) <= 1f }
    }

    private fun assertNear(message: String, expected: Float, actual: Float) {
        assertTrue("$message: expected $expected, was $actual", abs(expected - actual) <= 1f)
    }

    private fun assertSameRect(message: String, expected: Rect, actual: Rect) {
        assertNear("$message left", expected.left, actual.left)
        assertNear("$message top", expected.top, actual.top)
        assertNear("$message right", expected.right, actual.right)
        assertNear("$message bottom", expected.bottom, actual.bottom)
    }

    @Test
    fun fastNextTaps_eachMovesOnePage() {
        show()
        val referenceX = illustrationX(0)
        composeRule.mainClock.autoAdvance = false
        for (gap in TAP_GAPS_MILLIS) {
            restartAt(0)
            repeat(3) { tapIndex ->
                tap()
                if (tapIndex < 2) runFor(gap)
            }
            runFor(SETTLE_MILLIS)
            assertTrue("gap $gap: counter shows 4 / 4", hasText(counter(3)))
            assertEquals("gap $gap: onNext calls", 3, nextCalls)
            assertEquals("gap $gap: centered page", 3, centeredPage(referenceX))
        }
    }

    @Test
    fun nextThenBack_returnsToSamePage() {
        show()
        val referenceX = illustrationX(0)
        composeRule.mainClock.autoAdvance = false
        for (gap in TAP_GAPS_MILLIS) {
            restartAt(0)
            tap()
            frame()
            runFor(gap)
            back()
            runFor(SETTLE_MILLIS)
            assertTrue("gap $gap: counter shows 1 / 4", hasText(counter(0)))
            assertEquals("gap $gap: centered page", 0, centeredPage(referenceX))
            assertEquals("gap $gap: onBack calls", 1, backCalls)
            assertFalse("gap $gap: activity finishing", composeRule.activity.isFinishing)
        }
    }

    @Test
    fun dragBackWhileSliding_counterMatchesPage() {
        show()
        val referenceX = illustrationX(0)
        composeRule.mainClock.autoAdvance = false
        for (gap in DRAG_GAPS_MILLIS) {
            restartAt(0)
            tap()
            frame()
            runFor(gap)
            composeRule.onNodeWithTag(OnboardingTestTags.PAGER).performTouchInput { swipeRight() }
            runFor(SETTLE_MILLIS)
            val centered = centeredPage(referenceX)
            assertNotNull("gap $gap: a page is centered", centered)
            assertTrue("gap $gap: counter of page $centered", hasText(counter(centered!!)))
            assertEquals("gap $gap: page state", centered, page.intValue)
        }
    }

    @Test
    fun startDrawing_ignoredUntilLastPageShows() {
        page.intValue = 2
        show()
        composeRule.mainClock.autoAdvance = false
        tap()
        frame()
        // The button already reads "Start drawing", but page 4 is not shown yet.
        assertTrue(hasText("Start drawing"))
        tap()
        frame()
        assertEquals(0, startCalls)

        runFor(SETTLE_MILLIS)
        tap()
        frame()
        assertEquals(1, startCalls)
    }

    @Test
    fun eachPage_showsTextsOfDesign() {
        show()
        for (p in 0 until PAGE_COUNT) {
            page.intValue = p
            composeRule.waitForIdle()
            assertTrue("page $p counter", hasText(counter(p)))
            assertTrue("page $p title", hasText(TITLES[p]))
            assertTrue("page $p description", hasText(DESCRIPTIONS[p]))
            val label = if (p == LAST_PAGE) "Start drawing" else "Next"
            val other = if (p == LAST_PAGE) "Next" else "Start drawing"
            assertTrue("page $p button", hasText(label))
            assertFalse("page $p no other label", hasText(other))
        }
    }

    @Test
    fun noSkip_onlyBottomButtonClickable() {
        show()
        for (p in 0 until PAGE_COUNT) {
            page.intValue = p
            composeRule.waitForIdle()
            val clickable = composeRule.onAllNodes(hasClickAction()).fetchSemanticsNodes()
            assertEquals("page $p clickable nodes", 1, clickable.size)
            assertEquals(OnboardingTestTags.BUTTON, clickable.single().config.getOrNull(SemanticsProperties.TestTag))
        }
    }

    @Test
    fun systemBack_onPage3_callsOnBack() {
        page.intValue = 2
        show()
        back()
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
        assertFalse(composeRule.activity.isFinishing)
        assertTrue(hasText(counter(1)))
    }

    @Test
    fun swipeLeft_nextPage_swipeRight_previous() {
        show()
        composeRule.onNodeWithTag(OnboardingTestTags.PAGER).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertEquals(listOf(1), settled)
        assertTrue(hasText(counter(1)))

        composeRule.onNodeWithTag(OnboardingTestTags.PAGER).performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        assertEquals(listOf(1, 0), settled)
        assertTrue(hasText(counter(0)))
    }

    @Test
    fun swipeLeftOnLastPage_nothing() {
        page.intValue = 3
        show()
        composeRule.onNodeWithTag(OnboardingTestTags.PAGER).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        assertTrue(hasText(counter(3)))
        assertEquals(0, startCalls)
        assertEquals(emptyList<Int>(), settled)
    }

    @Test
    fun stepAd_receivesSettledPage() {
        show()
        assertEquals(0, steps.last())
        composeRule.mainClock.autoAdvance = false
        val pager = composeRule.onNodeWithTag(OnboardingTestTags.PAGER)
        pager.performTouchInput {
            down(center)
            moveBy(Offset(-width * 0.3f, 0f))
            moveBy(Offset(-width * 0.3f, 0f))
        }
        runFor(SWIPE_STEP_MILLIS)
        // Halfway through the swipe, past the middle of page 2: the card still has the step of page 1.
        assertEquals(0, steps.last())

        pager.performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertEquals(1, steps.last())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun adNotAllowed_noFrame_buttonSamePlace() {
        show()
        assertTrue(exists(OnboardingTestTags.AD_FRAME))
        val withAd = bounds(OnboardingTestTags.BUTTON)

        adAllowed.value = false
        composeRule.waitForIdle()
        assertFalse(exists(OnboardingTestTags.AD_FRAME))
        assertSameRect("button", withAd, bounds(OnboardingTestTags.BUTTON))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun adFrame_heightAndGapToButton() {
        show()
        val frame = bounds(OnboardingTestTags.AD_FRAME)
        val button = bounds(OnboardingTestTags.BUTTON)
        val window = windowRect()
        assertNear("frame height", px(adHeight), frame.height)
        assertTrue("gap ${button.top - frame.bottom}", button.top - frame.bottom >= px(24.dp) - 0.5f)
        assertNear("frame left", window.left + px(16.dp), frame.left)
        assertNear("frame right", window.right - px(16.dp), frame.right)

        // Every ad source empty: the frame keeps its height and the button does not move.
        emptyAd.value = true
        composeRule.waitForIdle()
        assertSameRect("frame", frame, bounds(OnboardingTestTags.AD_FRAME))
        assertSameRect("button", button, bounds(OnboardingTestTags.BUTTON))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w891dp-h411dp-xxhdpi")
    fun landscape_buttonFullyVisible() {
        assertButtonFullyVisibleWithoutFrame()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w640dp-h360dp-xxhdpi")
    fun landscapeSmall_buttonFullyVisible() {
        assertButtonFullyVisibleWithoutFrame()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w320dp-h891dp-xxhdpi")
    fun narrowWindow_illustrationFitsWidth_keepsRatio() {
        show()
        val illustration = fullRect(OnboardingTestTags.illustration(0))
        val widest = windowRect().width - px(48.dp)
        assertTrue("illustration width ${illustration.width} above $widest", illustration.width <= widest + 1f)
        val heightForRatio = illustration.width * 190f / 300f
        assertTrue(
            "illustration ${illustration.width} x ${illustration.height} is not 300 : 190",
            abs(illustration.height - heightForRatio) <= 1f,
        )
    }

    private fun assertButtonFullyVisibleWithoutFrame() {
        show()
        val button = fullRect(OnboardingTestTags.BUTTON)
        assertTrue("button height ${button.height}", button.height >= px(48.dp) - 0.5f)
        assertTrue("button bottom ${button.bottom} in ${windowRect()}", button.bottom <= windowRect().height + 1f)
        assertFalse(exists(OnboardingTestTags.AD_FRAME))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun portraitSmall_keepsAdFrame() {
        show()
        assertTrue("font scale 1", exists(OnboardingTestTags.AD_FRAME))
        fontScale.floatValue = 2f
        composeRule.waitForIdle()
        assertTrue("font scale 2", exists(OnboardingTestTags.AD_FRAME))
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun button_samePlaceOnAllPages() {
        show()
        val first = bounds(OnboardingTestTags.BUTTON)
        for (allowed in listOf(true, false)) {
            adAllowed.value = allowed
            for (p in 0 until PAGE_COUNT) {
                page.intValue = p
                composeRule.waitForIdle()
                assertSameRect("ad $allowed page $p", first, bounds(OnboardingTestTags.BUTTON))
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun fontScale2_gapAtLeast24_buttonOnScreen() {
        fontScale.floatValue = 2f
        show()
        val frame = fullRect(OnboardingTestTags.AD_FRAME)
        val button = fullRect(OnboardingTestTags.BUTTON)
        assertTrue("gap ${button.top - frame.bottom}", button.top - frame.bottom >= px(24.dp) - 0.5f)
        assertTrue("button bottom ${button.bottom}", button.bottom <= windowRect().height + 1f)
        assertFalse("button overlaps the frame", button.overlaps(frame))
    }

    @Test
    fun next_doesNotWaitForAd() {
        emptyAd.value = true
        show()
        composeRule.mainClock.autoAdvance = false
        tap()
        assertEquals(1, nextCalls)
    }

    @Test
    fun onlyStepAd_drawn() {
        adAllowed.value = false
        show()
        assertEquals(0, adCalls)

        adAllowed.value = true
        composeRule.waitForIdle()
        assertTrue("step ad calls $adCalls", adCalls > 0)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun small_everyPageReadableWithoutScroll() {
        show()
        assertEveryPageReadable()
        // Control: at this size the illustration is still there, smaller and with its ratio.
        val illustration = fullRect(OnboardingTestTags.illustration(LAST_PAGE))
        assertTrue("illustration height ${illustration.height}", illustration.height >= px(48.dp) - 0.5f)
        assertNear("ratio", illustration.height * 300f / 190f, illustration.width)
    }

    /** 360 x 640 less the system bars: the texts take the place of the illustration. */
    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h568dp-xxhdpi")
    fun smallWithBars_everyPageReadableWithoutScroll() {
        show()
        assertEveryPageReadable()
        assertFalse("illustration", exists(OnboardingTestTags.illustration(LAST_PAGE)))
    }

    private fun assertEveryPageReadable() {
        val frameTop = fullRect(OnboardingTestTags.AD_FRAME).top
        for (p in 0 until PAGE_COUNT) {
            page.intValue = p
            composeRule.waitForIdle()
            val title = fullRect(OnboardingTestTags.title(p))
            val description = fullRectOfText(DESCRIPTIONS[p])
            val dots = fullRect(OnboardingTestTags.PAGE_INDICATOR)
            assertTrue("page $p title ${title.top}", title.top >= px(48.dp) - 1f)
            assertFalse("page $p title and description overlap", title.overlaps(description))
            assertTrue(
                "page $p description ${description.bottom} above dots ${dots.top}",
                description.bottom <= dots.top,
            )
            assertTrue("page $p dots ${dots.bottom} above the frame $frameTop", dots.bottom <= frameTop + 1f)
            assertFalse("page $p scroll hint", exists(OnboardingTestTags.SCROLL_HINT))
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun fontScale2_hintUntilScrolledToEnd() {
        fontScale.floatValue = 2f
        page.intValue = 1
        show()
        assertTrue("hint before scrolling", exists(OnboardingTestTags.SCROLL_HINT))
        repeat(4) {
            composeRule.onNodeWithTag(OnboardingTestTags.CONTENT).performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        assertFalse("hint at the end", exists(OnboardingTestTags.SCROLL_HINT))
        val frameTop = fullRect(OnboardingTestTags.AD_FRAME).top
        assertTrue("description above the frame", fullRectOfText(DESCRIPTIONS[1]).bottom <= frameTop + 1f)
        assertTrue("dots above the frame", fullRect(OnboardingTestTags.PAGE_INDICATOR).bottom <= frameTop + 1f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun nextPage_startsAtTop() {
        fontScale.floatValue = 2f
        show()
        val topBarBottom = px(48.dp)
        repeat(2) {
            composeRule.onNodeWithTag(OnboardingTestTags.CONTENT).performTouchInput { swipeUp() }
            composeRule.waitForIdle()
        }
        // Control: the content was scrolled, the title of page 1 went under the top bar.
        assertTrue(fullRect(OnboardingTestTags.title(0)).top < topBarBottom - 1f)

        tap()
        composeRule.waitForIdle()
        val top = fullRect(OnboardingTestTags.title(1)).top
        assertTrue("title top $top under the top bar $topBarBottom", top >= topBarBottom - 1f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun firstFrame_noScrollHint() {
        composeRule.mainClock.autoAdvance = false
        show()
        assertTrue(exists(OnboardingTestTags.CONTENT))
        assertFalse(exists(OnboardingTestTags.SCROLL_HINT))
    }

    @Test
    fun fontScale2_textsNotEllipsized() {
        fontScale.floatValue = 2f
        page.intValue = 3
        show()
        val nodes = listOf(
            composeRule.onNodeWithTag(OnboardingTestTags.title(3), useUnmergedTree = true).fetchSemanticsNode(),
            composeRule.onNodeWithText(DESCRIPTIONS[3], useUnmergedTree = true).fetchSemanticsNode(),
            composeRule.onNodeWithText("Start drawing", useUnmergedTree = true).fetchSemanticsNode(),
        )
        for (node in nodes) {
            val results = mutableListOf<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
            val layout = results.single()
            val text = layout.layoutInput.text.text
            for (line in 0 until layout.lineCount) {
                assertFalse("\"$text\" line $line ellipsized", layout.isLineEllipsized(line))
                assertTrue(
                    "\"$text\" line $line right ${layout.getLineRight(line)} in ${node.size.width}",
                    layout.getLineRight(line) <= node.size.width + 1f,
                )
            }
        }
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun button_atLeast48dp() {
        show()
        assertTrue(bounds(OnboardingTestTags.BUTTON).height >= px(48.dp) - 0.5f)
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun unfolded_columnMax411AndCentered() {
        show()
        val button = bounds(OnboardingTestTags.BUTTON)
        val window = windowRect()
        assertTrue("button width ${button.width}", button.width <= px(411.dp - 32.dp) + 1f)
        assertNear("column center", window.center.x, button.center.x)
    }

    private companion object {
        const val FRAME_MILLIS = 16L
        const val SETTLE_MILLIS = 1_600L
        const val SWIPE_STEP_MILLIS = 96L
        val TAP_GAPS_MILLIS = listOf(0L, 48L, 96L, 160L, 240L, 400L)
        val DRAG_GAPS_MILLIS = listOf(0L, 48L, 96L)

        // The texts of the design (docs/features/onboarding/design/README.md, section 2), written out on purpose.
        val TITLES = listOf(
            "Draw frame by frame",
            "See the frame before and after",
            "Add sound, share a video",
            "Never lose your work",
        )
        val DESCRIPTIONS = listOf(
            "Sketch each moment, then flip through the frames to see it move.",
            "Onion skin shows your last frames in red and the next ones in blue, so motion stays smooth.",
            "Import your music, record your voice, and export MP4 or GIF in a few taps.",
            "Frameloop saves as you draw and backs up a whole project to one file.",
        )
    }
}
