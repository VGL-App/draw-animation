package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.data.ReferenceFailure
import com.vgl.draw.animation.feature.editor.data.ReferenceImport
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.BrushKind
import com.vgl.draw.animation.feature.editor.drawing.ShapeKind
import com.vgl.draw.animation.feature.editor.drawing.TextFont
import com.vgl.draw.animation.feature.editor.navigation.EditorDestination
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * [EditorRoute] with a real [EditorViewModel] over a repository in memory, inside a [NavHost] with the real
 * [EditorDestination]: the view model reads the project id from the saved state navigation fills, so a wrong key
 * opens nothing here. The activity is a [ComponentActivity], so it can be built again as on a rotation. NATIVE graphics:
 * strokes are drawn into real bitmaps.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditorRouteTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private var backCalls = 0
    private var disabledCalls = 0
    private val exported = mutableListOf<ProjectId>()
    private val lessonsDone = mutableListOf<Pair<String, ProjectId>>()

    /** How many writes the repository had seen each time `onBack` was called. */
    private val savesAtBack = mutableListOf<Int>()

    /** How many writes the repository had seen each time `onExport` was called. */
    private val savesAtExport = mutableListOf<Int>()
    private lateinit var navController: NavHostController

    /** The [ProBrushUnlock] of the test, when it has one; the real one otherwise (no ads controller here). */
    private var proFake: ProBrushUnlock? = null
    private var proStarts = 0
    private var proGrant: ((Boolean) -> Unit)? = null

    /** The [LayerUnlock] of the test, when it has one; the real one otherwise (plan T-028). */
    private var layerFake: LayerUnlock? = null
    private var layerStarts = 0
    private var layerGrant: ((Boolean) -> Unit)? = null

    /** The photo picker of the test (plan T-036): how often it opened, and where its answer goes. */
    private var referencePicks = 0
    private var referencePicked: ((String?) -> Unit)? = null

    @Composable
    private fun Content() {
        AppTheme(darkTheme = false) {
            val controller = rememberNavController()
            navController = controller
            NavHost(
                navController = controller,
                startDestination = EditorDestination(SAMPLE_PROJECT_ID.value),
            ) {
                composable<EditorDestination> {
                    val viewModel = viewModel {
                        EditorViewModel(
                            createSavedStateHandle(),
                            repository,
                            flags,
                            analytics,
                            logger,
                            FakeSoundSource(),
                            FakeVoiceRecorder(),
                            FakeSoundPlayer(),
                        )
                    }
                    EditorRoute(
                        onBack = {
                            backCalls++
                            savesAtBack += repository.saves.size
                        },
                        onDisabled = { disabledCalls++ },
                        onExport = {
                            exported += it
                            savesAtExport += repository.saves.size
                        },
                        onLessonDone = { lessonId, projectId -> lessonsDone += lessonId to projectId },
                        viewModel = viewModel,
                        proBrushUnlock = { unlocked, onGranted ->
                            proGrant = onGranted
                            proFake ?: rememberProBrushUnlock(unlocked, onGranted)
                        },
                        layerUnlock = { unlocked, onGranted ->
                            layerGrant = onGranted
                            layerFake ?: rememberLayerUnlock(unlocked, onGranted)
                        },
                        referencePicker = { onPicked, _ ->
                            referencePicked = onPicked
                            val pick: () -> Unit = { referencePicks++ }
                            pick
                        },
                    )
                }
                // Somewhere the shell goes without Back, for navigatedAwayWithoutBack_savesStroke.
                composable<ElsewhereDestination> {}
            }
        }
    }

    /**
     * The one content lambda of the test, set at start and after the recreation, as the app sets one content in
     * `onCreate`: the keys of saved state follow where the content lambda is written.
     */
    private val content: @Composable () -> Unit = { Content() }

    private fun show() {
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
    }

    private fun exists(tag: String): Boolean = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun hasText(text: String): Boolean =
        composeRule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Where point ([x], [y]) of the 1080 x 1920 canvas is in the window, through the zoom of the canvas. */
    private fun onScreen(x: Float, y: Float): Offset {
        val canvas = composeRule.onNodeWithTag(EditorTestTags.CANVAS).fetchSemanticsNode().layoutInfo.coordinates
        return canvas.localToWindow(Offset(x * canvas.size.width / 1080f, y * canvas.size.height / 1920f))
    }

    /** One finger goes down at [from] and to [to], both places in the window; it stays down. */
    private fun dragTo(from: Offset, to: Offset) {
        touch { down(from - it) }
        touch { moveTo(to - it) }
    }

    /** How many times larger than laid out the canvas shows. */
    private fun canvasScale(): Float {
        val width = composeRule.onNodeWithTag(EditorTestTags.CANVAS).fetchSemanticsNode().size.width
        return (onScreen(1080f, 960f).x - onScreen(0f, 960f).x) / width
    }

    /** Fingers on the work area; [origin] is its top left corner in the window, to turn window places into its own. */
    private fun touch(block: TouchInjectionScope.(origin: Offset) -> Unit) {
        val area = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA)
        val origin = area.fetchSemanticsNode().positionInWindow
        area.performTouchInput { block(origin) }
        composeRule.waitForIdle()
    }

    /** The color of the window at [at], read from the window drawn into a bitmap. */
    private fun assertColor(message: String, expected: Int, at: Offset) {
        val view = composeRule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val actual = bitmap.getPixel(at.x.toInt(), at.y.toInt())
        val close = abs(Color.red(expected) - Color.red(actual)) <= 2 &&
            abs(Color.green(expected) - Color.green(actual)) <= 2 &&
            abs(Color.blue(expected) - Color.blue(actual)) <= 2
        assertTrue(
            "$message: expected #${Integer.toHexString(expected)} at $at, was #${Integer.toHexString(actual)}",
            close,
        )
    }

    /** The message shows a short time after [action]; the clock is stopped so it does not hide by itself. */
    private fun assertMessageAfter(text: String, action: () -> Unit) {
        composeRule.mainClock.autoAdvance = false
        assertTrue("no message before", !hasText(text))
        action()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue("message \"$text\" shown", hasText(text))
    }

    @Test
    fun recreate_keepsFrameAndTool() {
        show()
        // The project of the destination opened: its name and first frame show.
        composeRule.onNodeWithText("Bouncing ball", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Frame 1 / 48 · saved", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.frame(0)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).assertIsSelected()

        composeRule.onNodeWithTag(EditorTestTags.frame(1)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.FILL)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.FILL)).assertIsSelected()

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Frame 2 / 48 · saved", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.frame(0)).assertIsNotSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.FILL)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).assertIsNotSelected()
        // One opening, counted once.
        assertEquals(1, analytics.events.count { it.name == "project_open" })
        assertEquals(0, disabledCalls)
    }

    @Test
    fun recreate_keepsStrokeAndViewport_dropsUnfinished() {
        show()
        assertEquals(1f, canvasScale(), 0.01f)

        // A stroke through the middle of the canvas, finished.
        dragTo(onScreen(340f, 960f), onScreen(740f, 960f))
        touch { up() }
        assertColor("first stroke", INK, onScreen(540f, 960f))

        // Two fingers beside the center of the work area go twice as far apart.
        val area = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).fetchSemanticsNode()
        val center = Offset(area.size.width / 2f, area.size.height / 2f)
        touch {
            down(0, center - Offset(100f, 0f))
            down(1, center + Offset(100f, 0f))
        }
        touch {
            updatePointerTo(0, center - Offset(200f, 0f))
            updatePointerTo(1, center + Offset(200f, 0f))
            move()
        }
        touch {
            up(0)
            up(1)
        }
        assertEquals(2f, canvasScale(), 0.01f)
        assertColor("first stroke, zoomed", INK, onScreen(540f, 960f))

        // A second stroke, the finger still down when the device is rotated.
        dragTo(onScreen(440f, 800f), onScreen(640f, 800f))
        assertColor("second stroke under the finger", INK, onScreen(540f, 800f))

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        assertEquals(2f, canvasScale(), 0.01f)
        assertColor("first stroke after the rotation", INK, onScreen(540f, 960f))
        assertColor("unfinished stroke after the rotation", WHITE, onScreen(540f, 800f))

        // Another frame: the same view of the canvas, none of the strokes.
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).assertIsSelected()
        assertEquals(2f, canvasScale(), 0.01f)
        assertColor("second frame", WHITE, onScreen(540f, 960f))
    }

    @Test
    fun comingSoon_showsMessage() {
        // "Replay tour" works now (plan T-038): an eleventh layer is what still says so.
        repository.project = sampleLayersProject(extraLayers = 6, extraLayersUnlocked = true)
        show()
        composeRule.onNodeWithTag(EditorTestTags.LAYERS).performClick()
        composeRule.waitForIdle()
        assertMessageAfter("Coming soon") {
            composeRule.onNodeWithTag(EditorTestTags.LAYER_ADD).performClick()
        }
    }

    /** The whole way on the real view model (plan T-038): first opening, a rotation, Back, "Replay tour". */
    @Test
    fun tour_firstOpen_recreate_back_thenReplay() {
        repository.tourSeen = false
        show()
        composeRule.onNodeWithTag(EditorTestTags.TOUR_NEXT).performClick()
        composeRule.waitForIdle()
        assertTrue(hasText("2 / 9"))
        composeRule.activityRule.scenario.recreate()
        show()
        assertTrue("the same step after a rotation", hasText("2 / 9"))
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
        assertTrue("closed", !exists(EditorTestTags.TOUR))
        assertEquals("the screen stays", 0, backCalls)
        assertEquals(1, repository.tourMarks)
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.REPLAY_TOUR).performClick()
        composeRule.waitForIdle()
        assertTrue("from step 1", hasText("1 / 9"))
        assertTrue("the menu closed", !exists(EditorTestTags.MORE_MENU))
    }

    /** The whole way on the real view model (plan T-036): the menu, the picker, the sheet, "Remove reference". */
    @Test
    fun import_picked_opensSheet_remove_closesIt() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.IMPORT).performClick()
        composeRule.waitForIdle()
        assertEquals(1, referencePicks)
        composeRule.runOnIdle { checkNotNull(referencePicked)("content://t/1") }
        composeRule.waitForIdle()
        assertTrue("the sheet opened", exists(EditorTestTags.REFERENCE_REMOVE))
        assertTrue("40 %", hasText("40%"))
        composeRule.onNodeWithTag(EditorTestTags.REFERENCE_REMOVE).performClick()
        composeRule.waitForIdle()
        assertTrue("no sheet", !exists(EditorTestTags.SHEET))
        assertEquals(1, repository.removals)
    }

    @Test
    fun importFails_showsMessage() {
        repository.importResult = ReferenceImport.Failed(ReferenceFailure.NOT_USABLE)
        show()
        assertMessageAfter("This photo or video can't be used.") {
            checkNotNull(referencePicked)("content://t/1")
        }
    }

    @Test
    fun frameFailed_showsMessage() {
        repository.failFrames = setOf(1)
        show()
        assertMessageAfter("Couldn't show this frame.") {
            composeRule.onNodeWithTag(EditorTestTags.frame(1)).performClick()
        }
    }

    @Test
    fun back_callsOnBack() {
        show()
        assertEquals(0, backCalls)
        composeRule.onNodeWithTag(EditorTestTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
    }

    @Test
    fun export_opensThisProject() {
        show()
        assertTrue(exported.isEmpty())
        composeRule.onNodeWithTag(EditorTestTags.EXPORT).performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(SAMPLE_PROJECT_ID), exported)
        assertEquals(0, backCalls)
        // The button no longer says "Coming soon".
        assertTrue(!hasText("Coming soon"))
    }

    @Test
    fun disabled_callsOnDisabledOnce() {
        flags[FeatureFlag.EDITOR] = false
        show()
        assertEquals(1, disabledCalls)
        assertEquals(0, repository.opens)
        assertTrue(!exists(EditorTestTags.CANVAS))

        // Another flag changes and the screen draws again: no second call.
        flags[FeatureFlag.EXPORT] = false
        composeRule.waitForIdle()
        flags[FeatureFlag.EXPORT] = true
        composeRule.waitForIdle()
        assertEquals(1, disabledCalls)
        assertEquals(0, backCalls)
    }

    /** A finished stroke through the middle of the canvas; (540, 960) of the canvas is on it. */
    private fun drawStroke() {
        dragTo(onScreen(340f, 960f), onScreen(740f, 960f))
        touch { up() }
        assertColor("the stroke", INK, onScreen(540f, 960f))
    }

    /**
     * From the canvas to the strip (plan T-059): a stroke, then the time a frame has to rest, and its thumbnail shows
     * a new image. That time runs on the main looper, not on the clock of Compose. A rotation keeps the images.
     */
    @Test
    fun stroke_changesTheThumbnail() {
        fun drawsOfFirst() = repository.thumbnailDraws.count { it.frameId == sampleFrameId(1) }
        fun middle() = composeRule.onNodeWithTag(EditorTestTags.frame(0)).fetchSemanticsNode().boundsInWindow.center
        show()
        composeRule.waitUntil(WAIT_MILLIS) { drawsOfFirst() == 1 }
        composeRule.waitForIdle()
        val first = repository.thumbnailDraws.indexOfFirst { it.frameId == sampleFrameId(1) }
        assertColor("the first image", FakeEditorRepository.thumbnailColor(first), middle())

        drawStroke()
        ShadowLooper.idleMainLooper(301, TimeUnit.MILLISECONDS)
        composeRule.waitUntil(WAIT_MILLIS) { drawsOfFirst() == 2 }
        composeRule.waitForIdle()
        val second = repository.thumbnailDraws.indexOfLast { it.frameId == sampleFrameId(1) }
        assertColor("the new image", FakeEditorRepository.thumbnailColor(second), middle())

        composeRule.activityRule.scenario.recreate()
        show()
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        composeRule.waitForIdle()
        assertColor("after a rotation", FakeEditorRepository.thumbnailColor(second), middle())
        assertEquals("not drawn again", 2, drawsOfFirst())
        assertEquals(1, repository.thumbnailOpens)
    }

    /** The activity goes to the background (stopped) or comes back (resumed). */
    private fun moveTo(state: Lifecycle.State) {
        composeRule.activityRule.scenario.moveToState(state)
    }

    @Test
    fun background_savesStroke() {
        show()
        drawStroke()
        // Not saved yet: the status line lost its "saved".
        assertTrue(hasText("Frame 1 / 48"))
        assertTrue(repository.saves.isEmpty())

        moveTo(Lifecycle.State.CREATED)
        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.thumbnailUpdates)

        moveTo(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals(1, repository.saves.size)
        assertTrue(hasText("Frame 1 / 48 · saved"))
        assertColor("the stroke after coming back", INK, onScreen(540f, 960f))
    }

    @Test
    fun backgroundTwice_noStroke_savesOnce() {
        show()
        drawStroke()
        moveTo(Lifecycle.State.CREATED)
        // Control: the stroke is written when the app goes to the background.
        assertEquals(1, repository.saves.size)
        moveTo(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()

        // To the background and back again with no new stroke: nothing more is written.
        moveTo(Lifecycle.State.CREATED)
        moveTo(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals(1, repository.saves.size)
        assertEquals(1, repository.thumbnailUpdates)
        assertEquals(0, backCalls)
    }

    @Test
    fun systemBack_savesThenCallsOnBack() {
        show()
        drawStroke()
        assertTrue(repository.saves.isEmpty())

        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()

        assertEquals(1, backCalls)
        // The write was done when the screen was left.
        assertEquals(listOf(1), savesAtBack)
        assertEquals(1, repository.thumbnailUpdates)
    }

    @Test
    fun topBarBack_savesThenCallsOnBack() {
        show()
        drawStroke()
        assertTrue(repository.saves.isEmpty())

        composeRule.onNodeWithTag(EditorTestTags.BACK).performClick()
        composeRule.waitForIdle()

        assertEquals(1, backCalls)
        assertEquals(listOf(1), savesAtBack)
        assertEquals(1, repository.thumbnailUpdates)
    }

    @Test
    fun navigatedAwayWithoutBack_savesStroke() {
        show()
        drawStroke()
        assertTrue(repository.saves.isEmpty())

        // The shell goes elsewhere and takes the drawing screen off the back stack.
        composeRule.runOnUiThread {
            navController.navigate(ElsewhereDestination) { popUpTo<EditorDestination> { inclusive = true } }
        }
        composeRule.waitForIdle()

        assertTrue(!exists(EditorTestTags.CANVAS))
        assertEquals(1, repository.saves.size)
        assertEquals(0, backCalls)
    }

    /**
     * While the drawing screen is shown the window resizes for the keyboard, so the "Text" sheet can sit above it on
     * Android 8 to 10 too (plan T-025); the mode the window had comes back once the screen is gone, so no other
     * screen changes.
     */
    @Test
    fun softInput_resizeWhileShown_restoredWhenLeft() {
        val window = composeRule.activity.window
        val panned = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_PAN or
            WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN
        composeRule.runOnUiThread { window.setSoftInputMode(panned) }
        show()
        val mask = WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
        val resize = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
        assertEquals("resize while shown", resize, window.attributes.softInputMode and mask)
        assertEquals(
            "the state part is kept",
            WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN,
            window.attributes.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_STATE,
        )
        // Another screen over the drawing screen, which stays on the back stack (the way to Export): the mode before.
        composeRule.runOnUiThread { navController.navigate(ElsewhereDestination) }
        composeRule.waitForIdle()
        assertEquals("over the drawing screen, the mode before", panned, window.attributes.softInputMode)
        composeRule.runOnUiThread { navController.popBackStack() }
        composeRule.waitForIdle()
        assertEquals("back on the drawing screen, resize again", resize, window.attributes.softInputMode and mask)
        composeRule.runOnUiThread {
            navController.navigate(ElsewhereDestination) { popUpTo<EditorDestination> { inclusive = true } }
        }
        composeRule.waitForIdle()
        assertEquals("the mode before comes back", panned, window.attributes.softInputMode)
    }

    @Test
    fun export_savesThenOpensExport() {
        show()
        drawStroke()
        assertTrue(repository.saves.isEmpty())

        composeRule.onNodeWithTag(EditorTestTags.EXPORT).performClick()
        composeRule.waitForIdle()

        assertEquals(listOf(SAMPLE_PROJECT_ID), exported)
        // The Export screen reads the saved project: the write was done before it opened.
        assertEquals(listOf(1), savesAtExport)
        assertEquals(0, backCalls)
    }

    @Test
    fun saveFails_staysWithMessageAndStroke_secondBackLeaves() {
        repository.outcomes += SaveOutcome.NO_SPACE
        show()
        drawStroke()

        assertMessageAfter("Couldn't save. Press back again to leave without saving.") {
            composeRule.onNodeWithTag(EditorTestTags.BACK).performClick()
        }
        assertEquals(0, backCalls)
        assertEquals(1, repository.saves.size)
        assertTrue(hasText("Frame 1 / 48 · unsaved"))
        assertColor("the stroke after the failed write", INK, onScreen(540f, 960f))

        // The second Back leaves, without another try.
        composeRule.mainClock.autoAdvance = true
        composeRule.onNodeWithTag(EditorTestTags.BACK).performClick()
        composeRule.waitForIdle()
        assertEquals(1, backCalls)
        assertEquals(1, repository.saves.size)
    }

    @Test
    fun undoRedo_onCanvas() {
        show()
        // Nothing drawn since the project was opened: nothing to undo or redo.
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.REDO).assertIsNotEnabled()

        drawStroke()
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsEnabled()
        composeRule.onNodeWithTag(EditorTestTags.REDO).assertIsNotEnabled()

        composeRule.onNodeWithTag(EditorTestTags.UNDO).performClick()
        composeRule.waitForIdle()
        assertColor("after undo", WHITE, onScreen(540f, 960f))
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.REDO).assertIsEnabled()

        composeRule.onNodeWithTag(EditorTestTags.REDO).performClick()
        composeRule.waitForIdle()
        assertColor("after redo", INK, onScreen(540f, 960f))
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsEnabled()
        composeRule.onNodeWithTag(EditorTestTags.REDO).assertIsNotEnabled()
    }

    @Test
    fun recreate_keepsHistory() {
        show()
        drawStroke()

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        // The history lives as long as the view model: the stroke drawn before the rotation can be taken back.
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsEnabled()
        composeRule.onNodeWithTag(EditorTestTags.UNDO).performClick()
        composeRule.waitForIdle()
        assertColor("after undo", WHITE, onScreen(540f, 960f))
    }

    private fun pressBack() {
        composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        composeRule.waitForIdle()
    }

    /** The brush is chosen when the screen opens: a tap on it opens its sheet. */
    private fun openBrushSheet() {
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).performClick()
        composeRule.waitForIdle()
        assertTrue("the sheet opened", exists(EditorTestTags.SHEET))
    }

    @Test
    fun toolAgain_camera_opensItsSheet() {
        show()
        // The camera tool has its sheet since T-037; the select tool has its bar since T-062.
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.CAMERA)).performClick()
        composeRule.waitForIdle()
        assertTrue("control: chosen, it opens no sheet", !exists(EditorTestTags.SHEET))
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.CAMERA)).performClick()
        composeRule.waitForIdle()
        assertTrue("the sheet of the camera", exists(EditorTestTags.CAMERA_RESET))
        // Through the whole screen: the slider sets the key of the open frame, "Reset camera" the origin.
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ZOOM)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("120%", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_ON).assertIsOn()
        composeRule.onNodeWithTag(EditorTestTags.CAMERA_RESET).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("100%", useUnmergedTree = true).assertExists()
    }

    /**
     * The selection tool through the whole screen (plan T-062): a lasso drawn with one finger lifts what it encloses
     * and shows the bar; the first Back ends the selection without leaving or changing a pixel, the second leaves.
     */
    @Test
    fun selection_lassoShowsBar_backEndsItFirst() {
        val frame = repository.contentOf(0)
        val cell = frame.layers.last()
        cell.bitmap = Bitmap.createBitmap(frame.width, frame.height, Bitmap.Config.ARGB_8888).also {
            Canvas(it).drawRect(400f, 800f, 600f, 1000f, Paint().apply { color = Color.RED })
        }
        show()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.SELECT)).performClick()
        composeRule.waitForIdle()
        val canvas = composeRule.onNodeWithTag(EditorTestTags.CANVAS).fetchSemanticsNode()
        val area = composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).fetchSemanticsNode()
        val scale = canvas.size.width / frame.width.toFloat()
        fun at(x: Float, y: Float) = canvas.positionInWindow - area.positionInWindow + Offset(x * scale, y * scale)
        composeRule.onNodeWithTag(EditorTestTags.CANVAS_AREA).performTouchInput {
            down(at(350f, 750f))
            moveTo(at(650f, 750f))
            moveTo(at(650f, 1050f))
            moveTo(at(350f, 1050f))
            up()
        }
        composeRule.waitForIdle()
        assertTrue("the bar shows", exists(EditorTestTags.SELECTION_BAR))
        assertTrue("no Coming soon", !hasText("Coming soon"))
        pressBack()
        assertTrue("Back ended the selection", !exists(EditorTestTags.SELECTION_BAR))
        assertEquals(0, backCalls)
        assertEquals("no pixel changed", Color.RED, checkNotNull(cell.bitmap).getPixel(500, 900))
        pressBack()
        assertEquals(1, backCalls)
    }

    /** A long press on a thumbnail of the timeline, in the strip's own coordinates (plan T-030). */
    private fun longPressFrame(index: Int) {
        val strip = composeRule.onNodeWithTag(EditorTestTags.FRAMES)
        val origin = strip.fetchSemanticsNode().boundsInRoot.topLeft
        val center = composeRule.onNodeWithTag(EditorTestTags.frame(index)).fetchSemanticsNode().boundsInRoot.center
        strip.performTouchInput {
            down(center - origin)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            up()
        }
        composeRule.waitForIdle()
    }

    /** A whole selection by semantics actions only, as a screen reader does (plan T-066). */
    @Test
    fun screenReader_selectsAndUnselectsFrames() {
        repository.project = sampleProject(frameCount = 10)
        show()
        fun act(index: Int, longClick: Boolean = false) {
            val action = if (longClick) SemanticsActions.OnLongClick else SemanticsActions.OnClick
            composeRule.onNodeWithTag(EditorTestTags.frame(index)).performSemanticsAction(action)
            composeRule.waitForIdle()
        }
        act(1, longClick = true)
        assertTrue("the bar shows", exists(EditorTestTags.FRAME_SELECTION_BAR))
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).assertIsSelected()
        composeRule.onNodeWithTag(EditorTestTags.frame(0)).assertIsNotSelected()
        act(3)
        composeRule.onNodeWithTag(EditorTestTags.frame(3)).assertIsSelected()
        act(1)
        composeRule.onNodeWithTag(EditorTestTags.frame(1)).assertIsNotSelected()
        act(3)
        assertFalse("nothing selected, no bar", exists(EditorTestTags.FRAME_SELECTION_BAR))
        composeRule.onNodeWithTag(EditorTestTags.frame(0)).assertIsSelected()
    }

    /** Back while frames are selected closes the selection first; the next Back leaves (plan T-030). */
    @Test
    fun back_closesFrameSelectionFirst() {
        repository.project = sampleProject(frameCount = 10)
        show()
        longPressFrame(0)
        assertTrue("the bar shows", exists(EditorTestTags.FRAME_SELECTION_BAR))
        pressBack()
        assertFalse("Back closed the selection", exists(EditorTestTags.FRAME_SELECTION_BAR))
        assertEquals(0, backCalls)
        pressBack()
        assertEquals(1, backCalls)
    }

    /** Back with the "Hold frame" sheet open closes it, then the selection, then leaves (plan T-031). */
    @Test
    fun back_closesHoldSheet_thenSelection_thenLeaves() {
        repository.project = sampleProject(frameCount = 10)
        show()
        longPressFrame(0)
        composeRule.onNodeWithTag(EditorTestTags.FRAMES_HOLD).performClick()
        composeRule.waitForIdle()
        assertTrue("the sheet shows", exists(EditorTestTags.SHEET))
        pressBack()
        assertFalse("Back closed the sheet", exists(EditorTestTags.SHEET))
        assertTrue("the selection stays", exists(EditorTestTags.FRAME_SELECTION_BAR))
        pressBack()
        assertFalse("Back closed the selection", exists(EditorTestTags.FRAME_SELECTION_BAR))
        assertEquals(0, backCalls)
        pressBack()
        assertEquals(1, backCalls)
    }

    /**
     * Ten frames duplicated in three steps on the real screen (spec editor, KB-9): a long press on frame 1, a drag
     * to frame 10 with the strip scrolling by itself, "Duplicate frames". The clock is the test's while the finger is
     * down, as the strip scrolls every frame then.
     */
    @Test
    fun longPressDrag_duplicate_doublesFrames() {
        repository.project = sampleProject(frameCount = 10)
        show()
        val strip = composeRule.onNodeWithTag(EditorTestTags.FRAMES)
        val bounds = strip.fetchSemanticsNode().boundsInRoot
        val start = composeRule.onNodeWithTag(EditorTestTags.frame(0)).fetchSemanticsNode().boundsInRoot.center -
            bounds.topLeft
        composeRule.mainClock.autoAdvance = false
        strip.performTouchInput { down(start) }
        composeRule.mainClock.advanceTimeBy(600)
        strip.performTouchInput { moveTo(Offset(bounds.width - 10f, start.y)) }
        repeat(40) {
            composeRule.mainClock.advanceTimeBy(16)
            strip.performTouchInput { moveBy(Offset(if (it % 2 == 0) 1f else -1f, 0f)) }
        }
        strip.performTouchInput { up() }
        composeRule.mainClock.autoAdvance = true
        composeRule.waitForIdle()
        assertTrue(hasText("Frames 1 to 10 selected"))
        composeRule.onNodeWithTag(EditorTestTags.FRAMES_DUPLICATE).performClick()
        composeRule.waitForIdle()
        assertTrue("the first copy is open", hasText("11 / 20"))
        assertFalse(exists(EditorTestTags.FRAME_SELECTION_BAR))
    }

    @Test
    fun settingNotSaved_showsMessage() {
        repository.pressureWriteFails = true
        show()
        openBrushSheet()
        assertMessageAfter("Couldn't save this setting.") {
            composeRule.onNodeWithTag(EditorTestTags.PRESSURE).performClick()
        }
        composeRule.onNodeWithTag(EditorTestTags.PRESSURE).assertIsOff()
    }

    @Test
    fun settingSaved_noMessage() {
        show()
        openBrushSheet()
        composeRule.mainClock.autoAdvance = false
        composeRule.onNodeWithTag(EditorTestTags.PRESSURE).performClick()
        composeRule.mainClock.advanceTimeBy(SNACKBAR_WAIT_MILLIS)
        assertTrue(!hasText("Couldn't save this setting."))
        assertEquals(listOf(BrushKind.PENCIL to false), repository.pressureWrites)
    }

    @Test
    fun brushSheet_pickInk_drawThenErase() {
        show()
        openBrushSheet()
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.INK)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertTrue("closed", !exists(EditorTestTags.SHEET))

        drawStroke()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).performClick()
        dragTo(onScreen(340f, 960f), onScreen(740f, 960f))
        touch { up() }
        assertColor("erased", WHITE, onScreen(540f, 960f))
        assertEquals(1, repository.markCalls)
        // The tap on "Ink" reached the view model.
        assertTrue("log Brush: INK", logger.entries.any { it.message == "Brush: INK" })
    }

    @Test
    fun back_closesSheetFirst() {
        show()
        openBrushSheet()
        pressBack()
        assertTrue("the sheet closed", !exists(EditorTestTags.SHEET))
        assertEquals(0, backCalls)
        pressBack()
        assertEquals(1, backCalls)
    }

    /** The ruler and symmetry stay on after the activity is built again (plan T-026); a chip turns its own off. */
    @Test
    fun recreate_keepsRulerAndSymmetry() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.onNodeWithTag(EditorTestTags.RULER).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SYMMETRY).performClick()
        composeRule.waitForIdle()
        assertTrue("control: the ruler's chip", exists(EditorTestTags.RULER_CHIP))

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        assertTrue("the ruler is still on", exists(EditorTestTags.RULER_CHIP))
        assertTrue("symmetry is still on", exists(EditorTestTags.SYMMETRY_CHIP))
        composeRule.onNodeWithTag(EditorTestTags.RULER_CHIP).performClick()
        composeRule.waitForIdle()
        assertTrue("the chip turned the ruler off", !exists(EditorTestTags.RULER_CHIP))
        assertTrue("symmetry stays on", exists(EditorTestTags.SYMMETRY_CHIP))
    }

    @Test
    fun recreate_keepsBrushAndSheet() {
        show()
        openBrushSheet()
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.CHALK)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SIZE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(42f) }
        composeRule.waitForIdle()

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        assertTrue("the sheet is still open", exists(EditorTestTags.SHEET))
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.CHALK)).assertIsSelected()
        assertTrue("size kept", hasText("42 px"))
    }

    /**
     * The "Shape" settings and the text being typed come back after the activity is built again (plan T-025); the
     * "Text" sheet is still open with its text, and Back closes it without drawing.
     */
    @Test
    fun recreate_keepsShapeAndTextSettings_backClosesText() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.SHAPE)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.SHAPE)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.shapeKind(ShapeKind.ELLIPSE)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_STROKE)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(12f) }
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.TEXT)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.textFont(TextFont.MARKER)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.TEXT_FIELD).performTextInput("Hi")
        composeRule.waitForIdle()

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        assertTrue("the text sheet is still open", exists(EditorTestTags.TEXT_FIELD))
        composeRule.onNodeWithTag(EditorTestTags.textFont(TextFont.MARKER)).assertIsSelected()
        assertTrue("the text typed is kept", hasText("Hi"))
        pressBack()
        assertTrue("Back closes the sheet", !exists(EditorTestTags.SHEET))
        assertEquals("and stays on the screen", 0, backCalls)
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsNotEnabled()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.SHAPE)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.SHAPE)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.shapeKind(ShapeKind.ELLIPSE)).assertIsSelected()
        assertTrue("stroke kept", hasText("12 px"))
    }

    /** The middle of a node, in the window. */
    private fun centerOf(tag: String): Offset {
        val node = composeRule.onNodeWithTag(tag).fetchSemanticsNode()
        return node.positionInWindow + Offset(node.size.width / 2f, node.size.height / 2f)
    }

    @Test
    fun toolAgain_eraser_opensEraserSheet_backCloses() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).performClick()
        composeRule.waitForIdle()
        assertTrue("choosing the eraser opens nothing", !exists(EditorTestTags.SHEET))
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).performClick()
        composeRule.waitForIdle()
        assertTrue("the sheet opened", exists(EditorTestTags.SHEET))
        assertTrue(hasText("Erase on all layers"))
        pressBack()
        assertTrue("the sheet closed", !exists(EditorTestTags.SHEET))
        assertEquals(0, backCalls)
    }

    @Test
    fun colorSheet_pickRed_drawsRed() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.COLOR).performClick()
        composeRule.waitForIdle()
        assertTrue("the sheet opened", exists(EditorTestTags.SHEET))
        composeRule.onNodeWithTag(EditorTestTags.swatch(2)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertColor("the swatch of the column", RED, centerOf(EditorTestTags.COLOR))
        dragTo(onScreen(340f, 960f), onScreen(740f, 960f))
        touch { up() }
        assertColor("a red stroke", RED, onScreen(540f, 960f))
    }

    @Test
    fun eyedropper_fromMoreMenu_setsColor() {
        show()
        drawStroke()
        // Red first, so the pick has something to change.
        composeRule.onNodeWithTag(EditorTestTags.COLOR).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.swatch(2)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.waitForIdle()
        assertColor("red chosen", RED, centerOf(EditorTestTags.COLOR))

        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        assertTrue("the menu opened", exists(EditorTestTags.MORE_MENU))
        composeRule.onNodeWithTag(EditorTestTags.EYEDROPPER).performClick()
        composeRule.waitForIdle()
        assertTrue("the menu closed", !exists(EditorTestTags.MORE_MENU))
        touch { down(onScreen(540f, 960f) - it) }
        touch { up() }
        assertColor("the ink picked", INK, centerOf(EditorTestTags.COLOR))
        assertColor("the pick drew nothing", INK, onScreen(540f, 960f))
        // The pick is no step of the history: one undo takes back the only stroke, and nothing is left to undo.
        composeRule.onNodeWithTag(EditorTestTags.UNDO).performClick()
        composeRule.waitForIdle()
        assertColor("the stroke undone", WHITE, onScreen(540f, 960f))
        composeRule.onNodeWithTag(EditorTestTags.UNDO).assertIsNotEnabled()

        // Picking is over: the next finger draws with the color picked.
        dragTo(onScreen(340f, 1400f), onScreen(740f, 1400f))
        touch { up() }
        assertColor("a stroke in the ink", INK, onScreen(540f, 1400f))
    }

    private fun showLesson(step: Int) {
        repository.project = sampleLessonProject()
        repository.attempt.value = sampleAttempt(step)
        show()
        assertTrue("the card shows", exists(EditorTestTags.LESSON_CARD))
    }

    @Test
    fun lesson_finish_callsOnLessonDone() {
        showLesson(step = 5)
        assertTrue(hasText("Finish"))
        composeRule.onNodeWithTag(EditorTestTags.LESSON_NEXT).performClick()
        composeRule.waitUntil(5_000) { lessonsDone.isNotEmpty() }
        assertEquals(listOf(SAMPLE_LESSON_ID to SAMPLE_PROJECT_ID), lessonsDone)
        assertEquals("the shell leaves, not the screen", 0, backCalls)
    }

    /** The steps come while a finger draws: the frame stays and the stroke is kept (plan T-039, question 6). */
    @Test
    fun lesson_stepsComeWhileDrawing_strokeStays() {
        val gate = CompletableDeferred<Unit>()
        repository.lessonGate = gate
        repository.project = sampleLessonProject()
        repository.attempt.value = sampleAttempt(step = 2)
        show()
        dragTo(onScreen(340f, 700f), onScreen(740f, 700f))
        gate.complete(Unit)
        composeRule.waitUntil(5_000) { exists(EditorTestTags.LESSON_CARD) }
        touch { up() }
        assertColor("the stroke", INK, onScreen(540f, 700f))
    }

    @Test
    fun lesson_back_stopsDemoFirst() {
        // The first image never comes: the example runs until it is stopped.
        repository.demoGate = CompletableDeferred()
        showLesson(step = 2)
        composeRule.onNodeWithTag(EditorTestTags.LESSON_DEMO).performClick()
        composeRule.waitForIdle()
        assertTrue("it runs", hasText("Stop"))
        pressBack()
        assertTrue("it stopped", hasText("Show me"))
        assertEquals("the screen stays", 0, backCalls)
        pressBack()
        assertEquals(1, backCalls)
    }

    @Test
    fun back_closesMoreMenuFirst() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        assertTrue("the menu opened", exists(EditorTestTags.MORE_MENU))
        pressBack()
        assertTrue("the menu closed", !exists(EditorTestTags.MORE_MENU))
        assertEquals("the screen stays", 0, backCalls)
        pressBack()
        assertEquals(1, backCalls)
    }

    @Test
    fun back_turnsEyedropperOff() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.MORE).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.EYEDROPPER).performClick()
        composeRule.waitForIdle()
        pressBack()
        assertEquals("Back first turns the eyedropper off", 0, backCalls)
        drawStroke()
        pressBack()
        assertEquals(1, backCalls)
    }

    @Test
    fun recreate_keepsColorAndEraser() {
        show()
        composeRule.onNodeWithTag(EditorTestTags.COLOR).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.swatch(2)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.SHEET_CLOSE).performClick()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).performClick()
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.ERASER)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.SLIDER_SOFTNESS)
            .performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        composeRule.onNodeWithTag(EditorTestTags.ERASE_ALL).performClick()
        composeRule.waitForIdle()

        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()

        assertTrue("the sheet is still open", exists(EditorTestTags.SHEET))
        assertTrue("softness kept", hasText("30%"))
        composeRule.onNodeWithTag(EditorTestTags.ERASE_ALL).assertIsOn()
        assertColor("color kept", RED, centerOf(EditorTestTags.COLOR))
    }

    /** The gate asks for an ad: "Watch ad" is counted, and the test grants the reward itself. */
    private fun useProFake() {
        proFake = ProBrushUnlock(adRequired = true) { proStarts++ }
    }

    /** The locks lie inside their tiles, whose nodes merge what is inside them: they are found in the unmerged tree. */
    private fun lockCount(): Int = BrushKind.entries.count {
        composeRule.onAllNodesWithTag(EditorTestTags.brushLock(it), useUnmergedTree = true).fetchSemanticsNodes()
            .isNotEmpty()
    }

    /** Opens the "Brush" sheet, taps [kind] (locked), then "Watch ad" on the invite. */
    private fun watchFor(kind: BrushKind) {
        composeRule.onNodeWithTag(EditorTestTags.tool(EditorTool.BRUSH)).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.brush(kind)).performClick()
        composeRule.waitForIdle()
        assertTrue("the invite shows", exists(EditorTestTags.PRO_INVITE))
        composeRule.onNodeWithTag(EditorTestTags.PRO_WATCH).performClick()
        composeRule.waitForIdle()
        assertEquals(1, proStarts)
    }

    @Test
    fun proGranted_selectsTapped() {
        useProFake()
        show()
        watchFor(BrushKind.SPRAY)
        composeRule.runOnIdle { checkNotNull(proGrant)(true) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.SPRAY)).assertIsSelected()
        assertEquals(0, lockCount())
    }

    @Test
    fun proGrantAfterRecreate_selectsTapped() {
        useProFake()
        show()
        watchFor(BrushKind.SPRAY)
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { checkNotNull(proGrant)(true) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.SPRAY)).assertIsSelected()
    }

    @Test
    fun proNotGranted_nothingChanges() {
        useProFake()
        show()
        watchFor(BrushKind.GLOW)
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.PENCIL)).assertIsSelected()
        assertEquals(4, lockCount())
        assertTrue(repository.unlockWrites.isEmpty())
    }

    @Test
    fun proWatch_background_noGrant_nothingChanges() {
        useProFake()
        show()
        watchFor(BrushKind.GLOW)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.brush(BrushKind.PENCIL)).assertIsSelected()
        assertEquals(4, lockCount())
        assertTrue(exists(EditorTestTags.PRO_INVITE))
        assertTrue(repository.unlockWrites.isEmpty())
    }

    /** The dialog would open: "Add layer" at the free limit is counted, and the test grants the reward itself. */
    private fun useLayerFake() {
        layerFake = LayerUnlock(adRequired = true) { layerStarts++ }
    }

    /** A project of five layers, not opened yet, then the "Layers" sheet and "Add layer". */
    private fun addAtFive() {
        repository.project = sampleLayersProject(extraLayers = 1)
        show()
        composeRule.onNodeWithTag(EditorTestTags.LAYERS).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(EditorTestTags.LAYER_ADD).performClick()
        composeRule.waitForIdle()
    }

    private fun layerCount(): String = composeRule.onNodeWithTag(EditorTestTags.LAYERS_COUNT, useUnmergedTree = true)
        .fetchSemanticsNode().config[SemanticsProperties.Text].joinToString { it.text }

    private fun layerUnlockEvents(): Int = analytics.events.count { it.name == "layer_unlock_rewarded" }

    @Test
    fun addSixth_noAdsController_unlocksSixOfTen() {
        addAtFive()
        assertEquals("6 / 10", layerCount())
        composeRule.waitUntil(WAIT_MILLIS) { repository.savedExtraUnlocked.isNotEmpty() }
        assertTrue(repository.savedExtraUnlocked.last())
        // No ad: the placement was not asked, so nothing is counted.
        assertEquals(0, layerUnlockEvents())
    }

    @Test
    fun layerGrant_afterRecreate_unlocks() {
        useLayerFake()
        addAtFive()
        assertEquals(1, layerStarts)
        assertEquals("5 / 5", layerCount())
        composeRule.activityRule.scenario.recreate()
        composeRule.activityRule.scenario.onActivity { it.setContent(content = content) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { checkNotNull(layerGrant)(true) }
        composeRule.waitForIdle()
        assertEquals("6 / 10", layerCount())
        assertEquals(1, layerUnlockEvents())
        composeRule.waitUntil(WAIT_MILLIS) { repository.savedExtraUnlocked.isNotEmpty() }
        assertTrue(repository.savedExtraUnlocked.last())
    }

    @Test
    fun layerWatch_background_noGrant_keepsFive() {
        useLayerFake()
        addAtFive()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        assertEquals("5 / 5", layerCount())
        assertTrue(repository.savedExtraUnlocked.none { it })
    }

    @Test
    fun layerGrant_afterBackground_unlocksOnce() {
        useLayerFake()
        addAtFive()
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        composeRule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        composeRule.runOnIdle { checkNotNull(layerGrant)(true) }
        composeRule.waitForIdle()
        composeRule.runOnIdle { checkNotNull(layerGrant)(true) }
        composeRule.waitForIdle()
        assertEquals("6 / 10", layerCount())
        // Two rewards, one opening: one event, one layer.
        assertEquals(1, layerUnlockEvents())
        composeRule.waitUntil(WAIT_MILLIS) { repository.savedExtraUnlocked.any { it } }
        assertEquals(6, repository.savedLayers.last().size)
    }

    private companion object {
        const val WAIT_MILLIS = 5_000L
        const val RED = 0xFFE5484D.toInt()
        const val SNACKBAR_WAIT_MILLIS = 500L
        const val WHITE = ProjectBackgroundColors.WHITE
        const val INK = ProjectBackgroundColors.BLUE
    }
}

/** A second destination of the test's graph. Internal: navigation builds its serializer by reflection. */
@Serializable
internal data object ElsewhereDestination
