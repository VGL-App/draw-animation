package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.ReferenceType
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import com.vgl.draw.animation.feature.editor.data.ReferenceFailure
import com.vgl.draw.animation.feature.editor.data.ReferenceImport
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.ReferencePlacement
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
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

/** The reference layer of [EditorViewModel] (plan T-036, section 4; spec editor, KB-12). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorReferenceTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository()
    private val logger = RecordingAppLogger()
    private val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
    private val photo = ReferenceLayer(ReferenceType.IMAGE, "jpg", frameCount = 1)
    private val video = ReferenceLayer(ReferenceType.VIDEO, "jpg", frameCount = 3)

    private fun TestScope.newViewModel(
        editorRepository: EditorRepository = repository,
    ): Pair<EditorViewModel, List<EditorEffect>> {
        val viewModel = EditorViewModel(
            savedState,
            editorRepository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            logger,
            FakeSoundSource(),
            FakeVoiceRecorder(),
            FakeSoundPlayer(),
        )
        val effects = mutableListOf<EditorEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready = uiState.value as EditorUiState.Ready

    private fun EditorViewModel.draw() = onStroke(
        checkNotNull(ready().frame).frameId,
        Stroke(
            EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE)),
            listOf(StrokePoint(10f, 10f, 1f), StrokePoint(200f, 200f, 1f)),
        ),
    )

    @Test
    fun import_noReference_opensPicker_withOne_opensSheet() = runTest {
        val (viewModel, effects) = newViewModel()
        viewModel.onSheetOpen(EditorSheet.MORE)
        viewModel.onImportClick()
        assertEquals(listOf<EditorEffect>(EditorEffect.PickReference), effects)
        assertNull(viewModel.ready().sheet)

        viewModel.onReferencePicked("u")
        assertEquals(listOf("u" to 12), repository.imports)
        assertEquals(EditorSheet.REFERENCE, viewModel.ready().sheet)
        assertEquals(photo, viewModel.ready().project.reference)
        assertNull(viewModel.ready().referenceImport)
        assertTrue(viewModel.ready().referenceShown)

        viewModel.onSheetDismiss()
        viewModel.onImportClick()
        assertEquals(EditorSheet.REFERENCE, viewModel.ready().sheet)
        assertEquals("no second picker", 1, effects.size)
    }

    @Test
    fun picker_closed_changesNothing() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onReferencePicked(null)
        assertTrue(repository.imports.isEmpty())
        assertNull(viewModel.ready().sheet)
    }

    /** The first import still runs when a second answer comes, then when strokes, undo and a change of frame do. */
    @Test
    fun importRunning_secondPickDropped_drawingGoesOn() = runTest {
        repository.holdImport()
        repository.importProgress = 3 to 12
        repository.importResult = ReferenceImport.Added(video)
        val (viewModel, _) = newViewModel()
        viewModel.onReferencePicked("first")
        // Condition: the first one runs.
        assertEquals(ReferenceProgress(3, 12), viewModel.ready().referenceImport)

        viewModel.onReferencePicked("second")
        assertEquals(listOf("first" to 12), repository.imports)

        viewModel.draw()
        viewModel.onAddFrame()
        assertEquals(49, viewModel.ready().project.frames.size)
        viewModel.onUndoClick()
        assertEquals(48, viewModel.ready().project.frames.size)
        assertTrue("the stroke stays", viewModel.ready().canUndo)

        repository.releaseImport(0)
        assertEquals(video, viewModel.ready().project.reference)
        assertEquals(48, viewModel.ready().project.frames.size)
        assertNull(viewModel.ready().referenceImport)
    }

    @Test
    fun cancel_stopsImport_nextOneIsNotTouchedByIt() = runTest {
        repository.holdImport()
        val (viewModel, effects) = newViewModel()
        viewModel.onReferencePicked("first")
        assertNotNull(viewModel.ready().referenceImport)
        viewModel.onReferenceCancel()
        assertEquals(listOf(0), repository.importsCancelled)
        assertNull(viewModel.ready().referenceImport)
        assertNull(viewModel.ready().sheet)

        viewModel.onReferencePicked("second")
        repository.releaseImport(0)
        assertNull("the first adds nothing", viewModel.ready().project.reference)
        repository.releaseImport(1)
        assertEquals(photo, viewModel.ready().project.reference)
        assertTrue("was $effects", effects.none { it is EditorEffect.ReferenceFailed })
    }

    @Test
    fun screenLeft_stopsImport() = runTest {
        repository.holdImport()
        val (viewModel, _) = newViewModel()
        viewModel.onReferencePicked("u")
        ViewModelStore().apply { put("editor", viewModel) }.clear()
        runCurrent()
        assertEquals(listOf(0), repository.importsCancelled)
    }

    @Test
    fun importFails_saysWhy_sheetCloses() = runTest {
        repository.importResult = ReferenceImport.Failed(ReferenceFailure.NOT_USABLE)
        val (viewModel, effects) = newViewModel()
        viewModel.onReferencePicked("u")
        assertEquals(listOf<EditorEffect>(EditorEffect.ReferenceFailed(ReferenceFailure.NOT_USABLE)), effects)
        assertNull(viewModel.ready().sheet)
        assertNull(viewModel.ready().project.reference)
    }

    @Test
    fun video_imageFollowsTheBeatOfTheFrame_goneOnceOver() = runTest {
        val frames = checkNotNull(repository.project).frames.toMutableList()
        frames[0] = frames[0].copy(hold = 2)
        repository.project = repository.project?.copy(reference = video, frames = frames)
        val (viewModel, _) = newViewModel()
        assertEquals(listOf(0), repository.referenceReads)
        viewModel.onFrameClick(1)
        assertEquals("the first frame takes two beats", listOf(0, 2), repository.referenceReads)
        viewModel.onFrameClick(2)
        assertEquals(listOf(0, 2), repository.referenceReads)
        assertNull(viewModel.ready().referenceImage)
        // Control: back on the first frame it shows again.
        viewModel.onFrameClick(0)
        assertTrue(viewModel.ready().referenceShown)
    }

    /** The image of the frame left comes back late, after that of the frame open now. */
    @Test
    fun lateImageOfAnotherFrame_isDropped() = runTest {
        repository.project = repository.project?.copy(reference = video)
        repository.holdReferenceImage()
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)
        assertEquals(listOf(0, 1), repository.referenceReads)
        repository.releaseReferenceImage(1)
        val shown = viewModel.ready().referenceImage
        assertEquals("image 1 is 2 px wide", 2, shown?.width)
        repository.releaseReferenceImage(0)
        assertSame(shown, viewModel.ready().referenceImage)
    }

    @Test
    fun photo_readOnceForEveryFrame() = runTest {
        repository.project = repository.project?.copy(reference = photo)
        val (viewModel, _) = newViewModel()
        val image = viewModel.ready().referenceImage
        viewModel.onFrameClick(5)
        assertSame(image, viewModel.ready().referenceImage)
        assertEquals(listOf(0), repository.referenceReads)
    }

    @Test
    fun opacityAndSwitch_shownAtOnce_savedByTheRound_notUndoable() = runTest {
        repository.project = repository.project?.copy(reference = photo)
        val (viewModel, _) = newViewModel()
        viewModel.onReferenceChange(70, true)
        viewModel.onReferenceChange(150, false)
        assertEquals(photo.copy(opacityPercent = 100, visible = false), viewModel.ready().project.reference)
        assertFalse(viewModel.ready().referenceShown)
        assertNull("no memory for a hidden layer", viewModel.ready().referenceImage)
        assertFalse(viewModel.ready().canUndo)
        assertTrue(repository.referenceSaves.isEmpty())
        advanceTimeBy(60_000)
        runCurrent()
        assertEquals(listOf(photo.copy(opacityPercent = 100, visible = false)), repository.referenceSaves)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun remove_layerGoes_strokesStay_failureBringsItBack() = runTest {
        repository.project = repository.project?.copy(reference = photo)
        val (viewModel, effects) = newViewModel()
        viewModel.draw()
        val frame = viewModel.ready().frame
        repository.removeReferenceOutcome = SaveOutcome.FAILED
        viewModel.onReferenceChange(70, true)
        viewModel.onReferenceRemove()
        assertEquals(photo.copy(opacityPercent = 70), viewModel.ready().project.reference)
        assertEquals(listOf<EditorEffect>(EditorEffect.ReferenceNotRemoved), effects)
        // The change made just before is not lost with the removal that failed.
        advanceTimeBy(25_001)
        assertEquals(listOf(photo.copy(opacityPercent = 70)), repository.referenceSaves)

        repository.removeReferenceOutcome = SaveOutcome.SAVED
        viewModel.onSheetOpen(EditorSheet.REFERENCE)
        viewModel.onReferenceRemove()
        assertNull(viewModel.ready().project.reference)
        assertNull(viewModel.ready().referenceImage)
        assertNull(viewModel.ready().sheet)
        assertSame(frame, viewModel.ready().frame)
        assertTrue(viewModel.ready().canUndo)
    }

    /** Gone from the screen before it is gone from the project, and from the project also when the screen is left. */
    @Test
    fun remove_goneAtOnce_finishedAfterTheScreenIsLeft() = runTest {
        repository.project = repository.project?.copy(reference = photo)
        val gate = CompletableDeferred<Unit>()
        repository.removeReferenceGate = gate
        val (viewModel, _) = newViewModel()
        viewModel.onReferenceRemove()
        assertNull(viewModel.ready().project.reference)
        assertFalse(viewModel.ready().referenceShown)
        assertEquals("not written yet", photo, repository.project?.reference)

        ViewModelStore().apply { put("editor", viewModel) }.clear()
        gate.complete(Unit)
        runCurrent()
        assertNull(repository.project?.reference)
    }

    /** The undo leaves no stroke to write, but the opacity still is: the status must not say "saved". */
    @Test
    fun opacityNotSaved_undoOfTheOnlyStroke_staysUnsaved() = runTest {
        repository.project = repository.project?.copy(reference = photo)
        val (viewModel, _) = newViewModel()
        viewModel.draw()
        viewModel.onUndoClick()
        assertEquals("control: nothing to write", SaveStatus.SAVED, viewModel.ready().saveStatus)

        viewModel.draw()
        viewModel.onReferenceChange(70, true)
        viewModel.onUndoClick()
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        advanceTimeBy(25_001)
        assertEquals(listOf(photo.copy(opacityPercent = 70)), repository.referenceSaves)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun referenceNotSaved_triedAgainNextRound() = runTest {
        repository.project = repository.project?.copy(reference = photo)
        repository.saveReferenceOutcome = SaveOutcome.FAILED
        try {
            val (viewModel, effects) = newViewModel()
            viewModel.onReferenceChange(70, true)
            advanceTimeBy(25_001)
            assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
            assertEquals(
                listOf<EditorEffect>(EditorEffect.SaveFailed(SaveOutcome.FAILED, leaving = false)),
                effects,
            )

            repository.saveReferenceOutcome = SaveOutcome.SAVED
            advanceTimeBy(25_001)
            assertEquals(List(2) { photo.copy(opacityPercent = 70) }, repository.referenceSaves)
            assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
        } finally {
            // Left FAILED, the timer would try again for ever.
            repository.saveReferenceOutcome = SaveOutcome.SAVED
        }
    }

    /** Frame 2 is open and stays open; what is before it changes, so its beat does. */
    @Test
    fun holdOrDeleteBeforeTheOpenFrame_changesItsImage() = runTest {
        repository.project = repository.project?.copy(reference = video)
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(1)
        val open = viewModel.ready().project.frames[1].id
        fun openFrame() = viewModel.ready().run { project.frames[frameIndex].id }
        assertEquals(listOf(0, 1), repository.referenceReads)

        viewModel.onFrameLongPress(0)
        viewModel.onHoldChange(2)
        assertEquals(open, openFrame())
        assertEquals(listOf(0, 1, 2), repository.referenceReads)

        viewModel.onUndoClick()
        assertEquals(open, openFrame())
        assertEquals(listOf(0, 1, 2, 1), repository.referenceReads)

        viewModel.onFrameLongPress(0)
        viewModel.onFramesDelete()
        assertEquals(open, openFrame())
        assertEquals(listOf(0, 1, 2, 1, 0), repository.referenceReads)
        assertTrue(viewModel.ready().referenceShown)
    }

    @Test
    fun imageUnreadable_orNoMemory_nothingShown_screenGoesOn() = runTest {
        repository.project = repository.project?.copy(reference = video)
        val image = repository.referenceImageOf
        repository.referenceImageOf = { throw IOException("gone") }
        val (viewModel, _) = newViewModel()
        assertFalse(viewModel.ready().referenceShown)

        repository.referenceImageOf = { throw OutOfMemoryError() }
        viewModel.onFrameClick(1)
        assertFalse(viewModel.ready().referenceShown)
        assertEquals(listOf(0, 1), repository.referenceReads)

        // Control: the next one that can be read shows.
        repository.referenceImageOf = image
        viewModel.onFrameClick(2)
        assertTrue(viewModel.ready().referenceShown)
    }

    @Test
    fun playing_doesNotShowIt() = runTest {
        repository.project = repository.project?.copy(reference = photo)
        val (viewModel, _) = newViewModel()
        assertTrue(viewModel.ready().referenceShown)
        viewModel.onPlayClick()
        assertNotNull(viewModel.ready().playback)
        assertFalse(viewModel.ready().referenceShown)
        viewModel.onPlayStop()
        assertTrue(viewModel.ready().referenceShown)
    }

    @Test
    fun pickedWhileOpening_waitsForTheProject() = runTest {
        // The system stopped the app behind the picker: its answer comes while the project still opens.
        val gate = CompletableDeferred<Unit>()
        val slow = object : EditorRepository by repository {
            override suspend fun open(id: ProjectId): Project? {
                gate.await()
                return repository.open(id)
            }
        }
        val (viewModel, _) = newViewModel(slow)
        assertEquals(EditorUiState.Loading, viewModel.uiState.value)
        viewModel.onReferencePicked("u")
        assertTrue(repository.imports.isEmpty())
        gate.complete(Unit)
        assertEquals(1, repository.imports.size)
        assertEquals(photo, viewModel.ready().project.reference)
        // Used up: opening again imports nothing more.
        viewModel.open()
        assertEquals(1, repository.imports.size)
    }

    /** The sheet kept is the one of an import that went with the app; with a layer it comes back. */
    @Test
    fun appStopped_sheetComesBack_onlyWithALayer() = runTest {
        savedState["sheet"] = EditorSheet.REFERENCE.name
        assertNull(newViewModel().first.ready().sheet)
        repository.project = repository.project?.copy(reference = photo)
        savedState["sheet"] = EditorSheet.REFERENCE.name
        assertEquals(EditorSheet.REFERENCE, newViewModel().first.ready().sheet)
    }

    @Test
    fun imageIndex_countsHolds() {
        val frames = listOf(Frame(sampleFrameId(1), hold = 3), Frame(sampleFrameId(2)), Frame(sampleFrameId(3)))
        val long = video.copy(frameCount = 4)
        assertEquals(listOf(0, 3, null), frames.indices.map { ReferencePlacement.imageIndex(long, frames, it) })
        assertEquals(listOf(0, 0, 0), frames.indices.map { ReferencePlacement.imageIndex(photo, frames, it) })
    }

    @Test
    fun place_wholeImage_inTheMiddle() {
        val wide = ReferencePlacement.place(Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888), 1080, 1920)
        assertEquals(android.graphics.RectF(0f, 690f, 1080f, 1230f), wide)
    }
}
