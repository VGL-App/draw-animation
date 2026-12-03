package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.analytics.AnalyticsEvent
import com.vgl.draw.animation.core.config.FeatureFlag
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.ProjectKind
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * [EditorViewModel] over a repository in memory (plan T-018, section 4). Runs on Robolectric with NATIVE graphics only
 * because the fake repository hands out real `ImageBitmap`s (the default mode creates none). The saved state starts with the project id under `projectId`, as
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
        val viewModel = EditorViewModel(savedState, repository, flags, analytics, logger)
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
        assertSame(repository.imageOf(2), second.ready().frameImage)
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
        assertSame(repository.imageOf(0), second.ready().frameImage)
    }

    @Test
    fun frameClick_showsThatFrame() = runTest {
        val (viewModel, effects) = newViewModel()
        assertEquals(0, viewModel.ready().frameIndex)
        assertSame(repository.imageOf(0), viewModel.ready().frameImage)

        viewModel.onFrameClick(5)
        assertEquals(5, viewModel.ready().frameIndex)
        assertSame(repository.imageOf(5), viewModel.ready().frameImage)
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
        assertNull(viewModel.ready().frameImage)
        viewModel.onFrameClick(2)
        assertEquals(2, viewModel.ready().frameIndex)
        assertNull(viewModel.ready().frameImage)

        repository.release(2)
        assertSame(repository.imageOf(2), viewModel.ready().frameImage)
        // The first frame comes back after the second one: it must not replace it.
        repository.release(1)
        assertEquals(2, viewModel.ready().frameIndex)
        assertSame(repository.imageOf(2), viewModel.ready().frameImage)
        assertEquals(listOf(0, 1, 2), repository.rendered)
    }

    @Test
    fun frameFails_dropsOldImageAndReports() = runTest {
        val (viewModel, effects) = newViewModel()
        // Control: a frame that can be drawn has its image and reports nothing.
        viewModel.onFrameClick(1)
        assertSame(repository.imageOf(1), viewModel.ready().frameImage)
        assertTrue(effects.isEmpty())

        repository.failFrames = setOf(3)
        viewModel.onFrameClick(3)
        assertEquals(3, viewModel.ready().frameIndex)
        assertNull(viewModel.ready().frameImage)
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
        assertSame(repository.imageOf(4), viewModel.ready().frameImage)
    }
}
