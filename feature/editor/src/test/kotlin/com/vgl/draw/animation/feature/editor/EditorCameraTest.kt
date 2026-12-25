package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.CameraSettings
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import com.vgl.draw.animation.feature.editor.drawing.withCameraKey
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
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

/** The virtual camera of [EditorViewModel] (plan T-037, section 4; spec editor, KB-15, KB-11). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorCameraTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val zoomed = CameraKey(panX = 0.1f, panY = 0f, zoom = 1.2f, rotationDegrees = 0f)
    private val turned = CameraKey(panX = 0f, panY = 0f, zoom = 1f, rotationDegrees = 90f)

    private fun TestScope.newViewModel(): Pair<EditorViewModel, List<EditorEffect>> {
        val viewModel = EditorViewModel(
            SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value)),
            repository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            RecordingAppLogger(),
            FakeSoundSource(),
            FakeVoiceRecorder(),
            FakeSoundPlayer(),
        )
        val effects = mutableListOf<EditorEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        viewModel.onToolClick(EditorTool.CAMERA)
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready = uiState.value as EditorUiState.Ready

    private fun EditorViewModel.openId(): FrameId = ready().project.frames[ready().frameIndex].id

    private fun EditorViewModel.film(key: CameraKey) {
        onCameraEdit(openId(), key)
        onCameraEditEnd()
    }

    private fun EditorViewModel.keys(): Map<Int, CameraKey> =
        ready().project.frames.mapIndexedNotNull { i, frame -> frame.cameraKey?.let { i to it } }.toMap()

    private fun TestScope.nextRound() {
        advanceTimeBy(EditorViewModel.AUTOSAVE_DELAY_MILLIS + 1)
        runCurrent()
    }

    /** Shown while the finger moves; one step and the camera on once it left; undo and redo as any change of frames. */
    @Test
    fun edit_shownAtOnce_oneStepAtTheEnd_undoRedo() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onCameraEdit(viewModel.openId(), turned)
        viewModel.onCameraEdit(viewModel.openId(), zoomed)
        assertEquals(zoomed, viewModel.ready().shownCamera)
        assertTrue("not a key yet", viewModel.keys().isEmpty())
        assertFalse(viewModel.ready().canUndo)

        viewModel.onCameraEditEnd()
        assertEquals(mapOf(viewModel.ready().frameIndex to zoomed), viewModel.keys())
        assertTrue(viewModel.ready().project.camera.enabled)
        assertNull(viewModel.ready().cameraEdit)
        assertEquals(zoomed, viewModel.ready().shownCamera)

        viewModel.onUndoClick()
        assertTrue(viewModel.keys().isEmpty())
        assertEquals(CAMERA_ORIGIN, viewModel.ready().shownCamera)
        assertFalse("one step for the whole drag", viewModel.ready().canUndo)
        viewModel.onRedoClick()
        assertEquals(zoomed, viewModel.ready().shownCamera)
    }

    /** Criterion 1: the strokes, the open frame in memory and the frame open stay what they are. */
    @Test
    fun edit_changesNoStroke() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolClick(EditorTool.BRUSH)
        val frame = checkNotNull(viewModel.ready().frame)
        val points = listOf(StrokePoint(10f, 10f, 1f), StrokePoint(200f, 200f, 1f))
        val pencil = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))
        viewModel.onStroke(frame.frameId, Stroke(pencil, points))
        val before = checkNotNull(frame.layers.last().bitmap).copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        viewModel.onToolClick(EditorTool.CAMERA)
        viewModel.film(zoomed)
        assertNotNull(viewModel.ready().project.frames[viewModel.ready().frameIndex].cameraKey)
        assertSame(frame, viewModel.ready().frame)
        assertTrue(before.sameAs(checkNotNull(frame.layers.last().bitmap)))
    }

    /** Only the camera tool shows the camera: a stroke or a color picked has to be where the finger is. */
    @Test
    fun otherToolEyedropperPlayback_showNoCamera_editsDropped() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.film(zoomed)
        val id = viewModel.openId()
        viewModel.onToolClick(EditorTool.BRUSH)
        assertEquals(CAMERA_ORIGIN, viewModel.ready().shownCamera)
        viewModel.onCameraEdit(id, turned)
        assertNull(viewModel.ready().cameraEdit)

        viewModel.onToolClick(EditorTool.CAMERA)
        assertEquals("control", zoomed, viewModel.ready().shownCamera)
        viewModel.onEyedropperClick()
        assertEquals(CAMERA_ORIGIN, viewModel.ready().shownCamera)
        viewModel.onCameraEdit(id, turned)
        assertNull(viewModel.ready().cameraEdit)
        viewModel.onEyedropperCancel()

        viewModel.onPlayClick()
        viewModel.onCameraEdit(id, turned)
        val playing = viewModel.ready()
        viewModel.onPlayStop()
        assertNotNull(playing.playback)
        assertNull(playing.cameraEdit)
        assertEquals(mapOf(viewModel.ready().frameIndex to zoomed), viewModel.keys())
    }

    /** Criterion 3: off, the scene is at the origin, the keys kept; not a step. Changing the camera turns it on. */
    @Test
    fun switchOff_sceneAtOrigin_keysKept_editTurnsItOn() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.film(zoomed)
        viewModel.onCameraToggle(false)
        assertEquals(CAMERA_ORIGIN, viewModel.ready().shownCamera)
        assertEquals("the sheet still shows the key", zoomed, viewModel.ready().cameraKey)
        assertEquals(1, viewModel.keys().size)
        viewModel.onCameraToggle(true)
        assertEquals(zoomed, viewModel.ready().shownCamera)
        viewModel.onCameraToggle(false)
        viewModel.film(zoomed)
        assertTrue("the same key: only the switch", viewModel.ready().project.camera.enabled)
        viewModel.onUndoClick()
        assertTrue("one step in all", viewModel.keys().isEmpty())
    }

    /** An edit with the camera off turns it on for every frame with a key: the undo of the edit turns it off again. */
    @Test
    fun undoOfTheEditThatTurnedItOn_turnsItOffAgain_saved() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.film(zoomed)
        viewModel.onCameraToggle(false)
        val edited = viewModel.ready().frameIndex
        viewModel.onFrameClick(20)
        nextRound()
        viewModel.film(turned)
        assertTrue(viewModel.ready().project.camera.enabled)
        nextRound()

        viewModel.onUndoClick()
        assertEquals(mapOf(edited to zoomed), viewModel.keys())
        assertFalse("plays as before the edit", viewModel.ready().project.camera.enabled)
        nextRound()
        assertFalse("written too", checkNotNull(repository.project).camera.enabled)

        viewModel.onRedoClick()
        assertTrue(viewModel.ready().project.camera.enabled)
        // An edit with the camera already on leaves the switch to the user.
        viewModel.film(zoomed)
        viewModel.onUndoClick()
        assertTrue(viewModel.ready().project.camera.enabled)
    }

    /** Criterion 4: "Reset camera" is a key at the origin on this frame only (ticket T-037). */
    @Test
    fun reset_originKeyOnThisFrameOnly_undoable() = runTest {
        val (viewModel, _) = newViewModel()
        val first = viewModel.ready().frameIndex
        viewModel.film(zoomed)
        viewModel.onFrameClick(first + 1)
        assertEquals("follows the key before", zoomed, viewModel.ready().shownCamera)
        viewModel.onCameraReset()
        assertEquals(mapOf(first to zoomed, first + 1 to CAMERA_ORIGIN), viewModel.keys())
        assertEquals(CAMERA_ORIGIN, viewModel.ready().shownCamera)
        viewModel.onUndoClick()
        assertEquals(mapOf(first to zoomed), viewModel.keys())
    }

    /** With no key yet, "Reset camera" is where a move begins: frame 1 at the origin, a later frame zoomed. */
    @Test
    fun reset_firstKeyOfTheProject_moveStartsThere_twiceIsOnce() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onCameraReset()
        viewModel.onCameraReset()
        assertEquals(mapOf(0 to CAMERA_ORIGIN), viewModel.keys())
        viewModel.onFrameClick(2)
        viewModel.film(CameraKey(0f, 0f, 2f, 0f))
        viewModel.onFrameClick(1)
        assertEquals(1.5f, viewModel.ready().shownCamera.zoom, 1e-4f)
        viewModel.onUndoClick()
        viewModel.onUndoClick()
        assertTrue(viewModel.keys().isEmpty())
        assertFalse("the second reset was no step", viewModel.ready().canUndo)
    }

    /** A drag under way when another frame opens is given up: no key lands on the frame opened. */
    @Test
    fun frameChangedDuringEdit_dropsIt_cancelToo() = runTest {
        val (viewModel, _) = newViewModel()
        val id = viewModel.openId()
        viewModel.onCameraEdit(id, zoomed)
        assertEquals("control", zoomed, viewModel.ready().cameraEdit)
        viewModel.onFrameClick(3)
        viewModel.onCameraEdit(id, zoomed)
        viewModel.onCameraEditEnd()
        assertTrue(viewModel.keys().isEmpty())

        viewModel.onCameraEdit(viewModel.openId(), zoomed)
        viewModel.onCameraEditCancel()
        viewModel.onCameraEditEnd()
        assertTrue(viewModel.keys().isEmpty())
    }

    /** The sheet closed under the finger on a slider, which then tells nothing: what it showed is kept. */
    @Test
    fun sheetClosedDuringEdit_keepsIt() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onToolAgain(EditorTool.CAMERA)
        assertEquals(EditorSheet.CAMERA, viewModel.ready().sheet)
        viewModel.onCameraEdit(viewModel.openId(), zoomed)
        viewModel.onSheetDismiss()
        assertEquals(1, viewModel.keys().size)
        assertNull(viewModel.ready().sheet)
    }

    /**
     * A duplicate still reads its cells when the finger leaves (L-032): the key waits for it, then goes on the frame it
     * was made for, now with its copy after it, and the copy has none.
     */
    @Test
    fun editDuringDuplicate_waits_keyOnItsFrame() = runTest {
        val (viewModel, _) = newViewModel()
        val index = viewModel.ready().frameIndex
        val id = viewModel.openId()
        repository.holdReadCells()
        viewModel.onDuplicateFrame()
        viewModel.film(zoomed)
        assertTrue("condition: the duplicate still runs", viewModel.keys().isEmpty())
        repository.releaseReadCells()
        runCurrent()
        assertEquals(49, viewModel.ready().project.frames.size)
        assertEquals(mapOf(index to zoomed), viewModel.keys())
        assertEquals(id, viewModel.ready().project.frames[index].id)
    }

    @Test
    fun keysAndSwitch_savedByTheRound_failureTriedAgain() = runTest {
        repository.saveCameraOutcome = SaveOutcome.FAILED
        val (viewModel, effects) = newViewModel()
        viewModel.film(zoomed)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        nextRound()
        assertEquals(listOf(CameraSettings(enabled = true)), repository.cameraSaves)
        assertEquals(zoomed, repository.savedFrames.last()[viewModel.ready().frameIndex].cameraKey)
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
        assertTrue(effects.single() is EditorEffect.SaveFailed)

        repository.saveCameraOutcome = SaveOutcome.SAVED
        nextRound()
        assertEquals(2, repository.cameraSaves.size)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        // Nothing changed since: nothing is written again.
        nextRound()
        assertEquals(2, repository.cameraSaves.size)
    }

    /**
     * Playback gets the project with its keys, so the repository draws through them (criterion 2); until its first
     * frame is drawn the open frame keeps its camera.
     */
    @Test
    fun playback_getsTheKeys() = runTest {
        val project = sampleProject()
        repository.project = project.copy(
            camera = CameraSettings(enabled = true),
            frames = withCameraKey(project.frames, project.frames[1].id, turned),
        )
        val (viewModel, _) = newViewModel()
        viewModel.film(zoomed)
        // As on a phone, where the first frame takes a moment to load.
        repository.holdPlaybackOpen()
        viewModel.onPlayClick()
        // Stopped before anything is checked: a failure while it plays would leave the test running for good.
        val playing = viewModel.ready()
        viewModel.onPlayStop()
        repository.releasePlaybackOpen(0)
        assertNotNull(playing.playback)
        assertNull("no frame playing drawn yet", playing.playback?.image)
        // The open frame stays through its camera until the first one playing is drawn (FB-20261225-01).
        assertEquals(zoomed, playing.shownCamera)
        assertEquals(setOf(0, 1), viewModel.keys().keys)
        assertEquals(zoomed, viewModel.ready().shownCamera)
    }
}
