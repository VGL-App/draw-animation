package com.vgl.draw.animation.feature.export

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.model.ExportFormat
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
 * Layout of the stateless [ExportScreen] (plan T-042, section 4; spec export, KB-1, KB-2, KB-9). The project is the
 * design's: 48 frames, 12 fps, 1080 x 1920. Places are read from `positionInRoot` and `size`, which `boundsInRoot`
 * would clip to the scroll area; [visible] is that clipped rectangle, for what the user really sees. A window smaller
 * than the test's is a box of that size at the top left: the screen lays itself out from the space it is given. The
 * ad is [FakeMrec], [mrecHeight] high.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExportScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf<ExportUiState>(optionsState())
    private val adRequired = mutableStateOf(false)
    private val window = mutableStateOf<DpSize?>(null)
    private val darkTheme = mutableStateOf(false)
    private val fontScale = mutableStateOf(1f)
    private val mrecHeight = mutableStateOf(250.dp)

    /** A new value is a new screen: nothing remembered carries over. */
    private val generation = mutableStateOf(0)
    private var onBackground = 0
    private var background = 0

    private var closeClicks = 0
    private var retryClicks = 0
    private var exportClicks = 0
    private val formats = mutableListOf<ExportFormat>()
    private val resolutions = mutableListOf<Resolution>()
    private val watermarks = mutableListOf<Boolean>()

    private fun show(state: ExportUiState = optionsState(), size: DpSize? = null) {
        uiState.value = state
        window.value = size
        composeRule.setContent {
            AppTheme(darkTheme = darkTheme.value) {
                onBackground = MaterialTheme.colorScheme.onBackground.toArgb()
                background = MaterialTheme.colorScheme.background.toArgb()
                val current = window.value
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale.value)) {
                    // A new window is a new screen: nothing remembered (scroll position, held ad space) carries over.
                    key(current, generation.value) {
                        Box(if (current == null) Modifier.fillMaxSize() else Modifier.size(current)) {
                            ExportScreen(
                                uiState = uiState.value,
                                adRequired = adRequired.value,
                                snackbarHostState = remember { SnackbarHostState() },
                                onClose = { closeClicks++ },
                                onRetry = { retryClicks++ },
                                onFormatClick = { formats += it },
                                onResolutionClick = { resolutions += it },
                                onWatermarkChange = { watermarks += it },
                                onExport = { exportClicks++ },
                                mrec = { FakeMrec(it, mrecHeight.value) },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** The whole element, also the part scrolled out of sight. */
    private fun rect(node: SemanticsNode): Rect =
        Rect(node.positionInRoot, Size(node.size.width.toFloat(), node.size.height.toFloat()))

    private fun rect(tag: String): Rect = rect(node(tag))

    /** The part of the element that shows. */
    private fun visible(tag: String): Rect = node(tag).boundsInRoot

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun dp(px: Float): Float = px / px(1.dp)

    private fun describe(rect: Rect): String =
        "(${dp(rect.left)}, ${dp(rect.top)}) ${dp(rect.width)} x ${dp(rect.height)} dp"

    /** [actual] pixels are [expected], within [tolerance]. */
    private fun assertNear(message: String, expected: Dp, actual: Float, tolerance: Dp = 1.dp) {
        assertTrue("$message: expected $expected, was ${dp(actual)} dp", abs(px(expected) - actual) <= px(tolerance))
    }

    private fun assertInside(message: String, inner: Rect, outer: Rect) {
        assertTrue(
            "$message: ${describe(inner)} not inside ${describe(outer)}",
            inner.left >= outer.left - 0.5f &&
                inner.top >= outer.top - 0.5f &&
                inner.right <= outer.right + 0.5f &&
                inner.bottom <= outer.bottom + 0.5f,
        )
    }

    private fun textLayout(node: SemanticsNode): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    private fun formatTags(): List<String> = ExportFormat.entries.map(ExportTestTags::format)

    private fun qualityTags(): List<String> = Resolution.entries.map(ExportTestTags::quality)

    @Test
    fun summary_showsProject() {
        show()
        assertTrue(hasText("Export"))
        assertTrue(hasText("Bouncing ball"))
        assertTrue(hasText("48 frames · 12 fps · 4.0 s"))
        assertTrue(hasText("9:16 · 1080 × 1920"))
        // The first frame of a 9:16 project inside the 96 dp square of the card.
        val preview = rect(ExportTestTags.PREVIEW)
        assertNear("preview width", 54.dp, preview.width)
        assertNear("preview height", 96.dp, preview.height)

        // One frame: the singular.
        uiState.value = optionsState(project = sampleProject(frameCount = 1))
        composeRule.waitForIdle()
        assertTrue(hasText("1 frame · 12 fps · 0.1 s"))
        assertFalse(hasText("48 frames · 12 fps · 4.0 s"))

        // 24 frames held twice last as long as 48 held once.
        uiState.value = optionsState(project = sampleProject(holds = List(24) { 2 }))
        composeRule.waitForIdle()
        assertTrue(hasText("24 frames · 12 fps · 4.0 s"))

        uiState.value = optionsState(
            project = sampleProject(aspectRatio = AspectRatio.LANDSCAPE_16_9, resolution = Resolution.P720),
        )
        composeRule.waitForIdle()
        assertTrue(hasText("16:9 · 1280 × 720"))
        val wide = rect(ExportTestTags.PREVIEW)
        assertNear("wide preview width", 96.dp, wide.width)
        assertNear("wide preview height", 54.dp, wide.height)

        uiState.value = optionsState(project = sampleProject(aspectRatio = AspectRatio.SQUARE_1_1))
        composeRule.waitForIdle()
        assertTrue(hasText("1:1 · 1080 × 1080"))
    }

    @Test
    fun failed_showsRetry_noExportButton() {
        show()
        // Control: the options have the pinned button and no retry.
        assertTrue(exists(ExportTestTags.START))
        assertFalse(exists(ExportTestTags.RETRY))

        uiState.value = ExportUiState.Failed
        composeRule.waitForIdle()
        assertTrue(hasText("Can't open this project."))
        assertFalse(exists(ExportTestTags.START))
        assertFalse(exists(ExportTestTags.CONTENT))
        assertTrue(hasText("Export"))
        composeRule.onNodeWithTag(ExportTestTags.RETRY).assertTextEquals("Try again").performClick()
        assertEquals(1, retryClicks)
        composeRule.onNodeWithTag(ExportTestTags.CLOSE).performClick()
        assertEquals(1, closeClicks)

        // While the project is read: the bar only.
        uiState.value = ExportUiState.Loading
        composeRule.waitForIdle()
        assertTrue(exists(ExportTestTags.CLOSE))
        assertFalse(exists(ExportTestTags.START))
        assertFalse(exists(ExportTestTags.RETRY))
    }

    @Test
    fun button_followsFormat() {
        show()
        val labels = mapOf(
            ExportFormat.MP4 to "Export MP4",
            ExportFormat.GIF to "Export GIF",
            ExportFormat.PNG_SEQUENCE to "Export PNGs",
            ExportFormat.TRANSPARENT_GIF to "Export transparent GIF",
        )
        assertEquals(ExportFormat.entries.toSet(), labels.keys)
        labels.forEach { (format, label) ->
            uiState.value = optionsState(options = defaultOptions().copy(format = format), extrasUnlocked = true)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(ExportTestTags.START).assertTextEquals(label)
            composeRule.onNodeWithTag(ExportTestTags.format(format)).assertIsSelected()
            (ExportFormat.entries - format).forEach {
                composeRule.onNodeWithTag(ExportTestTags.format(it)).assertIsNotSelected()
            }
        }
        composeRule.onNodeWithTag(ExportTestTags.START).performClick()
        assertEquals(1, exportClicks)
        assertTrue(formats.isEmpty())
    }

    @Test
    fun taps_callBack() {
        show()
        ExportFormat.entries.forEach {
            composeRule.onNodeWithTag(ExportTestTags.format(it)).performScrollTo().performClick()
        }
        assertEquals(ExportFormat.entries.toList(), formats)
        composeRule.onNodeWithTag(ExportTestTags.quality(Resolution.P720)).performScrollTo().performClick()
        composeRule.onNodeWithTag(ExportTestTags.quality(Resolution.P1080)).performScrollTo().performClick()
        assertEquals(listOf(Resolution.P720, Resolution.P1080), resolutions)
        composeRule.onNodeWithTag(ExportTestTags.WATERMARK).performScrollTo().assertIsOn().performClick()
        assertEquals(listOf(false), watermarks)
        composeRule.onNodeWithTag(ExportTestTags.CLOSE).performClick()
        assertEquals(1, closeClicks)
        assertEquals(0, exportClicks)
    }

    @Test
    fun project720_hasNo1080() {
        show()
        // Control: a 1080p project has both, with its own resolution chosen.
        composeRule.onNodeWithTag(ExportTestTags.quality(Resolution.P1080)).assertIsSelected()
        composeRule.onNodeWithTag(ExportTestTags.quality(Resolution.P720)).assertIsNotSelected()
        assertTrue(hasText("720p"))
        assertTrue(hasText("1080p"))

        uiState.value = optionsState(project = sampleProject(resolution = Resolution.P720))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ExportTestTags.quality(Resolution.P720)).assertIsSelected()
        assertFalse(exists(ExportTestTags.quality(Resolution.P1080)))
        assertFalse(hasText("1080p"))
    }

    @Test
    fun locked_showsAdMarks() {
        adRequired.value = true
        show()
        composeRule.onAllNodesWithTag(ExportTestTags.AD_BADGE, useUnmergedTree = true).assertCountEquals(2)
        composeRule.onAllNodesWithText("Ad", useUnmergedTree = true).assertCountEquals(2)
        assertTrue(hasText("Turn off by watching one ad"))
        // One mark on each locked format, none on the free ones.
        val badges = composeRule.onAllNodesWithTag(ExportTestTags.AD_BADGE, useUnmergedTree = true)
            .fetchSemanticsNodes().map(::rect)
        listOf(ExportFormat.PNG_SEQUENCE, ExportFormat.TRANSPARENT_GIF).forEachIndexed { index, format ->
            assertInside("badge of $format", badges[index], rect(ExportTestTags.format(format)))
        }

        // Unlocked: no mark, no hint under the watermark.
        uiState.value = optionsState(extrasUnlocked = true)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(ExportTestTags.AD_BADGE, useUnmergedTree = true).assertCountEquals(0)
        assertFalse(hasText("Ad"))
        assertFalse(hasText("Turn off by watching one ad"))
        assertTrue(hasText("Frameloop watermark"))

        // Locked again, but a tap would ask for no ad (the placement is off): no mark either.
        uiState.value = optionsState()
        adRequired.value = false
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag(ExportTestTags.AD_BADGE, useUnmergedTree = true).assertCountEquals(0)
        assertFalse(hasText("Ad"))
        assertFalse(hasText("Turn off by watching one ad"))
    }

    @Test
    fun mrec_centred_gaps() {
        show()
        val frame = rect(FAKE_MREC_FRAME_TAG)
        val screen = rect(ExportTestTags.SCREEN)
        assertNear("ad width", 300.dp, frame.width, 0.5.dp)
        assertNear("ad height", 250.dp, frame.height, 0.5.dp)
        // (411 - 300) / 2, on whole pixels.
        assertNear("ad left", 55.7.dp, frame.left, 0.5.dp)
        assertTrue(
            "ad ${describe(frame)} not centred in ${describe(screen)}",
            abs(frame.left - (screen.right - frame.right)) <= 1.5f,
        )
        // Top bar 64, 4 above the card of 120, then 16.
        assertNear("ad top", 204.dp, frame.top)
        val firstCard = rect(ExportTestTags.format(ExportFormat.MP4))
        assertTrue(
            "first format ${describe(firstCard)} closer than 24 dp to the ad ${describe(frame)}",
            firstCard.top - frame.bottom >= px(24.dp) - 0.5f,
        )
        assertInside("ad in its slot", frame, rect(ExportTestTags.MREC))
    }

    @Test
    fun mrecFails_cardsStay() {
        show()
        val card = ExportTestTags.format(ExportFormat.MP4)
        val cardBefore = rect(card)
        val watermarkBefore = rect(ExportTestTags.WATERMARK)
        // Control: the ad is there, 250 dp high.
        assertNear("ad height before", 250.dp, rect(FAKE_MREC_FRAME_TAG).height, 0.5.dp)

        mrecHeight.value = 0.dp
        composeRule.waitForIdle()
        assertEquals("ad height after", 0f, rect(FAKE_MREC_FRAME_TAG).height)
        assertEquals(cardBefore, rect(card))
        assertEquals(watermarkBefore, rect(ExportTestTags.WATERMARK))

        // The next ad comes into the same place.
        mrecHeight.value = 250.dp
        composeRule.waitForIdle()
        assertEquals(cardBefore, rect(card))
    }

    @Test
    fun mrecNeverShown_noSpace() {
        mrecHeight.value = 0.dp
        show()
        val card = ExportTestTags.format(ExportFormat.MP4)
        val without = rect(card)
        // Right under the card of the project: bar 64, 4, card 120, 16, title 20, 16.
        assertNear("first format without an ad", 240.dp, without.top)

        // A new screen whose ad shows from the start.
        mrecHeight.value = 250.dp
        generation.value++
        composeRule.waitForIdle()
        val with = rect(card)
        assertNear("space of the ad", 266.dp, with.top - without.top, 0.5.dp)
    }

    @Test
    @Config(qualifiers = "en-w700dp-h900dp-xxhdpi")
    fun contentEnds24dpAboveButton() {
        // Window, then the top of the scrolling part and the gap under the button.
        val windows = listOf(
            Triple(DpSize(411.dp, 891.dp), 64.dp, 20.dp),
            Triple(DpSize(360.dp, 640.dp), 64.dp, 20.dp),
            Triple(DpSize(640.dp, 312.dp), 48.dp, 4.dp),
        )
        show(size = windows.first().first)
        windows.forEach { (size, top, bottomGap) ->
            window.value = size
            composeRule.waitForIdle()
            val name = "${size.width} x ${size.height}"
            val content = rect(ExportTestTags.CONTENT)
            val button = rect(ExportTestTags.START)
            assertNear("$name: content top", top, content.top)
            assertNear("$name: gap above the button", 24.dp, button.top - content.bottom, 0.5.dp)
            assertNear("$name: gap under the button", bottomGap, px(size.height) - button.bottom, 0.5.dp)
            assertNear("$name: button height", 52.dp, button.height)
            // Scrolled to the end, the ad is still above that gap.
            composeRule.onNodeWithTag(ExportTestTags.WATERMARK).performScrollTo()
            composeRule.waitForIdle()
            assertTrue(
                "$name: the ad reaches under the content",
                node(FAKE_MREC_FRAME_TAG).boundsInRoot.bottom <= content.bottom + 0.5f,
            )
        }
    }

    @Test
    @Config(qualifiers = "en-w700dp-h900dp-xxhdpi")
    fun everyControl_reachable() {
        val windows = listOf(
            DpSize(360.dp, 640.dp),
            DpSize(640.dp, 360.dp),
            DpSize(640.dp, 312.dp),
            DpSize(673.dp, 841.dp),
        )
        adRequired.value = true
        show(size = windows.first())
        windows.forEach { size ->
            window.value = size
            composeRule.waitForIdle()
            val name = "${size.width} x ${size.height}"
            val all = Rect(0f, 0f, px(size.width), px(size.height))
            val content = rect(ExportTestTags.CONTENT)
            val button = rect(ExportTestTags.START)

            // Inside the scrolling part: scrolled to first, then whole and above the pinned button.
            (formatTags() + qualityTags() + ExportTestTags.WATERMARK).forEach { tag ->
                composeRule.onNodeWithTag(tag).performScrollTo()
                composeRule.waitForIdle()
                assertEquals("$name: $tag shows whole", rect(tag), visible(tag))
                assertInside("$name: $tag", rect(tag), content)
                assertTrue("$name: $tag under the button", rect(tag).bottom <= button.top)
            }
            // Outside it: always there, whole.
            listOf(ExportTestTags.CLOSE, ExportTestTags.START).forEach { tag ->
                assertEquals("$name: $tag shows whole", rect(tag), visible(tag))
                assertInside("$name: $tag", rect(tag), all)
                assertTrue("$name: $tag lower than 48 dp", rect(tag).height >= px(48.dp) - 0.5f)
            }
            assertTrue("$name: bar over the content", rect(ExportTestTags.CLOSE).bottom <= content.top + 0.5f)
            // One column, as wide as the design at most.
            assertTrue("$name: content ${describe(content)} wider than 411 dp", content.width <= px(411.dp) + 0.5f)
            assertTrue(
                "$name: content ${describe(content)} not centred",
                abs(content.left - (all.right - content.right)) <= 1.5f,
            )
        }
    }

    @Test
    fun controls_atLeast48dp() {
        adRequired.value = true
        show()
        formatTags().forEach { tag ->
            val card = rect(tag)
            assertTrue("$tag ${describe(card)} lower than 64 dp", card.height >= px(64.dp) - 0.5f)
            assertNear("$tag width", 379.dp, card.width)
            assertEquals(Role.RadioButton, node(tag).config.getOrNull(SemanticsProperties.Role))
        }
        // 8 dp between the cards.
        formatTags().zipWithNext().forEach { (upper, lower) ->
            assertNear("gap $upper to $lower", 8.dp, rect(lower).top - rect(upper).bottom, 0.5.dp)
        }
        qualityTags().forEach { tag ->
            val chip = rect(tag)
            assertTrue(
                "$tag ${describe(chip)} smaller than 48 dp",
                chip.height >= px(48.dp) - 0.5f && chip.width >= px(48.dp) - 0.5f,
            )
            assertEquals(Role.RadioButton, node(tag).config.getOrNull(SemanticsProperties.Role))
        }
        val watermark = rect(ExportTestTags.WATERMARK)
        assertTrue("watermark ${describe(watermark)} lower than 58 dp", watermark.height >= px(58.dp) - 0.5f)
        assertNear("watermark width", 379.dp, watermark.width)
        assertEquals(Role.Switch, node(ExportTestTags.WATERMARK).config.getOrNull(SemanticsProperties.Role))
        val close = rect(ExportTestTags.CLOSE)
        assertNear("close width", 48.dp, close.width, 0.5.dp)
        assertNear("close height", 48.dp, close.height, 0.5.dp)
        assertEquals(
            "Close",
            node(ExportTestTags.CLOSE).config.getOrNull(SemanticsProperties.ContentDescription)?.single(),
        )
        assertTrue(rect(ExportTestTags.START).height >= px(48.dp))
    }

    @Test
    @Config(qualifiers = "en-w360dp-h640dp-xxhdpi")
    fun largeText_nothingCut() {
        fontScale.value = 2f
        adRequired.value = true
        show(optionsState(options = defaultOptions().copy(format = ExportFormat.TRANSPARENT_GIF)))
        val screen = rect(ExportTestTags.SCREEN)
        val texts = composeRule
            .onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true)
            .fetchSemanticsNodes()
        val shown = texts.map { it.config[SemanticsProperties.Text].joinToString { text -> text.text } }
        // Every text of the screen is there, with the longest button label.
        listOf(
            "Export",
            "Bouncing ball",
            "48 frames · 12 fps · 4.0 s",
            "9:16 · 1080 × 1920",
            "Format",
            "MP4 video",
            "With sound · plays everywhere",
            "GIF",
            "Loops, no sound · good for chats",
            "PNG sequence",
            "One image per frame · for editing apps",
            "Transparent GIF",
            "No background · stickers",
            "Ad",
            "Quality",
            "720p",
            "1080p",
            "Frameloop watermark",
            "Turn off by watching one ad",
            "Export transparent GIF",
        ).forEach { assertTrue("\"$it\" shown, texts: $shown", it in shown) }
        texts.forEachIndexed { index, node ->
            val name = "\"${shown[index]}\""
            val layout = textLayout(node)
            for (line in 0 until layout.lineCount) {
                assertFalse("$name: line $line cut", layout.isLineEllipsized(line))
                assertTrue(
                    "$name: line $line ends at ${layout.getLineRight(line)} of ${node.size.width} px",
                    layout.getLineRight(line) <= node.size.width + 0.5f,
                )
            }
            assertFalse("$name: lines cut off below", layout.didOverflowHeight)
            val place = rect(node)
            assertTrue(
                "$name ${describe(place)} outside the screen",
                place.left >= screen.left - 0.5f && place.right <= screen.right + 0.5f,
            )
        }
        // The pinned button holds its label and stays in the window, 24 dp under the content.
        val button = rect(ExportTestTags.START)
        assertInside("button", button, screen)
        assertEquals(button, visible(ExportTestTags.START))
        assertNear("gap above the button", 24.dp, button.top - rect(ExportTestTags.CONTENT).bottom, 0.5.dp)
    }

    @Test
    fun dark_titleUsesOnBackground() {
        darkTheme.value = true
        show()
        val title = composeRule.onNodeWithText("Export", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("title color", onBackground, textLayout(title).layoutInput.style.color.toArgb())
        val name = composeRule.onNodeWithText("Bouncing ball", useUnmergedTree = true).fetchSemanticsNode()
        assertEquals("name color", onBackground, textLayout(name).layoutInput.style.color.toArgb())
        // The dark theme was really on: the two colors differ, and the text one is the light one.
        assertTrue(android.graphics.Color.red(onBackground) > android.graphics.Color.red(background) + 100)
    }
}
