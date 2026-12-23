package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.ProjectKind
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * [EditorViewModel] over a repository in memory (plan T-018 and T-019, section 4). Runs on Robolectric with NATIVE
 * graphics because strokes are drawn into real bitmaps. The saved state starts with the project id under `projectId`, as
 * navigation fills it from `EditorDestination`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()

    private fun newSavedState() = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))

    private fun TestScope.newViewModel(
        savedState: SavedStateHandle = newSavedState(),
    ): Pair<EditorViewModel, List<EditorEffect>> {
        val viewModel =
            EditorViewModel(
                savedState,
                repository,
                flags,
                analytics,
                logger,
                FakeSoundSource(),
                FakeVoiceRecorder(),
                FakeSoundPlayer(),
            )
        val effects = mutableListOf<EditorEffect>()
        // The state is shared while collected (WhileSubscribed), as the screen does.
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun openEvents(): List<AnalyticsEvent> = analytics.events.filter { it.name == "project_open" }

    @Test
    fun exportFlag_followsFlow() = runTest {
        val (viewModel, _) = newViewModel()
        assertTrue(viewModel.ready().exportEnabled)

        flags[FeatureFlag.EXPORT] = false
        assertFalse(viewModel.ready().exportEnabled)

        flags[FeatureFlag.EXPORT] = true
        assertTrue(viewModel.ready().exportEnabled)
    }

    @Test
    fun newViewModel_sameSavedState_keepsFrameAndTool() = runTest {
        val savedState = newSavedState()
        val (first, _) = newViewModel(savedState)
        // Control: a project opens on its first frame with the brush.
        assertEquals(0, first.ready().frameIndex)
        assertEquals(EditorTool.BRUSH, first.ready().tool)
        first.onFrameClick(2)
        first.onToolClick(EditorTool.FILL)
        assertEquals(2, first.ready().frameIndex)
        assertEquals(EditorTool.FILL, first.ready().tool)

        // The system stopped the app: a new view model gets the same saved state.
        val (second, _) = newViewModel(savedState)
        assertEquals(2, second.ready().frameIndex)
        assertEquals(EditorTool.FILL, second.ready().tool)
        assertSame(repository.contentOf(2), second.ready().frame)
    }

    @Test
    fun savedFrameGone_opensFirstFrame() = runTest {
        val savedState = newSavedState()
        val (first, _) = newViewModel(savedState)
        first.onFrameClick(2)
        // Control: the third frame is the current one.
        assertEquals(2, first.ready().frameIndex)

        // The project lost that frame meanwhile: two frames are left.
        repository.project = sampleProject(frameCount = 2)
        val (second, _) = newViewModel(savedState)
        assertEquals(0, second.ready().frameIndex)
        assertSame(repository.contentOf(0), second.ready().frame)
    }

    @Test
    fun frameClick_showsThatFrame() = runTest {
        val (viewModel, effects) = newViewModel()
        assertEquals(0, viewModel.ready().frameIndex)
        assertSame(repository.contentOf(0), viewModel.ready().frame)

        viewModel.onFrameClick(5)
        assertEquals(5, viewModel.ready().frameIndex)
        assertSame(repository.contentOf(5), viewModel.ready().frame)
        assertEquals(listOf(0, 5), repository.rendered)
        assertTrue(effects.isEmpty())
    }

    @Test
    fun twoQuickFrames_lastWins() = runTest {
        val (viewModel, _) = newViewModel()
        repository.hold(1, 2)
        viewModel.onFrameClick(1)
        // The image of the frame left behind is dropped at once.
        assertEquals(1, viewModel.ready().frameIndex)
        assertNull(viewModel.ready().frame)
        viewModel.onFrameClick(2)
        assertEquals(2, viewModel.ready().frameIndex)
        assertNull(viewModel.ready().frame)

        repository.release(2)
        assertSame(repository.contentOf(2), viewModel.ready().frame)
        // The first frame comes back after the second one: it must not replace it.
        repository.release(1)
        assertEquals(2, viewModel.ready().frameIndex)
        assertSame(repository.contentOf(2), viewModel.ready().frame)
        assertEquals(listOf(0, 1, 2), repository.rendered)
    }

    @Test
    fun frameFails_dropsOldImageAndReports() = runTest {
        val (viewModel, effects) = newViewModel()
        // Control: a frame that can be drawn has its image and reports nothing.
        viewModel.onFrameClick(1)
        assertSame(repository.contentOf(1), viewModel.ready().frame)
        assertTrue(effects.isEmpty())

        repository.failFrames = setOf(3)
        viewModel.onFrameClick(3)
        assertEquals(3, viewModel.ready().frameIndex)
        assertNull(viewModel.ready().frame)
        assertEquals(listOf<EditorEffect>(EditorEffect.FrameFailed), effects)
        val warnings = logger.entries.filter { it.level == LogLevel.WARN }
        assertEquals(1, warnings.size)
        assertEquals("Editor", warnings.single().tag)
    }

    @Test
    fun open_logsOnce() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.ready()
        assertEquals(
            listOf(AnalyticsEvent("project_open", mapOf("frame_count" to "48", "layer_count" to "1"))),
            analytics.events,
        )
        // Choosing a frame or a tool is no new opening.
        viewModel.onFrameClick(1)
        viewModel.onToolClick(EditorTool.ERASER)
        assertEquals(1, analytics.events.size)
    }

    @Test
    fun restored_doesNotLogAgain() = runTest {
        val savedState = newSavedState()
        val (first, _) = newViewModel(savedState)
        first.ready()
        // The first opening wrote exactly one event.
        assertEquals(1, openEvents().size)

        // A rotation or a restart by the system: a new view model, the same saved state.
        val (second, _) = newViewModel(savedState)
        second.ready()
        assertEquals(1, openEvents().size)
    }

    @Test
    fun openedAgain_logsAgain() = runTest {
        val (first, _) = newViewModel()
        first.ready()
        assertEquals(1, openEvents().size)

        // Opened again from the list: a new saved state.
        val (second, _) = newViewModel(newSavedState())
        second.ready()
        assertEquals(2, openEvents().size)
    }

    @Test
    fun failedThenRetry_logsOnce() = runTest {
        repository.project = null
        val (viewModel, _) = newViewModel()
        assertEquals(EditorUiState.Failed, viewModel.uiState.value)
        assertTrue(analytics.events.isEmpty())

        repository.project = sampleProject()
        viewModel.open()
        viewModel.ready()
        assertEquals(1, openEvents().size)
    }

    @Test
    fun lesson_doesNotLog() = runTest {
        // Control: a regular project writes exactly one event.
        val (regular, _) = newViewModel()
        regular.ready()
        assertEquals(1, openEvents().size)

        repository.project = sampleProject(kind = ProjectKind.Lesson(lessonId = "ball", step = 1))
        val (lesson, _) = newViewModel(newSavedState())
        lesson.ready()
        assertEquals(1, openEvents().size)
    }

    @Test
    fun missingProject_failed_retryOpens() = runTest {
        repository.project = null
        val (viewModel, _) = newViewModel()
        assertEquals(EditorUiState.Failed, viewModel.uiState.value)
        assertEquals(1, repository.opens)

        // Still missing: failed again, after another read.
        viewModel.open()
        assertEquals(EditorUiState.Failed, viewModel.uiState.value)
        assertEquals(2, repository.opens)

        repository.project = sampleProject()
        viewModel.open()
        assertEquals(0, viewModel.ready().frameIndex)
        assertEquals("Bouncing ball", viewModel.ready().project.name)
        assertEquals(3, repository.opens)
    }

    @Test
    fun flagOff_disabled() = runTest {
        flags[FeatureFlag.EDITOR] = false
        val (viewModel, _) = newViewModel()
        assertEquals(EditorUiState.Disabled, viewModel.uiState.value)
        assertEquals(0, repository.opens)
        assertTrue(repository.rendered.isEmpty())
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun retry_flagOffMeanwhile_disabled() = runTest {
        repository.project = null
        val (viewModel, _) = newViewModel()
        // Control: with the flag on, the missing project gives Failed after one read.
        assertEquals(EditorUiState.Failed, viewModel.uiState.value)
        assertEquals(1, repository.opens)

        flags[FeatureFlag.EDITOR] = false
        repository.project = sampleProject()
        viewModel.open()
        assertEquals(EditorUiState.Disabled, viewModel.uiState.value)
        assertEquals(1, repository.opens)
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun flagTurnsOffWhileOpen_staysOpen() = runTest {
        val (viewModel, _) = newViewModel()
        assertEquals(0, viewModel.ready().frameIndex)

        flags[FeatureFlag.EDITOR] = false
        assertEquals(0, viewModel.ready().frameIndex)
        // The screen still works.
        viewModel.onFrameClick(4)
        assertEquals(4, viewModel.ready().frameIndex)
        assertSame(repository.contentOf(4), viewModel.ready().frame)
    }

    @Test
    fun stroke_bumpsRevisionOnTopLayer() = runTest {
        repository.project = sampleProject(layerCount = 2)
        val (viewModel, _) = newViewModel()
        assertEquals(0, viewModel.ready().revision)
        assertEquals(sampleLayerId(2), viewModel.ready().activeLayerId)

        viewModel.onStroke(sampleFrameId(1), line())
        assertEquals(1, viewModel.ready().revision)
        assertSame(repository.contentOf(0), viewModel.ready().frame)
        val (bottom, top) = repository.contentOf(0).layers
        assertTrue(top.edited)
        assertNotNull(top.bitmap)
        assertFalse(bottom.edited)
        assertNull(bottom.bitmap)
        // Each stroke is logged for developers only, with nothing of what was drawn.
        assertEquals(
            listOf("Stroke: points=2"),
            logger.entries.filter { it.level == LogLevel.DEBUG }.map { it.message },
        )
    }

    @Test
    fun strokeIgnored_changesNothing() = runTest {
        val (viewModel, _) = newViewModel()
        // Another tool than the brush.
        viewModel.onToolClick(EditorTool.FILL)
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onToolClick(EditorTool.BRUSH)
        // A stroke of a frame that is not the open one.
        viewModel.onStroke(sampleFrameId(2), line())
        // A stroke wholly beside the canvas.
        viewModel.onStroke(sampleFrameId(1), Stroke(brush, listOf(point(-50f, 100f), point(-20f, 300f))))
        assertEquals(0, viewModel.ready().revision)
        assertEquals(0, repository.markCalls)
        assertNull(repository.contentOf(0).layers.single().bitmap)

        // Control: a stroke with the brush, on the open frame, on the canvas.
        viewModel.onStroke(sampleFrameId(1), line())
        assertEquals(1, viewModel.ready().revision)
        assertEquals(1, repository.markCalls)
    }

    @Test
    fun strokeThenTwoQuickFrames_keepsStroke() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        assertEquals(1, viewModel.ready().revision)

        // The strokes of frame 0 are still being packed while the user goes through frames 1 and 2 and back.
        repository.holdPack()
        viewModel.onFrameClick(1)
        viewModel.onFrameClick(2)
        viewModel.onFrameClick(0)
        repository.releasePack()

        assertEquals(setOf(sampleLayerId(1)), repository.editedGiven[0]?.keys)
        assertEquals(0, viewModel.ready().frameIndex)
        assertSame(repository.contentOf(0), viewModel.ready().frame)
    }

    @Test
    fun packingOneFrame_doesNotHoldAnother() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onStroke(sampleFrameId(1), line())
        repository.holdPack()

        // Another frame opens at once and can be drawn on.
        viewModel.onFrameClick(1)
        assertSame(repository.contentOf(1), viewModel.ready().frame)
        viewModel.onStroke(sampleFrameId(2), line())
        assertEquals(2, viewModel.ready().revision)

        // The frame whose strokes are being packed waits for them.
        viewModel.onFrameClick(0)
        assertNull(viewModel.ready().frame)
        assertEquals(listOf(0, 1), repository.rendered)
        repository.releasePack()
        assertSame(repository.contentOf(0), viewModel.ready().frame)
        assertEquals(setOf(sampleLayerId(1)), repository.editedGiven[0]?.keys)
    }

    @Test
    fun layersEditedInTurn_allKept() = runTest {
        repository.project = sampleProject(layerCount = 2)
        val (viewModel, _) = newViewModel()
        val frame = repository.contentOf(0)
        assertSame(frame, viewModel.ready().frame)

        // The bottom layer is drawn on (the screen itself only draws on the top one), then the frame is left.
        assertTrue(frame.commit(sampleLayerId(1), line()))
        viewModel.onFrameClick(1)
        viewModel.onFrameClick(0)
        assertEquals(setOf(sampleLayerId(1)), repository.editedGiven[0]?.keys)

        // The frame read again has no layer marked; the fake hands out the same object, so the marks are reset here.
        frame.layers.forEach { it.edited = false }
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onFrameClick(1)
        viewModel.onFrameClick(0)
        assertEquals(setOf(sampleLayerId(1), sampleLayerId(2)), repository.editedGiven[0]?.keys)
    }

    @Test
    fun failedFrame_clickedAgain_readsAgain() = runTest {
        repository.failFrames = setOf(0)
        val (viewModel, effects) = newViewModel()
        assertNull(viewModel.ready().frame)
        assertEquals(listOf<EditorEffect>(EditorEffect.FrameFailed), effects)

        // A project may have one frame only: a tap on it is the way to read it again.
        repository.failFrames = emptySet()
        viewModel.onFrameClick(0)
        assertSame(repository.contentOf(0), viewModel.ready().frame)

        // Once it is read, a tap on the open frame does nothing.
        viewModel.onFrameClick(0)
        assertEquals(listOf(0, 0), repository.rendered)
        assertSame(repository.contentOf(0), viewModel.ready().frame)
    }

    @Test
    fun firstStroke_marksOnce() = runTest {
        val (viewModel, _) = newViewModel()
        assertEquals(0, repository.markCalls)

        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onStroke(sampleFrameId(1), line())
        assertEquals(2, viewModel.ready().revision)
        assertEquals(1, repository.markCalls)
        assertTrue(repository.firstStrokeDrawn)
        assertEquals(
            listOf(LogLevel.INFO),
            logger.entries.filter { it.message == "First stroke: marked" }.map { it.level },
        )
    }

    @Test
    fun markAlreadySet_neverWritten() = runTest {
        val (first, _) = newViewModel()
        first.onStroke(sampleFrameId(1), line())
        // Control: the first stroke of the device is written.
        assertEquals(1, repository.markCalls)

        // The screen is opened again: the mark is there, so it is not written again.
        val (second, _) = newViewModel(newSavedState())
        second.onStroke(sampleFrameId(1), line())
        assertEquals(1, second.ready().revision)
        assertEquals(1, repository.markCalls)
    }

    @Test
    fun markFails_triedAgainOnlyOnNextOpening() = runTest {
        repository.markSucceeds = false
        val (first, _) = newViewModel()
        first.onStroke(sampleFrameId(1), line())
        first.onStroke(sampleFrameId(1), line())
        assertEquals(1, repository.markCalls)
        assertEquals(
            listOf(LogLevel.WARN),
            logger.entries.filter { it.message == "First stroke: not marked" }.map { it.level },
        )

        val (second, _) = newViewModel(newSavedState())
        second.onStroke(sampleFrameId(1), line())
        assertEquals(2, repository.markCalls)
    }

    @Test
    fun lessonProject_marksToo() = runTest {
        repository.project = sampleProject(kind = ProjectKind.Lesson(lessonId = "ball", step = 1))
        val (viewModel, _) = newViewModel()
        assertEquals(0, repository.markCalls)

        viewModel.onStroke(sampleFrameId(1), line())
        assertEquals(1, repository.markCalls)
        assertTrue(repository.firstStrokeDrawn)
    }

    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))

    private fun point(x: Float, y: Float) = StrokePoint(x, y, pressure = 1f)

    /** A short stroke inside the canvas. */
    private fun line() = Stroke(brush, listOf(point(100f, 100f), point(300f, 300f)))
}
