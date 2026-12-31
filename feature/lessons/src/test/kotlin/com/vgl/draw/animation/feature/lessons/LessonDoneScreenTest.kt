package com.vgl.draw.animation.feature.lessons

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.ads.AdFormat
import com.vgl.draw.animation.core.ads.AdPlacement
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

/** The first lesson as on the design: 12 frames at 12 per second, then "Squash and stretch". */
internal fun doneState(edit: (LessonDoneUiState.Ready) -> LessonDoneUiState.Ready = { it }): LessonDoneUiState.Ready =
    edit(
        LessonDoneUiState.Ready(
            number = 1,
            name = "Bouncing ball",
            animation = AnimationUi(
                preview = null,
                frameCount = 12,
                seconds = 1.0,
                aspectRatio = 9f / 16f,
                background = Color.White,
            ),
            next = "Squash and stretch",
            allDone = false,
            canExport = true,
            notSaved = false,
        ),
    )

/** The last lesson as on the design, every lesson done. */
internal fun lastState(): LessonDoneUiState.Ready = doneState {
    it.copy(
        number = 18,
        name = "Fireworks",
        animation = it.animation!!.copy(frameCount = 36, seconds = 3.0),
        next = null,
        allDone = true,
    )
}

/**
 * The stateless [LessonDoneScreen] (plan T-053, section 4; spec lessons, KB-5, KB-6, KB-9). A window smaller than the
 * test's is a box of that size at the top left.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w673dp-h891dp-xxhdpi")
class LessonDoneScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf<LessonDoneUiState>(doneState())
    private val window = mutableStateOf(PHONE)
    private val fontScale = mutableStateOf(1f)
    private val adHeight = mutableStateOf(250.dp)
    private val darkTheme = mutableStateOf(false)
    private var onSurface = 0
    private var onPrimary = 0
    private var inversePrimary = 0
    private val clicks = mutableListOf<String>()

    private fun show(state: LessonDoneUiState = doneState(), size: DpSize = PHONE) {
        uiState.value = state
        window.value = size
        composeRule.setContent {
            AppTheme(darkTheme = darkTheme.value) {
                onSurface = MaterialTheme.colorScheme.onSurface.toArgb()
                onPrimary = MaterialTheme.colorScheme.onPrimary.toArgb()
                inversePrimary = MaterialTheme.colorScheme.inversePrimary.toArgb()
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale.value)) {
                    key(window.value) {
                        Box(Modifier.size(window.value)) {
                            LessonDoneScreen(
                                uiState = uiState.value,
                                onClose = { clicks += "close" },
                                onNext = { clicks += "next" },
                                onExport = { clicks += "export" },
                                onSaveRetry = { clicks += "save" },
                                doneNative = { FakeNative(it, adHeight.value) },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun set(state: LessonDoneUiState) {
        uiState.value = state
        composeRule.waitForIdle()
    }

    private fun exists(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String) =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    /** The whole element in dp, also the part scrolled out of sight. */
    private fun rect(tag: String): Rect = node(tag).let {
        val density = composeRule.density.density
        Rect(it.positionInRoot / density, Size(it.size.width / density, it.size.height / density))
    }

    /** The part of the element in sight, in dp. */
    private fun seen(tag: String): Rect = node(tag).boundsInRoot.let {
        val density = composeRule.density.density
        Rect(it.left / density, it.top / density, it.right / density, it.bottom / density)
    }

    private fun assertWholeInWindow(tag: String) {
        val whole = rect(tag)
        assertEquals("$tag height seen", whole.height, seen(tag).height, 0.5f)
        assertTrue("$tag in ${window.value}: $whole", whole.bottom <= window.value.height.value + 0.5f)
        assertTrue("$tag in ${window.value}: $whole", whole.right <= window.value.width.value + 0.5f)
    }

    private fun assertTextNotCut(text: String) {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.single()
        repeat(layout.lineCount) {
            assertFalse("$text, line $it", layout.isLineEllipsized(it))
            val width = layout.getLineRight(it) - layout.getLineLeft(it)
            assertTrue("$text, line $it", width <= node.size.width + 1f)
        }
        assertTrue("$text: height", layout.getLineBottom(layout.lineCount - 1) <= node.size.height + 1f)
    }

    /** True when some pixel of the element has [color]: the inside of a letter. */
    private fun drawn(tag: String, color: Int): Boolean {
        val bounds = node(tag).boundsInWindow
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        composeRule.runOnUiThread { view.draw(Canvas(bitmap)) }
        for (y in bounds.top.toInt() until bounds.bottom.toInt()) {
            for (x in bounds.left.toInt() until bounds.right.toInt()) if (bitmap.getPixel(x, y) == color) return true
        }
        return false
    }

    private fun scrollToAd() {
        composeRule.onNodeWithTag(FAKE_NATIVE_TAG).performScrollTo()
        composeRule.waitForIdle()
    }

    @Test
    fun texts_matchDesign() {
        show()
        assertTrue(hasText("Lesson 1 · Bouncing ball"))
        assertTrue(hasText("Lesson complete!"))
        assertTrue(hasText("12 frames · 1.0 s · Next: Squash and stretch"))
        assertTrue(hasText("Next lesson"))
        assertTrue(hasText("Export my animation"))
        assertFalse(exists(LessonDoneTestTags.NOT_SAVED))

        set(lastState())
        assertTrue(hasText("Lesson 18 · Fireworks"))
        assertTrue(hasText("36 frames · 3.0 s · You finished every lesson"))
        set(lastState().copy(allDone = false))
        assertTrue(hasText("36 frames · 3.0 s"))
        // Every lesson done, but not the last one: the next lesson is named.
        set(doneState { it.copy(allDone = true) })
        assertTrue(hasText("12 frames · 1.0 s · Next: Squash and stretch"))

        set(doneState { it.copy(animation = it.animation!!.copy(frameCount = 1, seconds = 0.125)) })
        assertTrue(hasText("1 frame · 0.1 s · Next: Squash and stretch"))
        // Without a list: the name of the project, as it is.
        set(doneState { it.copy(number = null, name = "Lesson 1 · Bouncing") })
        assertTrue(hasText("Lesson 1 · Bouncing"))
    }

    @Test
    fun buttons_callBack() {
        show()
        for (tag in listOf(LessonDoneTestTags.CLOSE, LessonDoneTestTags.NEXT, LessonDoneTestTags.EXPORT)) {
            assertTrue("$tag height", rect(tag).height >= 47.5f)
            composeRule.onNodeWithTag(tag).performClick()
        }
        assertEquals(listOf("close", "next", "export"), clicks)
    }

    @Test
    fun loading_onlyClose() {
        show(LessonDoneUiState.Loading)
        composeRule.onNodeWithTag(LessonDoneTestTags.CLOSE).assertIsDisplayed()
        val close = rect(LessonDoneTestTags.CLOSE)
        assertFalse(exists(LessonDoneTestTags.NEXT))
        assertFalse(exists(LessonDoneTestTags.EXPORT))
        assertFalse(hasText("Lesson complete!"))
        set(doneState())
        assertEquals("the close button stays", close, rect(LessonDoneTestTags.CLOSE))
    }

    @Test
    fun noTitle_closeStays() {
        show(doneState { it.copy(number = null, name = null) })
        composeRule.onNodeWithTag(LessonDoneTestTags.CLOSE).assertIsDisplayed()
        assertFalse(exists(LessonDoneTestTags.TITLE))
        assertTrue(hasText("Lesson complete!"))
        set(doneState())
        assertTrue("control", exists(LessonDoneTestTags.TITLE))
    }

    @Test
    fun noAnimation_noPictureNoSummary() {
        show(doneState { it.copy(animation = null, canExport = false) })
        assertFalse(exists(LessonDoneTestTags.PREVIEW))
        assertFalse(exists(LessonDoneTestTags.SUMMARY))
        assertFalse(exists(LessonDoneTestTags.EXPORT))
        assertTrue(hasText("Lesson complete!"))
        composeRule.onNodeWithTag(LessonDoneTestTags.NEXT).assertIsDisplayed()
    }

    @Test
    fun notSaved_showsRetry_buttonsStay() {
        show(size = SMALL)
        val next = rect(LessonDoneTestTags.NEXT)
        val export = rect(LessonDoneTestTags.EXPORT)
        for (dark in listOf(false, true)) {
            darkTheme.value = dark
            set(doneState { it.copy(notSaved = true) })
            assertTrue(hasText("Your progress wasn't saved"))
            assertWholeInWindow(LessonDoneTestTags.NOT_SAVED)
            assertEquals(next, rect(LessonDoneTestTags.NEXT))
            assertEquals(export, rect(LessonDoneTestTags.EXPORT))
            assertTrue("color, dark $dark", drawn(LessonDoneTestTags.SAVE_RETRY, inversePrimary))
        }
        // At the top of the scrolling part, and with the ad as far up as it goes.
        for (scroll in listOf(false, true)) {
            if (scroll) scrollToAd()
            val ad = seen(FAKE_NATIVE_TAG)
            if (scroll) assertTrue("control: the ad is in sight", ad.height > 100f)
            if (ad.height > 0f) {
                val toNotice = rect(LessonDoneTestTags.NOT_SAVED).top - ad.bottom
                assertTrue("ad to the message $toNotice dp", toNotice >= 23.5f)
                assertTrue("ad to the buttons", next.top - ad.bottom >= 23.5f)
            }
        }
        assertTrue(rect(LessonDoneTestTags.NOT_SAVED).bottom <= next.top)
        composeRule.onNodeWithTag(LessonDoneTestTags.SAVE_RETRY).performClick()
        assertEquals(listOf("save"), clicks)
        set(doneState())
        assertFalse(exists(LessonDoneTestTags.NOT_SAVED))
    }

    @Test
    fun exportOff_noButton() {
        show(doneState { it.copy(canExport = false) })
        assertFalse(exists(LessonDoneTestTags.EXPORT))
        composeRule.onNodeWithTag(LessonDoneTestTags.NEXT).assertIsDisplayed()
        // The last lesson: no button at all, and no empty space for them.
        set(lastState().copy(canExport = false))
        assertFalse(exists(LessonDoneTestTags.NEXT))
        assertFalse(exists(LessonDoneTestTags.EXPORT))
        assertEquals(PHONE.height.value, rect(LessonDoneTestTags.CONTENT).bottom, 0.5f)
        set(doneState())
        assertTrue("control", exists(LessonDoneTestTags.EXPORT))
    }

    @Test
    fun lastLesson_exportIsPrimary() {
        show(lastState())
        assertFalse(exists(LessonDoneTestTags.NEXT))
        assertTrue(drawn(LessonDoneTestTags.EXPORT, onPrimary))
        val last = rect(LessonDoneTestTags.EXPORT)
        // Control: under "Next lesson" it is the second button, in the same place.
        set(doneState())
        assertTrue(drawn(LessonDoneTestTags.EXPORT, onSurface))
        assertEquals(last, rect(LessonDoneTestTags.EXPORT))
    }

    @Test
    fun ad_keepsGapToButtons() {
        show(size = SMALL)
        for (scale in listOf(1f, 2f)) {
            fontScale.value = scale
            composeRule.waitForIdle()
            scrollToAd()
            val ad = seen(FAKE_NATIVE_TAG)
            assertTrue("control: the ad is in sight", ad.height > 100f)
            val gap = rect(LessonDoneTestTags.NEXT).top - ad.bottom
            assertTrue("font $scale: $gap dp", gap >= 23.5f)
        }
    }

    @Test
    fun adOff_noSpace() {
        adHeight.value = 0.dp
        show()
        assertEquals(0f, rect(LessonDoneTestTags.AD).height, 0f)
        assertEquals(rect(LessonDoneTestTags.SUMMARY).bottom, rect(LessonDoneTestTags.AD).bottom, 0.5f)
        adHeight.value = 250.dp
        composeRule.waitForIdle()
        assertEquals("the gap comes with the ad", 262f, rect(LessonDoneTestTags.AD).height, 0.5f)
        assertEquals(12f, rect(FAKE_NATIVE_TAG).top - rect(LessonDoneTestTags.SUMMARY).bottom, 0.5f)
    }

    @Test
    fun ad_comesAndGoes_buttonsStay() {
        adHeight.value = 0.dp
        show(size = SMALL)
        val next = rect(LessonDoneTestTags.NEXT)
        val export = rect(LessonDoneTestTags.EXPORT)
        for (height in listOf(250.dp, 0.dp)) {
            adHeight.value = height
            composeRule.waitForIdle()
            assertEquals("ad $height", next, rect(LessonDoneTestTags.NEXT))
            assertEquals("ad $height", export, rect(LessonDoneTestTags.EXPORT))
            assertEquals("the space is kept", 262f, rect(LessonDoneTestTags.AD).height, 0.5f)
        }
    }

    @Test
    fun placements_matchSpec() {
        assertEquals(listOf(AdPlacement.LESSON_DONE_NATIVE), LessonDoneInContentAds)
        assertEquals(AdPlacement.LESSON_DONE_NATIVE, LESSON_DONE_AD)
        assertEquals(AdFormat.NATIVE_MEDIUM, LESSON_DONE_AD.format)
        assertEquals(AdPlacement.LESSON_NEXT_INTER, LESSON_NEXT_AD)
        assertEquals(AdFormat.INTERSTITIAL, LESSON_NEXT_AD.format)
    }

    @Test
    fun small_buttonsVisible_contentScrolls() {
        show(size = SMALL)
        for (scale in listOf(1f, 2f)) {
            fontScale.value = scale
            composeRule.waitForIdle()
            assertWholeInWindow(LessonDoneTestTags.NEXT)
            assertWholeInWindow(LessonDoneTestTags.EXPORT)
            listOf(
                "Lesson complete!",
                "12 frames · 1.0 s · Next: Squash and stretch",
                "Next lesson",
                "Export my animation",
            ).forEach(::assertTextNotCut)
            composeRule.onNodeWithTag(LessonDoneTestTags.SUMMARY).performScrollTo()
            composeRule.waitForIdle()
            assertWholeInWindow(LessonDoneTestTags.SUMMARY)
            assertTrue(rect(LessonDoneTestTags.SUMMARY).bottom <= rect(LessonDoneTestTags.NEXT).top)
        }
    }

    @Test
    fun low_buttonsShareRow() {
        show(size = LOW)
        val next = rect(LessonDoneTestTags.NEXT)
        val export = rect(LessonDoneTestTags.EXPORT)
        assertEquals(next.center.y, export.center.y, 0.5f)
        assertTrue("side by side: $next, $export", next.right <= export.left)
        assertWholeInWindow(LessonDoneTestTags.NEXT)
        assertWholeInWindow(LessonDoneTestTags.EXPORT)
        listOf("Next lesson", "Export my animation").forEach(::assertTextNotCut)
        val content = rect(LessonDoneTestTags.CONTENT).height
        assertTrue("the scrolling part is $content dp high", content >= 119.5f)
        // Control: one under the other on a phone held upright.
        window.value = SMALL
        composeRule.waitForIdle()
        assertTrue(rect(LessonDoneTestTags.NEXT).bottom <= rect(LessonDoneTestTags.EXPORT).top)
    }

    @Test
    fun low_labelsBreakBetweenWords() = assertLowLabels("Next lesson", "Export my animation")

    @Test
    @Config(qualifiers = "vi-w673dp-h891dp-xxhdpi")
    fun low_labelsBreakBetweenWords_vi() = assertLowLabels("Bài tiếp theo", "Xuất hoạt hình của tôi")

    /** On the shared row, at every text size: whole labels, each new line at a space, never inside a word. */
    private fun assertLowLabels(vararg labels: String) {
        show(size = LOW)
        val broken = mutableListOf<String>()
        for (scale in listOf(1f, 1.3f, 2f)) {
            fontScale.value = scale
            composeRule.waitForIdle()
            val next = rect(LessonDoneTestTags.NEXT)
            val export = rect(LessonDoneTestTags.EXPORT)
            assertTrue("font $scale, side by side: $next, $export", next.right <= export.left)
            assertEquals("font $scale", next.center.y, export.center.y, 0.5f)
            assertWholeInWindow(LessonDoneTestTags.NEXT)
            assertWholeInWindow(LessonDoneTestTags.EXPORT)
            for (label in labels) {
                assertTextNotCut(label)
                val lines = linesOf(label)
                val room = "room ${maxTextWidth(label)} dp"
                if (lines.dropLast(1).any { !it.endsWith(' ') }) broken += "font $scale, $room: $lines"
            }
        }
        assertEquals("labels broken inside a word", emptyList<String>(), broken)
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
            .config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        return layouts.single()
    }

    /** The text line by line, each with the space it ends at. */
    private fun linesOf(text: String): List<String> = layoutOf(text).let { layout ->
        List(layout.lineCount) { text.substring(layout.getLineStart(it), layout.getLineEnd(it)) }
    }

    /** The widest a line of the text can be, in dp. */
    private fun maxTextWidth(text: String): Float =
        layoutOf(text).layoutInput.constraints.maxWidth / composeRule.density.density

    @Test
    fun unfolded_contentAtMost411() {
        show(size = DpSize(673.dp, 841.dp))
        val content = rect(LessonDoneTestTags.CONTENT)
        assertEquals(411f, content.width, 0.5f)
        assertEquals("centred", 673f / 2, content.center.x, 0.5f)
        val next = rect(LessonDoneTestTags.NEXT)
        assertEquals(379f, next.width, 0.5f)
        assertEquals(673f / 2, next.center.x, 0.5f)
    }

    @Test
    fun preview_keepsAspect() {
        show()
        assertPreview(100f, 178f)
        window.value = SMALL
        // 16:9 at its full height, square, then a shape too wide for the phone.
        for ((ratio, width, height) in listOf(
            Triple(16f / 9f, 316.4f, 178f),
            Triple(1f, 178f, 178f),
            Triple(4f, 328f, 82f),
        )) {
            set(doneState { it.copy(animation = it.animation!!.copy(aspectRatio = ratio)) })
            assertPreview(width, height)
        }
    }

    private fun assertPreview(width: Float, height: Float) {
        val preview = rect(LessonDoneTestTags.PREVIEW)
        assertTrue("$preview, expected $width x $height", abs(preview.width - width) <= 1f)
        assertTrue("$preview, expected $width x $height", abs(preview.height - height) <= 1f)
    }

    @Test
    fun buttonColors() {
        show()
        for (dark in listOf(false, true)) {
            darkTheme.value = dark
            set(doneState())
            assertTrue("second button, dark $dark", drawn(LessonDoneTestTags.EXPORT, onSurface))
            assertTrue("next, dark $dark", drawn(LessonDoneTestTags.NEXT, onPrimary))
            set(lastState())
            assertTrue("main button, dark $dark", drawn(LessonDoneTestTags.EXPORT, onPrimary))
        }
    }

    private companion object {
        val PHONE = DpSize(411.dp, 891.dp)
        val SMALL = DpSize(360.dp, 640.dp)

        /** A phone on its side, under its status bar. */
        val LOW = DpSize(640.dp, 336.dp)
    }
}
