package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.project.model.FrameId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The drawings in the thumbnails of the timeline, and the frames the strip reports (plan T-059, section 4; spec editor,
 * KB-1): [EditorScreen] with images of the test. 48 frames at 9:16, frame 12 open: 8 thumbnails show at 411 dp.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorTimelineThumbnailsTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf<EditorUiState>(readyState())
    private val images = mutableStateOf<Map<FrameId, Bitmap>>(emptyMap())
    private val reports = mutableListOf<List<FrameId>>()
    private var primary = 0

    private fun show() {
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                primary = MaterialTheme.colorScheme.primary.toArgb()
                EditorScreen(
                    uiState = uiState.value,
                    snackbarHostState = remember { SnackbarHostState() },
                    onBack = {},
                    onRetry = {},
                    onToolClick = {},
                    onFrameClick = {},
                    onStroke = { _, _ -> },
                    onComingSoon = {},
                    thumbnails = remember {
                        TimelineThumbnails(of = { images.value[it] }, onShown = { reports += it })
                    },
                )
            }
        }
        composeRule.waitForIdle()
    }

    private fun image(color: Int): Bitmap =
        Bitmap.createBitmap(144, 256, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun bounds(index: Int): Rect =
        composeRule.onNodeWithTag(EditorTestTags.frame(index)).fetchSemanticsNode().boundsInWindow

    private fun assertColor(message: String, expected: Int, at: Offset) {
        assertEquals(message, Integer.toHexString(expected), Integer.toHexString(colorAt(at)))
    }

    private fun frames(numbers: IntRange): List<FrameId> = numbers.map { sampleFrameId(it) }

    @Test
    fun image_overPaper_underBorder() {
        show()
        val open = bounds(SAMPLE_FRAME_INDEX)
        val border = Offset(open.left + with(composeRule.density) { 1.dp.toPx() }, open.center.y)
        assertColor("control: paper", ProjectBackgroundColors.WHITE, open.center)
        assertColor("control: border", primary, border)

        images.value = mapOf(sampleFrameId(12) to image(Color.RED))
        composeRule.waitForIdle()
        assertColor("the image", Color.RED, open.center)
        assertColor("the border stays over it", primary, border)
        assertColor("a frame without an image", ProjectBackgroundColors.WHITE, bounds(SAMPLE_FRAME_INDEX + 1).center)

        // A new image of the same frame takes its place.
        images.value = mapOf(sampleFrameId(12) to image(Color.BLUE))
        composeRule.waitForIdle()
        assertColor("the new image", Color.BLUE, open.center)
    }

    @Test
    fun shownFrames_reported_andAfterScroll() {
        show()
        assertEquals(listOf(frames(9..16)), reports)
        composeRule.onNodeWithTag(EditorTestTags.FRAMES).performTouchInput { swipeLeft() }
        composeRule.waitForIdle()
        val last = reports.last()
        assertFalse("frame 9 scrolled out", sampleFrameId(9) in last)
        assertTrue("was ${last.size}", last.size in 8..9)
        val first = sampleProject().frames.indexOfFirst { it.id == last.first() } + 1
        assertEquals("in the order of the strip", frames(first until first + last.size), last)
        assertTrue("never an empty strip", reports.none { it.isEmpty() })
        reports.zipWithNext().forEach { (one, next) -> assertFalse("the same twice", one == next) }
    }

    @Test
    fun framesDeleted_reportsNewIds() {
        show()
        val project = sampleProject()
        val left = project.frames.filter { it.id !in frames(13..14) }
        uiState.value = readyState(project = project.copy(frames = left))
        composeRule.waitForIdle()
        assertEquals(frames(9..12) + frames(15..18), reports.last())
        assertTrue("no frame deleted after them", reports.drop(1).none { ids -> ids.any { it in frames(13..14) } })
    }

    /** The tour takes every action away from the screen under it, not the drawings. */
    @Test
    fun tourOpen_keepsImages() {
        uiState.value = readyState().copy(tour = TourStep.DRAW)
        images.value = mapOf(sampleFrameId(12) to image(Color.RED))
        show()
        assertEquals(listOf(frames(9..16)), reports)
        val at = bounds(SAMPLE_FRAME_INDEX).center
        val covered = colorAt(at)
        images.value = emptyMap()
        composeRule.waitForIdle()
        // The tour dims what it covers, so the color is not the image's own: red over paper still differs in blue.
        assertTrue("image ${Integer.toHexString(covered)}", Color.red(covered) > Color.blue(covered) + 40)
        val paper = colorAt(at)
        assertTrue("paper ${Integer.toHexString(paper)}", Color.red(paper) <= Color.blue(paper) + 10)
    }

    private fun colorAt(at: Offset): Int {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap.getPixel(at.x.toInt(), at.y.toInt())
    }
}
