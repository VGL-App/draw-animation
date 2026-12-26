package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.LayerCell
import com.vgl.draw.animation.feature.editor.drawing.withCameraKey
import java.io.IOException
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The drawing screen while the animation plays (plan T-035, section 4; spec editor, KB-10): [EditorScreen] without
 * state for what shows, [EditorRoute] over a real [EditorViewModel] for play, stop and Back. The state of the design
 * `playing`: frame 24 of 48 plays, frame 12 is open for drawing.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorPlaybackScreenTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val uiState = mutableStateOf(readyState())
    private var contentSet = false
    private var comingSoonCalls = 0
    private var playCalls = 0
    private var loopCalls = 0
    private var strokes = 0

    private fun image(argb: Int): Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888).apply { eraseColor(argb) }

    private fun playing(loop: Boolean = true, image: Bitmap? = image(RED)): EditorUiState.Ready =
        readyState().copy(playback = PlaybackUi(frameIndex = 23, image = image, loop = loop))

    private fun show(state: EditorUiState.Ready) {
        uiState.value = state
        if (contentSet) {
            composeRule.waitForIdle()
            return
        }
        contentSet = true
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                Box(Modifier.fillMaxSize()) {
                    EditorScreen(
                        uiState = uiState.value,
                        snackbarHostState = remember { SnackbarHostState() },
                        onBack = {},
                        onRetry = {},
                        onToolClick = {},
                        onFrameClick = {},
                        onStroke = { _, _ -> strokes++ },
                        onComingSoon = { comingSoonCalls++ },
                        proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = false, start = {}) },
                        timelineActions = EditorTimelineActions(
                            onPlay = { playCalls++ },
                            onLoopToggle = { loopCalls++ },
                        ),
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun textOf(tag: String): String = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
        .fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty()

    /** The color of the window at the middle of the canvas, read from the window drawn into a bitmap. */
    private fun canvasCenterColor(): Int {
        val bounds = composeRule.onNodeWithTag(EditorTestTags.CANVAS).fetchSemanticsNode().boundsInWindow
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        return bitmap.getPixel(bounds.center.x.toInt(), bounds.center.y.toInt())
    }

    private fun assertNear(message: String, expected: Int, actual: Int) {
        val close = abs(Color.red(expected) - Color.red(actual)) <= 2 &&
            abs(Color.green(expected) - Color.green(actual)) <= 2 &&
            abs(Color.blue(expected) - Color.blue(actual)) <= 2
        assertTrue("$message: expected #${Integer.toHexString(expected)}, was #${Integer.toHexString(actual)}", close)
    }

    @Test
    fun playing_designTexts_andTheBarsHide() {
        show(playing())
        assertEquals("Playing · 12 fps", textOf(EditorTestTags.STATUS))
        assertTrue(exists(EditorTestTags.LOOP))
        assertTrue(hasText("Loop"))
        assertTrue("the counter follows the frame playing", hasText("24 / 48"))
        composeRule.onNodeWithTag(EditorTestTags.PLAY).assertContentDescriptionEquals("Stop")
        // The onion chip gives its place to "Loop"; the toolbar and the options column hide (KB-10).
        assertFalse(exists(EditorTestTags.ONION))
        assertFalse(exists(EditorTestTags.TOOLBAR))
        assertFalse(exists(EditorTestTags.OPTIONS))
        // The frame playing is the one the strip marks, and the strip scrolled to it: frame 12, open for drawing, is
        // out of the strip.
        composeRule.onNodeWithTag(EditorTestTags.frame(23)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.frame(22)).assertIsNotSelected()
        assertFalse(exists(EditorTestTags.frame(11)))
        // The rest of the timeline and of the top bar stays, as the design.
        listOf(EditorTestTags.FPS, EditorTestTags.DUPLICATE, EditorTestTags.UNDO, EditorTestTags.EXPORT).forEach {
            assertTrue("$it stays", exists(it))
        }
    }

    @Test
    fun notPlaying_playButton_noLoopChip() {
        show(readyState())
        composeRule.onNodeWithTag(EditorTestTags.PLAY).assertContentDescriptionEquals("Play")
        assertFalse(exists(EditorTestTags.LOOP))
        assertTrue(exists(EditorTestTags.ONION))
        assertTrue(exists(EditorTestTags.TOOLBAR))
        assertTrue(exists(EditorTestTags.OPTIONS))
        assertEquals("Frame 12 / 48 · saved", textOf(EditorTestTags.STATUS))
    }

    @Test
    fun playButton_callsOnPlay_inBothStates() {
        show(readyState())
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        show(playing())
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        assertEquals(2, playCalls)
        assertEquals(0, comingSoonCalls)
    }

    @Test
    fun loopChip_callsLoopToggle_offLooksPlain() {
        show(playing(loop = true))
        composeRule.onNodeWithTag(EditorTestTags.LOOP).performClick()
        composeRule.waitForIdle()
        assertEquals(1, loopCalls)
        show(playing(loop = false))
        assertTrue(exists(EditorTestTags.LOOP))
        composeRule.onNodeWithTag(EditorTestTags.LOOP).assertIsOff()
        show(playing(loop = true))
        composeRule.onNodeWithTag(EditorTestTags.LOOP).assertIsOn()
    }

    @Test
    fun canvas_drawsTheFramePlaying() {
        show(playing(image = image(RED)))
        assertNear("frame playing", RED, canvasCenterColor())
        // Control: the open frame (white paper) once it stops.
        show(readyState())
        assertNear("open frame", Color.WHITE, canvasCenterColor())
    }

    /**
     * Until the first frame playing is drawn, the canvas keeps the open frame through its camera: the scene does not
     * jump back to the origin for a moment (FB-20261225-01). The camera moves a red band of the frame, left of the
     * middle, onto the middle of the canvas.
     */
    @Test
    fun canvas_playStarts_keepsTheCameraOfTheOpenFrame() {
        val sample = sampleProject()
        val id = sample.frames[SAMPLE_FRAME_INDEX].id
        val project = sample.copy(
            camera = CameraSettings(enabled = true),
            frames = withCameraKey(sample.frames, id, CameraKey(0.25f, 0f, 1f, 0f)),
        )
        val stopped = readyState(project = project, tool = EditorTool.CAMERA, frame = frameWithRedBand(project))
        fun starting(state: EditorUiState.Ready, image: Bitmap? = null) =
            state.copy(playback = PlaybackUi(frameIndex = SAMPLE_FRAME_INDEX, image = image, loop = true))

        show(stopped)
        assertNear("before play", RED, canvasCenterColor())
        show(starting(stopped))
        assertNear("play pressed, no frame yet", RED, canvasCenterColor())
        // The frame playing comes with its camera drawn in: not moved a second time.
        show(starting(stopped, blueInTheMiddle()))
        assertNear("first frame playing", BLUE, canvasCenterColor())
        // Control: with the brush the scene is at the origin, before and after play is pressed.
        val brush = stopped.copy(tool = EditorTool.BRUSH)
        show(brush)
        assertNear("brush, before play", Color.WHITE, canvasCenterColor())
        show(starting(brush))
        assertNear("brush, play pressed", Color.WHITE, canvasCenterColor())
    }

    /** A frame playing, blue only around its middle: moved by a camera, the middle of the canvas would be white. */
    private fun blueInTheMiddle(): Bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.WHITE)
        Canvas(this).drawRect(40f, 0f, 60f, 100f, Paint().apply { color = BLUE })
    }

    private fun frameWithRedBand(project: Project): FrameContent {
        val size = canvasSize(project.aspectRatio, project.resolution)
        val band = Bitmap.createBitmap(size.width, size.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply { color = RED }
        Canvas(band).drawRect(size.width * 0.1f, 0f, size.width * 0.4f, size.height.toFloat(), paint)
        return FrameContent(
            frameId = project.frames[SAMPLE_FRAME_INDEX].id,
            width = size.width,
            height = size.height,
            background = FrameBackground.Solid(ProjectBackgroundColors.WHITE),
            layers = project.layers.mapIndexed { index, layer ->
                LayerCell(layer.id, visible = true, bitmap = band.takeIf { index == 0 })
            },
        )
    }

    @Test
    fun canvas_whilePlaying_drawsNothing() {
        val frame = sampleFrameContent(frameIndex = SAMPLE_FRAME_INDEX)
        show(playing().copy(frame = frame))
        swipeOnCanvas()
        assertEquals(0, strokes)

        // Control: stopped, the same finger draws.
        show(readyState(frame = frame))
        swipeOnCanvas()
        assertEquals(1, strokes)
    }

    private fun swipeOnCanvas() {
        composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput {
            swipe(center, center + Offset(200f, 200f), durationMillis = 300)
        }
        composeRule.waitForIdle()
    }

    private fun showRoute(
        repository: FakeEditorRepository = FakeEditorRepository(),
        player: FakeSoundPlayer = FakeSoundPlayer(),
        beside: @Composable () -> Unit = {},
    ): Pair<EditorViewModel, () -> Int> {
        var backs = 0
        val viewModel = EditorViewModel(
            SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value)),
            repository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            RecordingAppLogger(),
            FakeSoundSource(),
            FakeVoiceRecorder(),
            player,
        )
        composeRule.setContent {
            AppTheme(darkTheme = false) {
                beside()
                EditorRoute(
                    onBack = { backs++ },
                    onDisabled = {},
                    onExport = {},
                    viewModel = viewModel,
                    proBrushUnlock = { _, _ -> ProBrushUnlock(adRequired = false, start = {}) },
                )
            }
        }
        composeRule.waitForIdle()
        return viewModel to { backs }
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready = uiState.value as EditorUiState.Ready

    @Test
    fun route_playThenStop() {
        val (viewModel, _) = showRoute()
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        assertNotNull(viewModel.ready().playback)
        assertEquals("Playing · 12 fps", textOf(EditorTestTags.STATUS))

        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        assertNull(viewModel.ready().playback)
        assertEquals("Frame 1 / 48 · saved", textOf(EditorTestTags.STATUS))
        assertTrue(exists(EditorTestTags.TOOLBAR))
    }

    @Test
    fun route_backWhilePlaying_stopsAndStays() {
        val (viewModel, backs) = showRoute()
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        Espresso.pressBack()
        composeRule.waitForIdle()
        assertNull(viewModel.ready().playback)
        assertEquals(0, backs())
    }

    @Test
    fun route_appToBackground_stopsPlayback() {
        val player = FakeSoundPlayer()
        val (viewModel, _) = showRoute(player = player)
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.waitForIdle()
        assertNull(viewModel.ready().playback)
        assertEquals("release", player.events.last())
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertNull("it does not start again by itself", viewModel.ready().playback)
    }

    /** ON_PAUSE comes at once, ON_STOP only after the animation to the home screen (plan T-068). */
    @Test
    fun route_paused_stopsPlaybackAtOnce() {
        val player = FakeSoundPlayer()
        val (viewModel, _) = showRoute(player = player)
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        composeRule.waitForIdle()
        assertNull(viewModel.ready().playback)
        assertEquals(listOf("stopAll", "release"), player.events.takeLast(2))
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertNull("it does not start again by itself", viewModel.ready().playback)
    }

    @Test
    fun route_keepsTheScreenOn_onlyWhilePlaying() {
        var view: View? = null
        showRoute { view = LocalView.current }
        assertEquals("not playing", false, view?.keepScreenOn)
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        assertEquals("playing", true, view?.keepScreenOn)
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.waitForIdle()
        assertEquals("stopped", false, view?.keepScreenOn)
    }

    /** The example of a lesson is watched without a touch too (plan T-071). */
    @Test
    fun route_keepsTheScreenOn_whileTheExampleOfALessonPlays() {
        val repository = FakeEditorRepository(sampleLessonProject()).apply {
            attempt.value = sampleAttempt(step = 2)
            demoGate = CompletableDeferred()
        }
        var view: View? = null
        val (viewModel, _) = showRoute(repository) { view = LocalView.current }
        assertEquals("not playing", false, view?.keepScreenOn)
        composeRule.runOnIdle { viewModel.onLessonDemo() }
        composeRule.waitForIdle()
        assertEquals("the example runs", true, viewModel.ready().lesson?.demoRunning)
        assertEquals("playing", true, view?.keepScreenOn)
        composeRule.runOnIdle { viewModel.onLessonDemo() }
        composeRule.waitForIdle()
        assertEquals("stopped", false, view?.keepScreenOn)
    }

    @Test
    fun route_playbackFails_saysSo() {
        val repository = FakeEditorRepository().apply { playbackFails = IOException("unreadable") }
        showRoute(repository)
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(EditorTestTags.PLAY).performClick()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue(hasText("Couldn't play the animation."))
    }

    private companion object {
        const val RED = 0xFFE53935.toInt()
        const val BLUE = 0xFF1E88E5.toInt()
        const val SNACKBAR_WAIT_MILLIS = 500L
    }
}
