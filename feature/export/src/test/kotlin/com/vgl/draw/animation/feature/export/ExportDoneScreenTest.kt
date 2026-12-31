package com.vgl.draw.animation.feature.export

import android.graphics.Bitmap
import android.graphics.Canvas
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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The saved state of the stateless [ExportScreen] (plan T-046, section 4; spec export, KB-5, KB-9). A window smaller than the test's is a box of that size at the top left, as in [ExportScreenTest].
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExportDoneScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf<ExportUiState>(doneState())
    private val window = mutableStateOf<DpSize?>(null)
    private val fontScale = mutableStateOf(1f)
    private val nativeHeight = mutableStateOf(250.dp)
    private val darkTheme = mutableStateOf(false)
    private val fromLesson = mutableStateOf(false)
    private var primary = 0
    private var onSurface = 0
    private var shareClicks = 0
    private var openClicks = 0
    private var closeClicks = 0

    private fun show(state: ExportUiState = doneState()) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = darkTheme.value) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                onSurface = MaterialTheme.colorScheme.onSurface.toArgb()
                val current = window.value
                val density = LocalDensity.current
                CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale.value)) {
                    key(current) {
                        Box(if (current == null) Modifier.fillMaxSize() else Modifier.size(current)) {
                            ExportScreen(
                                uiState = uiState.value,
                                adRequired = true,
                                snackbarHostState = remember { SnackbarHostState() },
                                onClose = { closeClicks++ },
                                onRetry = {},
                                onFormatClick = {},
                                onResolutionClick = {},
                                onWatermarkChange = {},
                                onExport = {},
                                onShare = { shareClicks++ },
                                onOpenGallery = { openClicks++ },
                                fromLesson = fromLesson.value,
                                doneNative = { FakeNative(it, nativeHeight.value) },
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun set(size: DpSize?) {
        window.value = size
        composeRule.waitForIdle()
    }

    private fun set(state: ExportUiState) {
        uiState.value = state
        composeRule.waitForIdle()
    }

    private fun exists(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String) =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun node(tag: String): SemanticsNode = composeRule.onNodeWithTag(tag).fetchSemanticsNode()

    /** The whole element, also the part scrolled out of sight. */
    private fun rect(tag: String): Rect =
        node(tag).let { Rect(it.positionInRoot, Size(it.size.width.toFloat(), it.size.height.toFloat())) }

    private fun px(dp: Dp): Float = with(composeRule.density) { dp.toPx() }

    private fun assertWholeInWindow(tag: String, window: DpSize) {
        val whole = rect(tag)
        val visible = node(tag).boundsInRoot
        assertEquals("$tag height seen in $window", whole.height, visible.height, 1f)
        assertTrue("$tag in $window: $whole", whole.bottom <= px(window.height) + 1f)
    }

    private fun assertTextNotCut(text: String) {
        val node = composeRule.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
        val layouts = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
        val layout = layouts.single()
        repeat(layout.lineCount) {
            assertFalse("$text, line $it", layout.isLineEllipsized(it))
            // The width of the line, not its right end: the paragraph of a centered text is laid out wider than the node.
            val width = layout.getLineRight(it) - layout.getLineLeft(it)
            assertTrue("$text, line $it", width <= node.size.width + 1f)
        }
        assertTrue("$text: height", layout.getLineBottom(layout.lineCount - 1) <= node.size.height + 1f)
    }

    private val buttons = listOf(ExportTestTags.SHARE, ExportTestTags.OPEN_GALLERY, ExportTestTags.DONE_BACK)

    @Test
    fun texts_andButtons() {
        show()
        assertTrue(hasText("Export"))
        assertTrue(hasText("Saved to Gallery"))
        assertTrue(hasText("Movies/Frameloop/Bouncing ball.mp4 · 2.4 MB"))
        assertTrue(hasText("Share"))
        assertTrue(hasText("Open in Gallery"))
        assertTrue(hasText("Back to editor"))
        assertFalse(exists(ExportTestTags.START))
        buttons.forEach { assertTrue(it, rect(it).height >= px(48.dp) - 1f) }
        val preview = rect(ExportTestTags.PREVIEW)
        assertEquals(px(142.dp), preview.height, 2f)
        assertEquals(px(80.dp), preview.width, 2f)

        composeRule.onNodeWithTag(ExportTestTags.SHARE).performClick()
        assertEquals(listOf(1, 0, 0), listOf(shareClicks, openClicks, closeClicks))
        composeRule.onNodeWithTag(ExportTestTags.OPEN_GALLERY).performClick()
        assertEquals(listOf(1, 1, 0), listOf(shareClicks, openClicks, closeClicks))
        composeRule.onNodeWithTag(ExportTestTags.DONE_BACK).performClick()
        composeRule.onNodeWithTag(ExportTestTags.CLOSE).performClick()
        assertEquals(listOf(1, 1, 2), listOf(shareClicks, openClicks, closeClicks))
    }

    /** Opened by a finished lesson, the screen does not go back to the drawing screen (spec export, question 9). */
    @Test
    fun fromLesson_back() {
        show()
        assertTrue("control", hasText("Back to editor"))
        fromLesson.value = true
        for (size in listOf(null, DpSize(640.dp, 360.dp))) {
            set(size)
            assertTrue("$size", hasText("Back"))
            assertFalse("$size", hasText("Back to editor"))
            val back = composeRule.onNodeWithTag(ExportTestTags.DONE_BACK)
            // Only in a low window is it in the scrolling part; else it is pinned.
            if (size != null) back.performScrollTo()
            back.performClick()
        }
        assertEquals(2, closeClicks)
    }

    @Test
    fun ad_farFromButtons() {
        show()
        for (size in listOf(null, DpSize(360.dp, 640.dp), DpSize(640.dp, 360.dp))) {
            set(size)
            val low = size?.height == 360.dp
            // The end of the scrolling part, then as far down as the ad itself.
            for (target in listOf(if (low) ExportTestTags.DONE_BACK else FAKE_NATIVE_TAG, FAKE_NATIVE_TAG)) {
                composeRule.onNodeWithTag(target).performScrollTo()
                composeRule.waitForIdle()
                val seen = node(FAKE_NATIVE_TAG).boundsInRoot
                val share = rect(ExportTestTags.SHARE).top - seen.bottom
                if (seen.height > 0) assertTrue("$size: share ${share / px(1.dp)} dp", share >= px(24.dp) - 1f)
                val open = rect(ExportTestTags.OPEN_GALLERY).top - rect(FAKE_NATIVE_TAG).bottom
                if (low) assertTrue("$size: open ${open / px(1.dp)} dp", open >= px(24.dp) - 1f)
            }
        }
    }

    @Test
    fun adOff_noSpace() {
        nativeHeight.value = 0.dp
        show()
        assertEquals(0f, rect(ExportTestTags.DONE_NATIVE).height, 0f)
        nativeHeight.value = 250.dp
        composeRule.waitForIdle()
        assertEquals(px(262.dp), rect(ExportTestTags.DONE_NATIVE).height, 2f)
    }

    @Test
    fun share_visibleWithoutScrolling() {
        show()
        for (size in listOf(DpSize(360.dp, 640.dp), DpSize(640.dp, 360.dp))) {
            set(size)
            assertWholeInWindow(ExportTestTags.SHARE, size)
        }
    }

    @Test
    fun smallScreen_largeText_everythingReachable() {
        val path = "Pictures/Frameloop/" + "W".repeat(40)
        fontScale.value = 2f
        show(doneState(saved = savedExport(count = 48, path = path, mimeType = "image/png")))
        for (size in listOf(DpSize(360.dp, 640.dp), DpSize(640.dp, 360.dp))) {
            set(size)
            listOf("Export", "Saved to Gallery", "$path · 2.4 MB", "Share", "Open in Gallery", "Back to editor")
                .forEach(::assertTextNotCut)
            assertWholeInWindow(ExportTestTags.SHARE, size)
            composeRule.onNodeWithText("$path · 2.4 MB").performScrollTo()
            if (size.height == 360.dp) {
                composeRule.onNodeWithTag(ExportTestTags.DONE_BACK).performScrollTo()
                composeRule.waitForIdle()
            }
            assertWholeInWindow(ExportTestTags.DONE_BACK, size)
        }
    }

    @Test
    fun buttons_colorsOfTheme() {
        show()
        for (dark in listOf(false, true)) {
            darkTheme.value = dark
            composeRule.waitForIdle()
            assertTrue("back, dark $dark", drawn(ExportTestTags.DONE_BACK, primary))
            assertTrue("open, dark $dark", drawn(ExportTestTags.OPEN_GALLERY, onSurface))
        }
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
}
