package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The tour over the drawing screen (plan T-038, section 4; spec editor, KB-17). 3 px a dp. */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorTourScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState())
    private var nexts = 0
    private var skips = 0
    private var under = 0
    private var exports = 0
    private var ringColor = 0

    private fun show(step: TourStep? = TourStep.DRAW, fontScale: Float = 1f, exportEnabled: Boolean = true) {
        uiState.value = readyState(exportEnabled = exportEnabled).copy(tour = step)
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale)) {
                AppTheme(darkTheme = false) {
                    ringColor = MaterialTheme.colorScheme.primary.toArgb()
                    Box(Modifier.fillMaxSize()) {
                        EditorScreen(
                            uiState = uiState.value,
                            snackbarHostState = remember { SnackbarHostState() },
                            onBack = {},
                            onRetry = {},
                            onToolClick = { under++ },
                            onFrameClick = { under++ },
                            onStroke = { _, _ -> under++ },
                            onComingSoon = {},
                            onExport = { exports++ },
                            onToolAgain = { under++ },
                            sheetActions = EditorSheetActions(
                                onSheetOpen = { under++ },
                                onTourNext = { nexts++ },
                                onTourSkip = { skips++ },
                            ),
                            timelineActions = EditorTimelineActions(onPlay = { under++ }, onAddFrame = { under++ }),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun step(step: TourStep?) {
        uiState.value = uiState.value.copy(tour = step)
        composeRule.waitForIdle()
    }

    private fun bounds(tag: String): Rect = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInWindow

    private fun window(): Bitmap {
        composeRule.waitForIdle()
        val view = composeRule.activity.window.decorView
        return Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888).also { view.draw(Canvas(it)) }
    }

    private val targets = mapOf(
        TourStep.DRAW to EditorTestTags.TOOLBAR,
        TourStep.COLOR to EditorTestTags.OPTIONS,
        TourStep.LAYERS to EditorTestTags.LAYERS,
        TourStep.FRAMES to EditorTestTags.FRAMES,
        TourStep.ONION to EditorTestTags.ONION,
        TourStep.PLAY to EditorTestTags.PLAY,
        TourStep.SPEED to EditorTestTags.FPS,
        TourStep.MORE to EditorTestTags.MORE,
        TourStep.EXPORT to EditorTestTags.EXPORT,
    )

    @Test
    fun firstStep_countTitleText_nextAndSkipReport() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.TOUR_COUNT, useUnmergedTree = true).assertTextEquals("1 / 9")
        composeRule.onNodeWithText("Draw on the canvas", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText(
            "Pick a brush on the left, then draw with one finger. Two fingers move and zoom.",
            useUnmergedTree = true,
        ).assertExists()
        composeRule.onNodeWithText("Next", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.TOUR_NEXT).performClick()
        assertEquals(1 to 0, nexts to skips)
        composeRule.onNodeWithTag(EditorTestTags.TOUR_SKIP).performClick()
        assertEquals(1 to 1, nexts to skips)
        step(TourStep.EXPORT)
        composeRule.onNodeWithTag(EditorTestTags.TOUR_COUNT, useUnmergedTree = true).assertTextEquals("9 / 9")
        composeRule.onNodeWithText("Done", useUnmergedTree = true).assertExists()
    }

    /** design/context/EditorScreen_tour_light.md: the card 260 x 194 dp, 12 dp right of the toolbar, 10 dp lower. */
    @Test
    fun firstStep_cardAtTheDesignsPlace() {
        show()
        val card = bounds(EditorTestTags.TOUR_CARD)
        val toolbar = bounds(EditorTestTags.TOOLBAR)
        assertEquals("width", 260f, card.width / 3, 1f)
        assertEquals("height", 194f, card.height / 3, 2f)
        assertEquals("left", 12f, (card.left - toolbar.right) / 3, 1f)
        assertEquals("top", 10f, (card.top - toolbar.top) / 3, 1f)
    }

    /** Dark under the top bar only, but for what the step points at; read from the window drawn. */
    @Test
    fun scrim_notOnTheTopBar_norOnTheTarget() {
        show(step = null)
        val before = window()
        val back = bounds(EditorTestTags.BACK)
        val eraser = bounds(EditorTestTags.tool(EditorTool.ERASER))
        val timeline = bounds(EditorTestTags.TIMELINE)
        val spots = mapOf(
            "top bar" to Offset(back.left + 6f, back.top + 6f),
            "toolbar" to Offset(eraser.left + 9f, eraser.top + 9f),
            "timeline" to Offset(timeline.right - 9f, timeline.bottom - 9f),
        )
        step(TourStep.DRAW)
        val during = window()
        fun light(image: Bitmap, name: String) =
            spots.getValue(name).let { Color.red(image.getPixel(it.x.toInt(), it.y.toInt())) }
        assertEquals(light(before, "top bar"), light(during, "top bar"))
        assertEquals(light(before, "toolbar"), light(during, "toolbar"))
        assertEquals("55 % dark", light(before, "timeline") * 0.45f, light(during, "timeline").toFloat(), 2f)
    }

    /** Each step rings its own part, 3 dp outside it, and leaves it as bright as before; read from the window drawn. */
    @Test
    fun everyStep_ringsItsOwnPart_andLeavesItLight() {
        show(step = null)
        val before = window()
        targets.forEach { (step, tag) ->
            step(step)
            val during = window()
            val target = bounds(tag)
            val x = target.center.x.toInt()
            assertEquals("$step: ring", ringColor, during.getPixel(x, (target.top - 9).toInt()))
            val inside = (target.top + 6).toInt()
            assertTrue("$step: control, not black", Color.red(before.getPixel(x, inside)) > 60)
            assertEquals("$step: light", before.getPixel(x, inside), during.getPixel(x, inside))
        }
    }

    /** Frame by frame: the card goes from its place to the next one, and is nowhere else in between. */
    @Test
    fun nextStep_cardGoesStraightToItsPlace() {
        show()
        val places = targets.keys.associateWith {
            step(it)
            bounds(EditorTestTags.TOUR_CARD)
        }
        step(null)
        composeRule.mainClock.autoAdvance = false
        var last: Rect? = null
        targets.keys.forEach { step ->
            uiState.value = uiState.value.copy(tour = step)
            repeat(FRAMES_WATCHED) {
                composeRule.mainClock.advanceTimeByFrame()
                val card = composeRule.onAllNodesWithTag(EditorTestTags.TOUR_CARD).fetchSemanticsNodes()
                    .singleOrNull()?.boundsInWindow
                assertTrue("$step, frame $it: $card", card == last || card == places.getValue(step))
            }
            last = places.getValue(step)
            assertEquals("$step", last, bounds(EditorTestTags.TOUR_CARD))
        }
    }

    private fun assertEveryStep() {
        targets.forEach { (step, tag) ->
            step(step)
            val area = bounds(EditorTestTags.TOUR)
            val card = bounds(EditorTestTags.TOUR_CARD)
            val target = bounds(tag)
            assertTrue("$step: target shows $target", target.width > 0 && target.height > 0)
            assertTrue("$step: card $card inside $area", card == card.intersect(area))
            assertTrue("$step: card $card off the target $target", !card.overlaps(target))
            listOf(EditorTestTags.TOUR_NEXT, EditorTestTags.TOUR_SKIP).forEach {
                val button = bounds(it)
                assertTrue(
                    "$step: $it $button in the card $card",
                    button.bottom <= card.bottom && button.height >= 143f,
                )
            }
        }
    }

    @Test
    fun everyStep_cardInside_offTheTarget() {
        show()
        assertEveryStep()
    }

    /** The low screen: "more" is scrolled into view, the card leaves it free. */
    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun everyStep_small() {
        show()
        assertEveryStep()
    }

    @Test
    @Config(qualifiers = "en-w673dp-h841dp-xxhdpi")
    fun everyStep_unfolded() {
        show()
        assertEveryStep()
    }

    /** A phone on its side: the card moves up beside what it points at. */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun everyStep_landscape() {
        show()
        assertEveryStep()
    }

    @Test
    @Config(qualifiers = "en-w891dp-h411dp-land-xxhdpi")
    fun everyStep_landscapeLarge() {
        show()
        assertEveryStep()
    }

    /** A phone on its side with a large font: the text scrolls, both buttons show. */
    @Test
    @Config(qualifiers = "en-w640dp-h360dp-land-xxhdpi")
    fun landscape_largeFont_buttonsShow() {
        show(fontScale = 1.5f)
        TourStep.entries.forEach { step ->
            step(step)
            val area = bounds(EditorTestTags.TOUR)
            listOf(EditorTestTags.TOUR_NEXT, EditorTestTags.TOUR_SKIP).forEach {
                val button = bounds(it)
                assertTrue("$step: $it $button in $area", button.bottom <= area.bottom && button.height >= 143f)
            }
        }
    }

    @Test
    fun touches_underTheTour_doNothing_topBarWorks() {
        show(step = null)
        val spots = listOf(
            EditorTestTags.tool(EditorTool.ERASER),
            EditorTestTags.PLAY,
            EditorTestTags.ADD_FRAME,
            EditorTestTags.LAYERS,
        ).map { bounds(it).center }
        fun tapAll() = spots.forEach { at ->
            composeRule.onNodeWithTag(EditorTestTags.SCREEN).performTouchInput { click(at) }
            composeRule.waitForIdle()
        }
        tapAll()
        assertEquals("control: without the tour each does its work", 4, under)
        // The last step: its card is not over these four.
        step(TourStep.EXPORT)
        tapAll()
        assertEquals(4, under)
        assertEquals(0 to 0, nexts to skips)
        composeRule.onNodeWithTag(EditorTestTags.EXPORT).performClick()
        assertEquals(1, exports)
    }

    /** A screen reader or a keyboard reaches what is under the tour, past the layer that takes the touches. */
    @Test
    fun actionsWithoutATouch_underTheTour_doNothing() {
        show(step = null)
        val tags = listOf(
            EditorTestTags.tool(EditorTool.BRUSH),
            EditorTestTags.tool(EditorTool.ERASER),
            EditorTestTags.MORE,
            EditorTestTags.LAYERS,
            EditorTestTags.ONION,
            EditorTestTags.FPS,
            EditorTestTags.PLAY,
            EditorTestTags.ADD_FRAME,
            EditorTestTags.frame(SAMPLE_FRAME_INDEX),
        )
        fun all() = tags.forEach { composeRule.onNodeWithTag(it).performSemanticsAction(SemanticsActions.OnClick) }
        all()
        assertEquals("control", tags.size, under)
        step(TourStep.DRAW)
        all()
        assertEquals(tags.size, under)
    }

    /** "Export" is hidden by its flag: the step still shows, its card in the middle. */
    @Test
    fun exportHidden_lastStepInTheMiddle() {
        show(step = TourStep.EXPORT, exportEnabled = false)
        assertTrue(composeRule.onAllNodesWithTag(EditorTestTags.EXPORT).fetchSemanticsNodes().isEmpty())
        val area = bounds(EditorTestTags.TOUR)
        val card = bounds(EditorTestTags.TOUR_CARD)
        assertEquals(area.center.x, card.center.x, 2f)
        assertEquals(area.center.y, card.center.y, 2f)
    }

    @Test
    fun place_beside_over_under_middle() {
        val area = IntSize(400, 700)
        val card = IntSize(260, 200)
        fun place(target: Rect?) = coachMarkPlace(target, area, card, gap = 12f, drop = 10f, margin = 8f)
        assertEquals("right", IntOffset(70, 76), place(Rect(6f, 66f, 58f, 458f)))
        assertEquals("left", IntOffset(80, 116), place(Rect(352f, 106f, 400f, 300f)))
        assertEquals("over", IntOffset(70, 388), place(Rect(180f, 600f, 220f, 640f)))
        assertEquals("over, held inside", IntOffset(8, 388), place(Rect(0f, 600f, 40f, 640f)))
        val low = coachMarkPlace(Rect(300f, 150f, 348f, 198f), IntSize(400, 232), card, 12f, 10f, 8f)
        assertEquals("fits neither way: beside, moved up", IntOffset(28, 24), low)
        assertEquals("under the top bar", IntOffset(132, 8), place(Rect(300f, -52f, 396f, -4f)))
        assertEquals("middle", IntOffset(70, 250), place(null))
        assertNull(TourStep.EXPORT.next)
    }

    private companion object {
        const val FRAMES_WATCHED = 6
    }
}
