package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/** The guidance of a lesson in [EditorViewModel] (plan T-039, section 4; spec editor, KB-18). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorLessonTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private var repository = lessonRepository()
    private val logger = RecordingAppLogger()

    private fun lessonRepository(step: Int = 1) = FakeEditorRepository(sampleLessonProject()).apply {
        attempt.value = sampleAttempt(step)
    }

    private fun newState() = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))

    private fun TestScope.newViewModel(
        savedState: SavedStateHandle = newState(),
        effects: MutableList<EditorEffect> = mutableListOf(),
        states: MutableList<EditorUiState> = mutableListOf(),
    ): EditorViewModel {
        val viewModel = EditorViewModel(
            savedState,
            repository,
            FakeFeatureFlags(),
            RecordingAnalytics(),
            logger,
            FakeSoundSource(),
            FakeVoiceRecorder(),
            FakeSoundPlayer { currentTime },
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.toList(states) }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel
    }

    private fun EditorViewModel.ready() = uiState.value as EditorUiState.Ready

    private fun EditorViewModel.lesson() = checkNotNull(ready().lesson)

    private fun EditorViewModel.openFrame(): FrameId = ready().let { it.project.frames[it.frameIndex].id }

    private fun EditorViewModel.draw() {
        val spec = checkNotNull(ready().strokeSpec())
        onStroke(openFrame(), Stroke(spec, listOf(StrokePoint(100f, 100f, 1f), StrokePoint(300f, 300f, 1f))))
    }

    /** Past the time in which a second tap on "Next step" does nothing. */
    private fun TestScope.passTapGuard() = advanceTimeBy(600)

    @Test
    fun open_atTheStepOfTheAttempt_noExport() = runTest {
        repository = lessonRepository(step = 2)
        val viewModel = newViewModel()
        assertEquals("the attempt, not the project's 0", 2, viewModel.lesson().step)
        assertEquals(6, viewModel.lesson().stepCount)
        assertEquals("Squash on impact", viewModel.lesson().title)
        assertTrue(viewModel.lesson().hasDemo)
        assertEquals("the width of the guide says its step", 3, viewModel.lesson().guide?.width)
        assertEquals(SAMPLE_FRAME_INDEX, viewModel.ready().frameIndex)
        assertEquals(sampleLayerId(1), viewModel.ready().activeLayerId)
        assertTrue(viewModel.ready().lessonGuideShown)
        assertFalse(viewModel.ready().exportEnabled)

        // Control: a regular project, the flag as it was.
        repository = FakeEditorRepository()
        val regular = newViewModel()
        assertTrue(regular.ready().exportEnabled)
        assertNull(regular.ready().lesson)
    }

    /** A step past the end of the pack or of the attempt is the last one of both: the progress refuses a larger one. */
    @Test
    fun open_stepClamped() = runTest {
        repository.attempt.value = sampleAttempt(step = 5)
        repository.lesson = sampleLesson().let { it.copy(steps = it.steps.take(4)) }
        val viewModel = newViewModel()
        assertEquals(3, viewModel.lesson().step)
        assertEquals(4, viewModel.lesson().stepCount)
        assertTrue(viewModel.lesson().isLastStep)
    }

    @Test
    fun packLate_untouched_jumps() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.lessonGate = gate
        val viewModel = newViewModel()
        assertEquals("nothing waits for the steps", 0, viewModel.ready().frameIndex)
        assertNotNull(viewModel.ready().frame)
        assertFalse("no card yet", viewModel.ready().lessonCardShown)
        gate.complete(Unit)
        runCurrent()
        assertTrue(viewModel.ready().lessonCardShown)
        assertEquals(5, viewModel.ready().frameIndex)
        assertEquals(sampleLayerId(2), viewModel.ready().activeLayerId)
    }

    @Test
    fun packLate_afterStrokeOrFrameOrLayer_stays() = runTest {
        val touches = mapOf<String, Pair<Int, (EditorViewModel) -> Unit>>(
            "stroke" to (0 to { it.draw() }),
            "frame" to (3 to { it.onFrameClick(3) }),
            "layer" to (0 to { it.onLayerSelect(sampleLayerId(1)) }),
            // The stroke, the lasso or the move of the camera under way.
            "finger on the canvas" to (0 to { it.onCanvasTouch() }),
            "sheet" to (0 to { it.onSheetOpen(EditorSheet.COLOR) }),
            // From the sheet of the camera, closed since.
            "camera reset" to (0 to { it.onCameraReset() }),
        )
        touches.forEach { (name, touch) ->
            repository = lessonRepository()
            val gate = CompletableDeferred<Unit>()
            repository.lessonGate = gate
            val viewModel = newViewModel()
            val (index, act) = touch
            act(viewModel)
            val layer = viewModel.ready().activeLayerId
            val frame = viewModel.ready().frame
            gate.complete(Unit)
            runCurrent()
            assertTrue(name, viewModel.ready().lessonCardShown)
            assertEquals(name, index, viewModel.ready().frameIndex)
            assertEquals(name, layer, viewModel.ready().activeLayerId)
            assertSame(name, frame, viewModel.ready().frame)
        }
    }

    @Test
    fun guide_neverSaved() = runTest {
        val viewModel = newViewModel()
        viewModel.onLessonNext()
        assertNotNull(viewModel.lesson().guide)
        advanceTimeBy(26_000)
        assertEquals("the step is written", listOf(2), repository.lessonStepSaves)
        assertEquals("no cell is", 0, repository.saves.size)
        viewModel.draw()
        advanceTimeBy(26_000)
        assertEquals("control: a stroke is", 1, repository.saves.size)
    }

    @Test
    fun next_opensFrameAndLayer() = runTest {
        val viewModel = newViewModel()
        viewModel.onLessonNext()
        assertEquals(2, viewModel.lesson().step)
        assertEquals("Squash on impact", viewModel.lesson().title)
        assertEquals(SAMPLE_FRAME_INDEX, viewModel.ready().frameIndex)
        assertEquals(sampleLayerId(1), viewModel.ready().activeLayerId)
        assertEquals(3, viewModel.lesson().guide?.width)

        val frame = viewModel.ready().frame
        val reads = repository.rendered.size
        passTapGuard()
        viewModel.onLessonNext()
        assertEquals(3, viewModel.lesson().step)
        assertEquals(sampleLayerId(2), viewModel.ready().activeLayerId)
        assertSame("the same frame is not read again", frame, viewModel.ready().frame)
        assertEquals(reads, repository.rendered.size)
        assertNull("this step has no guide", viewModel.lesson().guide)
        assertFalse(viewModel.lesson().hasDemo)
    }

    /** What was open ends with the step: the sheet, the selection of frames, the eyedropper. */
    /** The canvas drops the stroke under way when it changes; a lesson read late is not a step taken (plan T-071). */
    @Test
    fun next_countsTheStepsTaken() = runTest {
        repository.lessonGate = CompletableDeferred()
        val viewModel = newViewModel()
        assertEquals("not read yet", 0, viewModel.lesson().stepsTaken)
        repository.lessonGate?.complete(Unit)
        runCurrent()
        assertTrue(viewModel.lesson().loaded)
        assertEquals("read", 0, viewModel.lesson().stepsTaken)
        viewModel.onLessonNext()
        runCurrent()
        assertEquals(1, viewModel.lesson().stepsTaken)
        viewModel.onLessonDemo()
        runCurrent()
        assertEquals("the example is not a step", 1, viewModel.lesson().stepsTaken)
    }

    @Test
    fun next_closesWhatIsOpen() = runTest {
        val viewModel = newViewModel()
        viewModel.onEyedropperClick()
        viewModel.onFrameLongPress(2)
        viewModel.onSheetOpen(EditorSheet.COLOR)
        assertNotNull("control", viewModel.ready().frameSelection)
        viewModel.onLessonNext()
        assertNull(viewModel.ready().sheet)
        assertNull(viewModel.ready().frameSelection)
        assertFalse(viewModel.ready().eyedropper)
    }

    @Test
    fun next_writesStepAtOnce() = runTest {
        val viewModel = newViewModel()
        viewModel.onLessonNext()
        assertEquals("without waiting for the autosave", listOf(2), repository.lessonSteps)
        assertEquals(emptyList<Int>(), repository.lessonStepSaves)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        advanceTimeBy(26_000)
        assertEquals(listOf(2), repository.lessonStepSaves)
        assertEquals("not written twice", listOf(2), repository.lessonSteps)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun next_hiddenLayer_shown() = runTest {
        val project = sampleLessonProject()
        repository.project = project.copy(layers = project.layers.map { it.copy(visible = it.id != sampleLayerId(1)) })
        val viewModel = newViewModel()
        assertFalse("control", viewModel.ready().project.layers.first().visible)
        viewModel.onLessonNext()
        assertEquals(sampleLayerId(1), viewModel.ready().activeLayerId)
        assertTrue(viewModel.ready().activeLayerVisible)
    }

    @Test
    fun next_missingFrameOrLayer_clamped() = runTest {
        repository.project = sampleLessonProject(layerCount = 1, frameCount = 8)
        val viewModel = newViewModel()
        assertEquals(5, viewModel.ready().frameIndex)
        assertEquals("layer 2 is missing", sampleLayerId(1), viewModel.ready().activeLayerId)
        viewModel.onLessonNext()
        assertEquals("frame 12 is missing", 7, viewModel.ready().frameIndex)
        assertTrue("the guide goes with it", viewModel.ready().lessonGuideShown)
        viewModel.onFrameClick(2)
        assertFalse(viewModel.ready().lessonGuideShown)
    }

    @Test
    fun next_twiceAtOnce_oneStep() = runTest {
        repository = lessonRepository(step = 4)
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        viewModel.onLessonNext()
        advanceTimeBy(100)
        viewModel.onLessonNext()
        runCurrent()
        assertEquals(5, viewModel.lesson().step)
        assertEquals(emptyList<EditorEffect>(), effects)
        advanceTimeBy(500)
        viewModel.onLessonNext()
        runCurrent()
        assertEquals(listOf<EditorEffect>(EditorEffect.LessonDone(SAMPLE_LESSON_ID, SAMPLE_PROJECT_ID)), effects)
    }

    @Test
    fun next_twiceWhileUndoRuns_oneStep() = runTest {
        val viewModel = newViewModel()
        // The second of two strokes is packed: undoing it has to unpack.
        viewModel.draw()
        viewModel.draw()
        repository.holdPatch()
        viewModel.onUndoClick()
        assertFalse("control: the undo waits", viewModel.ready().canRedo)
        viewModel.onLessonNext()
        advanceTimeBy(1_000)
        viewModel.onLessonNext()
        assertEquals("waits for the undo", 1, viewModel.lesson().step)
        repository.releasePatch()
        runCurrent()
        assertTrue(viewModel.ready().canRedo)
        assertEquals(2, viewModel.lesson().step)
        passTapGuard()
        viewModel.onLessonNext()
        assertEquals("the next tap works", 3, viewModel.lesson().step)
    }

    @Test
    fun next_beforeTheSteps_nothing() = runTest {
        repository.lessonGate = CompletableDeferred()
        val viewModel = newViewModel()
        viewModel.onLessonNext()
        viewModel.onLessonDemo()
        assertEquals(1, viewModel.lesson().step)
        assertFalse(viewModel.lesson().demoRunning)
        assertEquals(emptyList<Int>(), repository.lessonSteps)
    }

    @Test
    fun lastStep_savesThenDone() = runTest {
        repository = lessonRepository(step = 5)
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        assertTrue(viewModel.lesson().isLastStep)
        viewModel.draw()
        repository.holdSave()
        viewModel.onLessonNext()
        runCurrent()
        assertEquals("the write runs", 1, repository.saves.size)
        assertEquals(emptyList<EditorEffect>(), effects)
        repository.releaseSave()
        runCurrent()
        assertEquals(listOf<EditorEffect>(EditorEffect.LessonDone(SAMPLE_LESSON_ID, SAMPLE_PROJECT_ID)), effects)
        assertEquals("marking it done is not for this screen", 5, viewModel.lesson().step)
    }

    @Test
    fun lastStep_saveFails_staysAndSaysSo() = runTest {
        repository = lessonRepository(step = 5)
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        viewModel.draw()
        repository.outcomes += SaveOutcome.NO_SPACE
        viewModel.onLessonNext()
        runCurrent()
        assertEquals(listOf<EditorEffect>(EditorEffect.SaveFailed(SaveOutcome.NO_SPACE, leaving = false)), effects)
        passTapGuard()
        viewModel.onLessonNext()
        runCurrent()
        assertEquals(EditorEffect.LessonDone(SAMPLE_LESSON_ID, SAMPLE_PROJECT_ID), effects.last())
    }

    @Test
    fun lastStep_thenBack_oneEffect() = runTest {
        listOf(true, false).forEach { finishFirst ->
            repository = lessonRepository(step = 5)
            val effects = mutableListOf<EditorEffect>()
            val viewModel = newViewModel(effects = effects)
            viewModel.draw()
            repository.holdSave()
            if (finishFirst) viewModel.onLessonNext() else viewModel.onBackClick()
            if (finishFirst) viewModel.onBackClick() else viewModel.onLessonNext()
            repository.releaseSave()
            runCurrent()
            val expected = if (finishFirst) {
                EditorEffect.LessonDone(SAMPLE_LESSON_ID, SAMPLE_PROJECT_ID)
            } else {
                EditorEffect.Leave
            }
            assertEquals(listOf(expected), effects)
        }
    }

    /** The images shown, each with the time it came at. */
    private fun demoTimes(times: List<Pair<Long, Int?>>): List<Pair<Long, Int>> =
        times.mapNotNull { (at, color) -> color?.let { at to it } }

    private fun TestScope.recordDemo(viewModel: EditorViewModel): MutableList<Pair<Long, Int?>> {
        val seen = mutableListOf<Pair<Long, Int?>>()
        var last: Bitmap? = null
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {
                val demo = (it as? EditorUiState.Ready)?.lesson?.demo
                if (demo !== last) seen += currentTime to demo?.getPixel(0, 0)
                last = demo
            }
        }
        return seen
    }

    private fun color(index: Int) = FakeEditorRepository.demoColor(index)

    @Test
    fun demo_playsOnce_backToTheFrame() = runTest {
        val viewModel = newViewModel()
        viewModel.draw()
        val before = viewModel.ready()
        val seen = recordDemo(viewModel)
        viewModel.onLessonDemo()
        assertTrue(viewModel.lesson().demoRunning)
        advanceTimeBy(1_000)
        assertEquals(listOf(0L to color(0), 83L to color(1), 166L to color(2)), demoTimes(seen))
        assertEquals("the last one stays for its beat", 250L to null, seen.last())
        assertFalse(viewModel.lesson().demoRunning)
        assertNull(viewModel.lesson().demo)
        assertSame(before.frame, viewModel.ready().frame)
        assertEquals(before.frameIndex, viewModel.ready().frameIndex)
        assertEquals(before.revision, viewModel.ready().revision)
        assertTrue(viewModel.ready().canUndo)
    }

    @Test
    fun demo_slowImages_keepTheBeat() = runTest {
        repository.demoMillis = 40
        val viewModel = newViewModel()
        val seen = recordDemo(viewModel)
        viewModel.onLessonDemo()
        advanceTimeBy(1_000)
        assertEquals(listOf(40L to color(0), 123L to color(1), 206L to color(2)), demoTimes(seen))
    }

    /** Images slower than their beat: some are left out, the picture still moves and the end comes in time. */
    @Test
    fun demo_tooSlow_skipsImages_neverStopsMoving() = runTest {
        repository.demoMillis = 200
        val pack = sampleLesson()
        repository.lesson = pack.copy(steps = pack.steps.map { it.copy(demoFrameCount = 12) })
        val viewModel = newViewModel()
        val seen = recordDemo(viewModel)
        viewModel.onLessonDemo()
        advanceTimeBy(3_000)
        val shown = demoTimes(seen)
        assertEquals("one image each read", shown.map { it.second }.distinct().size, shown.size)
        assertTrue("some were left out: ${shown.size}", shown.size in 5..8)
        assertEquals("the last image shows", color(11), shown.last().second)
        shown.zipWithNext { (a, _), (b, _) -> assertTrue("$a to $b", b - a <= 250) }
        assertTrue("ends about when it should: ${seen.last()}", seen.last().first in 1_400..1_500)
    }

    @Test
    fun demo_lateImages_neverTwoInOneDraw() = runTest {
        val pack = sampleLesson()
        repository.lesson = pack.copy(steps = pack.steps.map { it.copy(demoFrameCount = 6) })
        val gate = CompletableDeferred<Unit>()
        val viewModel = newViewModel()
        val seen = recordDemo(viewModel)
        viewModel.onLessonDemo()
        // The third image comes 74 ms late, the next ones at once.
        advanceTimeBy(10)
        repository.demoGate = gate
        advanceTimeBy(230)
        gate.complete(Unit)
        advanceTimeBy(1_000)
        val times = demoTimes(seen).map { it.first }
        assertTrue("images showed after the late one: $times", times.count { it > 240 } >= 2)
        times.zipWithNext { a, b -> assertTrue("$times", b - a >= 32) }
    }

    /** Three images in memory, however long it is; one on the screen or just left is never decoded into. */
    @Test
    fun demo_threeImagesUsedAgain() = runTest {
        val pack = sampleLesson()
        repository.lesson = pack.copy(steps = pack.steps.map { it.copy(demoFrameCount = 10) })
        val viewModel = newViewModel()
        val shown = mutableListOf<Bitmap>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect {
                val demo = (it as? EditorUiState.Ready)?.lesson?.demo ?: return@collect
                if (shown.lastOrNull() !== demo) shown += demo
            }
        }
        viewModel.onLessonDemo()
        advanceTimeBy(2_000)
        assertEquals(10, shown.size)
        assertEquals(3, shown.distinctBy { System.identityHashCode(it) }.size)
        // The first three are decoded into nothing given; then each into the one shown three images before.
        assertEquals(listOf(null, null, null), repository.demoReuse.take(3))
        repository.demoReuse.drop(3).forEachIndexed { i, reuse -> assertSame(shown[i], reuse) }
        shown.windowed(3).forEach { (a, b, c) ->
            assertNotSame(a, b)
            assertNotSame(a, c)
        }
    }

    @Test
    fun demo_brokenImages() = runTest {
        repository.demoFails = setOf(1)
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        val seen = recordDemo(viewModel)
        viewModel.onLessonDemo()
        advanceTimeBy(1_000)
        assertEquals(listOf(0L to color(0), 166L to color(2)), demoTimes(seen))
        assertEquals(emptyList<EditorEffect>(), effects)

        repository.demoFails = setOf(0, 1, 2)
        viewModel.onLessonDemo()
        advanceTimeBy(1_000)
        assertFalse(viewModel.lesson().demoRunning)
        assertEquals(listOf<EditorEffect>(EditorEffect.LessonDemoFailed), effects)
    }

    @Test
    fun demo_again_stops() = runTest {
        val viewModel = newViewModel()
        viewModel.onLessonDemo()
        advanceTimeBy(90)
        assertNotNull(viewModel.lesson().demo)
        viewModel.onLessonDemo()
        assertFalse(viewModel.lesson().demoRunning)
        assertNull(viewModel.lesson().demo)
        advanceTimeBy(1_000)
        assertNull("it does not come back", viewModel.lesson().demo)
    }

    @Test
    fun demo_stopsPlayback() = runTest {
        val viewModel = newViewModel()
        viewModel.onPlayClick()
        assertNotNull("control", viewModel.ready().playback)
        viewModel.onLessonDemo()
        assertNull(viewModel.ready().playback)
        assertTrue(viewModel.lesson().demoRunning)
    }

    /** The bar of the frames selected (delete, copy, hold) has no button that stops the example: it closes first. */
    @Test
    fun demo_closesWhatIsOpen() = runTest {
        val viewModel = newViewModel()
        viewModel.onFrameLongPress(2)
        viewModel.onSheetOpen(EditorSheet.HOLD)
        assertNotNull("control", viewModel.ready().frameSelection)
        viewModel.onLessonDemo()
        assertNull(viewModel.ready().frameSelection)
        assertNull(viewModel.ready().sheet)
        assertTrue(viewModel.lesson().demoRunning)
        viewModel.onLessonDemo()
        viewModel.onEyedropperClick()
        viewModel.onLessonDemo()
        assertFalse(viewModel.ready().eyedropper)
    }

    @Test
    fun demo_stopsOn() = runTest {
        val ways = mapOf<String, (EditorViewModel) -> Unit>(
            "next step" to { it.onLessonNext() },
            "play" to { it.onPlayClick() },
            "frame" to { it.onFrameClick(3) },
            "tool" to { it.onToolClick(EditorTool.ERASER) },
            "tool again" to { it.onToolAgain(EditorTool.SELECT) },
            "sheet" to { it.onSheetOpen(EditorSheet.COLOR) },
            "undo" to { it.onUndoClick() },
            "redo" to { it.onRedoClick() },
            "add" to { it.onAddFrame() },
            "duplicate" to { it.onDuplicateFrame() },
            "paste" to { it.onFramesPaste() },
            "long press" to { it.onFrameLongPress(2) },
            "tour" to { it.onReplayTour() },
            "paused" to { it.onPlayStop() },
            "background" to { it.onBackground() },
            "back" to { it.onBackClick() },
        )
        ways.forEach { (name, stop) ->
            repository = lessonRepository()
            val viewModel = newViewModel()
            viewModel.onLessonDemo()
            advanceTimeBy(90)
            assertNotNull(name, viewModel.lesson().demo)
            stop(viewModel)
            assertFalse(name, viewModel.lesson().demoRunning)
            assertNull(name, viewModel.lesson().demo)
            // The animation "play" started would go on for ever.
            viewModel.onPlayStop()
        }
    }

    @Test
    fun demoOfTheStepLeft_neverShows() = runTest {
        val viewModel = newViewModel()
        val gate = CompletableDeferred<Unit>()
        repository.demoGate = gate
        viewModel.onLessonDemo()
        viewModel.onLessonNext()
        repository.demoGate = null
        gate.complete(Unit)
        advanceTimeBy(1_000)
        assertNull(viewModel.lesson().demo)
        assertFalse(viewModel.lesson().demoRunning)
        assertEquals("no second image was read", listOf(1 to 0), repository.demos)
    }

    @Test
    fun guideOfTheStepLeft_neverShows() = runTest {
        val gate = CompletableDeferred<Unit>()
        repository.guideGate = gate
        val viewModel = newViewModel()
        viewModel.onLessonNext()
        passTapGuard()
        viewModel.onLessonNext()
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf(1, 2), repository.guides)
        assertNull("step 4 has none", viewModel.lesson().guide)
    }

    @Test
    fun back_savesStepBeforeLeave() = runTest {
        val gate = CompletableDeferred<Unit>()
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        repository.stepGate = gate
        viewModel.onLessonNext()
        viewModel.onBackClick()
        runCurrent()
        assertEquals("the write of the step runs", 1, repository.stepCalls)
        assertEquals(emptyList<EditorEffect>(), effects)
        gate.complete(Unit)
        runCurrent()
        assertEquals(listOf<EditorEffect>(EditorEffect.Leave), effects)
        assertEquals(listOf(2), repository.lessonSteps)
        assertEquals(listOf(2), repository.lessonStepSaves)
    }

    @Test
    fun appStopped_comesBackAtTheStep() = runTest {
        val savedState = newState()
        val viewModel = newViewModel(savedState)
        viewModel.onLessonNext()
        viewModel.onFrameClick(3)
        viewModel.onLayerSelect(sampleLayerId(2))
        // The app is stopped here: no autosave ran.
        val again = newViewModel(savedState)
        assertEquals(2, again.lesson().step)
        assertEquals("the frame the user chose", 3, again.ready().frameIndex)
        assertEquals(sampleLayerId(2), again.ready().activeLayerId)
        // Drawn before the steps came, and the app stopped: the finger is remembered.
        val touched = newState()
        repository.lessonGate = CompletableDeferred()
        newViewModel(touched).onCanvasTouch()
        repository.lessonGate = null
        assertEquals("the user drew there", 0, newViewModel(touched).ready().frameIndex)
        assertEquals("a new opening goes to the step", SAMPLE_FRAME_INDEX, newViewModel().ready().frameIndex)
    }

    @Test
    fun stepNotWritten_triedAgain() = runTest {
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        repository.stepFailures = 1
        viewModel.onLessonNext()
        assertEquals("the screen goes on", 2, viewModel.lesson().step)
        assertEquals(emptyList<Int>(), repository.lessonSteps)
        assertEquals(SaveStatus.UNSAVED, viewModel.ready().saveStatus)
        advanceTimeBy(26_000)
        assertEquals("the next round writes it", listOf(2), repository.lessonSteps)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)

        repository.stepFailures = 2
        viewModel.onLessonNext()
        viewModel.onBackClick()
        runCurrent()
        assertEquals(listOf<EditorEffect>(EditorEffect.SaveFailed(SaveOutcome.FAILED, leaving = true)), effects)
        assertEquals(SaveStatus.FAILED, viewModel.ready().saveStatus)
        advanceTimeBy(26_000)
        assertEquals(listOf(2, 3), repository.lessonSteps)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun stepNotWritten_attemptGone_notTriedAgain() = runTest {
        val viewModel = newViewModel()
        repository.attemptGone = true
        viewModel.onLessonNext()
        advanceTimeBy(60_000)
        assertEquals(1, repository.stepCalls)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    /** The step in `project.json` fails as the other settings of the project do. */
    @Test
    fun projectStepNotSaved_triedAgain() = runTest {
        val effects = mutableListOf<EditorEffect>()
        val viewModel = newViewModel(effects = effects)
        repository.saveLessonStepOutcome = SaveOutcome.NO_SPACE
        viewModel.onLessonNext()
        viewModel.onBackClick()
        runCurrent()
        assertEquals(listOf<EditorEffect>(EditorEffect.SaveFailed(SaveOutcome.NO_SPACE, leaving = true)), effects)
        repository.saveLessonStepOutcome = SaveOutcome.SAVED
        advanceTimeBy(26_000)
        assertEquals(listOf(2, 2), repository.lessonStepSaves)
        assertEquals(SaveStatus.SAVED, viewModel.ready().saveStatus)
    }

    @Test
    fun packUnavailable_retry() = runTest {
        repository.lesson = null
        val viewModel = newViewModel()
        assertTrue(viewModel.lesson().failed)
        assertTrue(viewModel.ready().lessonCardShown)
        assertEquals("the title still has the step", 1, viewModel.lesson().step)
        viewModel.draw()
        advanceTimeBy(26_000)
        assertEquals("drawing works", 1, repository.saves.size)
        val index = viewModel.ready().frameIndex

        repository.lesson = sampleLesson()
        val gate = CompletableDeferred<Unit>()
        repository.lessonGate = gate
        viewModel.onLessonRetry()
        viewModel.onLessonRetry()
        assertTrue("the card stays while loading", viewModel.ready().lessonCardShown)
        assertTrue(viewModel.lesson().retrying)
        gate.complete(Unit)
        runCurrent()
        assertFalse(viewModel.lesson().failed)
        assertFalse(viewModel.lesson().retrying)
        // "Next step" shows where "Try again" was: the second of two taps does not reach it.
        viewModel.onLessonNext()
        assertEquals(1, viewModel.lesson().step)
        assertEquals("The fall", viewModel.lesson().title)
        assertEquals("the user drew: no jump", index, viewModel.ready().frameIndex)
        assertEquals(2, repository.lessonLoads)
    }

    @Test
    fun noAttempt_opensWithoutCard() = runTest {
        repository.attempt.value = null
        val viewModel = newViewModel()
        assertNull(viewModel.ready().lesson)
        assertFalse(viewModel.ready().exportEnabled)
        viewModel.draw()
        assertTrue(viewModel.ready().canUndo)
        assertEquals(0, repository.lessonLoads)
    }

    @Test
    fun attemptReadLate_cardShows() = runTest {
        repository.attempt.value = null
        val viewModel = newViewModel()
        repository.attempt.value = sampleAttempt(step = 2)
        runCurrent()
        assertEquals(2, viewModel.lesson().step)
        assertTrue(viewModel.ready().lessonCardShown)
    }

    @Test
    fun attemptReadLate_afterAFinger_stays() = runTest {
        val attempt = checkNotNull(repository.attempt.value)
        repository.attempt.value = null
        val viewModel = newViewModel()
        viewModel.onCanvasTouch()
        repository.attempt.value = attempt
        runCurrent()
        assertTrue(viewModel.ready().lessonCardShown)
        assertEquals(0, viewModel.ready().frameIndex)
    }

    /** Logs hold no text, id or name of the project (ADR-0019). */
    @Test
    fun logs_onlyNumbers() = runTest {
        repository = lessonRepository(step = 4)
        val viewModel = newViewModel()
        viewModel.onLessonDemo()
        advanceTimeBy(1_000)
        viewModel.onLessonNext()
        passTapGuard()
        viewModel.onLessonNext()
        runCurrent()
        val lines = logger.entries.map { it.message }.filter { it.startsWith("Lesson") }
        assertEquals(
            listOf("Lesson: step 5 of 6", "Lesson: demo", "Lesson: step 6 of 6", "Lesson: done"),
            lines,
        )
    }
}
