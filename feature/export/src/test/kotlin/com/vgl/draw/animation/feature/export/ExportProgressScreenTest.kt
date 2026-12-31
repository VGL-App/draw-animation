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
import androidx.compose.ui.semantics.ProgressBarRangeInfo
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
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.model.ExportFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The exporting and error states of the stateless [ExportScreen] (plan T-045, section 4; spec export, KB-4, KB-6,
 * KB-9). A window smaller than the test's is a box of that size at the top left, as in [ExportScreenTest].
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExportProgressScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf<ExportUiState>(exportingState())
    private val window = mutableStateOf<DpSize?>(null)
    private val fontScale = mutableStateOf(1f)
    private val mrecHeight = mutableStateOf(250.dp)
    private val darkTheme = mutableStateOf(false)
    private val fromLesson = mutableStateOf(false)
    private var primary = 0
    private var cancelClicks = 0
    private var tryAgainClicks = 0
    private var closeClicks = 0

    private fun show(state: ExportUiState = exportingState()) {
        uiState.value = state
        composeRule.setContent {
            AppTheme(darkTheme = darkTheme.value) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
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
                                onCancel = { cancelClicks++ },
                                onTryAgain = { tryAgainClicks++ },
                                fromLesson = fromLesson.value,
                                mrec = { FakeMrec(it, mrecHeight.value) },
                                waitMrec = { FakeMrec(it, mrecHeight.value) },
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
            assertTrue("$text, line $it", layout.getLineRight(it) <= node.size.width + 1f)
        }
        assertTrue("$text: height", layout.getLineBottom(layout.lineCount - 1) <= node.size.height + 1f)
    }

    @Test
    fun exporting_showsProgress() {
        show()
        assertTrue(hasText("Exporting"))
        assertTrue(hasText("Making your video…"))
        assertTrue(hasText("Frame 29 of 48"))
        assertTrue(hasText("60% · about 5 s left"))
        val range = node(ExportTestTags.PROGRESS).config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(ProgressBarRangeInfo(29f / 48f, 0f..1f), range)
        // The way out is "Cancel".
        assertFalse(exists(ExportTestTags.CLOSE))
        assertFalse(exists(ExportTestTags.START))
        assertTrue(rect(ExportTestTags.CANCEL).height >= px(48.dp) - 1f)
        composeRule.onNodeWithTag(ExportTestTags.CANCEL).performClick()
        assertEquals(1, cancelClicks)

        set(exportingState(framesDone = 0, secondsLeft = null))
        assertTrue(hasText("Frame 0 of 48"))
        assertTrue("no time yet", hasText("0%"))
    }

    @Test
    fun exporting_textOfEachFormat() {
        show()
        mapOf(
            ExportFormat.MP4 to "Making your video…",
            ExportFormat.GIF to "Making your GIF…",
            ExportFormat.TRANSPARENT_GIF to "Making your GIF…",
            ExportFormat.PNG_SEQUENCE to "Making your images…",
        ).forEach { (format, text) ->
            set(exportingState(base = optionsState(options = defaultOptions().copy(format = format))))
            assertTrue("$format", hasText(text))
        }
    }

    @Test
    fun preview_keepsShape() {
        show()
        val portrait = rect(ExportTestTags.PREVIEW)
        assertEquals(px(284.dp), portrait.height, 2f)
        assertEquals(px(160.dp), portrait.width, 2f)
        // A wide project is as wide as the column.
        set(exportingState(base = optionsState(project = sampleProject(aspectRatio = AspectRatio.LANDSCAPE_16_9))))
        val wide = rect(ExportTestTags.PREVIEW)
        assertEquals(px(363.dp), wide.width, 2f)
        assertEquals(16f / 9f, wide.width / wide.height, 0.02f)
    }

    @Test
    fun ad_neverCloseToCancel() {
        show()
        for (size in listOf(null, DpSize(360.dp, 640.dp), DpSize(640.dp, 360.dp), DpSize(411.dp, 660.dp))) {
            for (scale in listOf(1f, 2f)) {
                fontScale.value = scale
                set(size)
                composeRule.onNodeWithTag(ExportTestTags.CANCEL).performScrollTo()
                composeRule.waitForIdle()
                val gap = rect(FAKE_MREC_FRAME_TAG).top - rect(ExportTestTags.CANCEL).bottom
                val pinnedOver = rect(FAKE_MREC_FRAME_TAG).top - node(ExportTestTags.CANCEL).boundsInRoot.bottom
                assertTrue("$size x$scale: ${gap / px(1.dp)} dp", minOf(gap, pinnedOver) >= px(24.dp) - 1f)
            }
        }
    }

    @Test
    fun adOff_noSpace_adComes_nothingJumps() {
        mrecHeight.value = 0.dp
        show()
        assertEquals(0f, rect(ExportTestTags.WAIT_MREC).height, 0f)
        val cancel = rect(ExportTestTags.CANCEL)
        mrecHeight.value = 250.dp
        composeRule.waitForIdle()
        assertEquals(px(274.dp), rect(ExportTestTags.WAIT_MREC).height, 2f)
        assertEquals(cancel, rect(ExportTestTags.CANCEL))
        // The ad fails to load again: its place stays.
        mrecHeight.value = 0.dp
        composeRule.waitForIdle()
        assertEquals(px(274.dp), rect(ExportTestTags.WAIT_MREC).height, 2f)
    }

    @Test
    fun cancel_visibleWithoutScrolling() {
        show()
        for (size in listOf(DpSize(360.dp, 640.dp), DpSize(640.dp, 360.dp), DpSize(411.dp, 660.dp))) {
            set(size)
            assertWholeInWindow(ExportTestTags.CANCEL, size)
        }
        // Too low even for a small picture: it goes, "Cancel" stays.
        val lowest = DpSize(640.dp, 280.dp)
        set(lowest)
        assertFalse(exists(ExportTestTags.PREVIEW))
        assertWholeInWindow(ExportTestTags.CANCEL, lowest)
    }

    @Test
    fun smallScreen_largeText_everythingReachable() {
        val small = DpSize(360.dp, 640.dp)
        window.value = small
        fontScale.value = 2f
        show()
        listOf("Exporting", "Making your video…", "Frame 29 of 48", "60% · about 5 s left", "Cancel")
            .forEach(::assertTextNotCut)
        composeRule.onNodeWithTag(ExportTestTags.CANCEL).performScrollTo()
        composeRule.waitForIdle()
        assertWholeInWindow(ExportTestTags.CANCEL, small)

        set(ExportUiState.Error(optionsState(), ExportFailure.SizeNotSupported))
        listOf("Export didn't finish", SIZE, "Try again", "Back to editor").forEach(::assertTextNotCut)
        assertWholeInWindow(ExportTestTags.ERROR_RETRY, small)
        assertWholeInWindow(ExportTestTags.ERROR_BACK, small)
        composeRule.onNodeWithText(SIZE).performScrollTo()
    }

    @Test
    fun error_saysWhy() {
        show(ExportUiState.Error(optionsState(), ExportFailure.LowStorage(50)))
        assertTrue(hasText("Export"))
        assertTrue(hasText("Export didn't finish"))
        assertTrue(
            hasText("Your project is safe. The phone is low on storage: free up about 50 MB and try again."),
        )
        set(ExportUiState.Error(optionsState(), ExportFailure.Other))
        assertTrue(
            hasText("Your project is safe. Something went wrong while making the file. Please try again."),
        )
        set(ExportUiState.Error(optionsState(), ExportFailure.SizeNotSupported))
        assertTrue(hasText(SIZE))

        // No ad in this state.
        assertFalse(exists(FAKE_MREC_FRAME_TAG))
        assertFalse(exists(ExportTestTags.START))
        composeRule.onNodeWithTag(ExportTestTags.ERROR_RETRY).performClick()
        assertEquals(1, tryAgainClicks)
        composeRule.onNodeWithTag(ExportTestTags.ERROR_BACK).performClick()
        composeRule.onNodeWithTag(ExportTestTags.CLOSE).performClick()
        assertEquals(2, closeClicks)
        assertTrue(hasClickAction().matches(node(ExportTestTags.ERROR_BACK)))
    }

    /** Opened by a finished lesson, the screen does not go back to the drawing screen (spec export, question 9). */
    @Test
    fun error_fromLesson_back() {
        show(ExportUiState.Error(optionsState(), ExportFailure.Other))
        assertTrue("control", hasText("Back to editor"))
        fromLesson.value = true
        composeRule.waitForIdle()
        assertTrue(hasText("Back"))
        assertTrue(!hasText("Back to editor"))
        composeRule.onNodeWithTag(ExportTestTags.ERROR_BACK).performClick()
        assertEquals(1, closeClicks)
    }

    /** The plain buttons are drawn in the theme's primary color, in both themes. */
    @Test
    fun plainButtons_primaryColor() {
        show(ExportUiState.Error(optionsState(), ExportFailure.Other))
        for (dark in listOf(false, true)) {
            darkTheme.value = dark
            set(ExportUiState.Error(optionsState(), ExportFailure.Other))
            assertTrue("back, dark $dark", drawn(ExportTestTags.ERROR_BACK, primary))
            set(exportingState())
            assertTrue("cancel, dark $dark", drawn(ExportTestTags.CANCEL, primary))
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

    private companion object {
        const val SIZE = "Your project is safe. This phone can't make a 1080p video. " +
            "Go back, choose 720p and try again."
    }
}
