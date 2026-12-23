package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.editor.drawing.EditorBrushDefaults
import com.vgl.draw.animation.feature.editor.drawing.OnionFrames
import com.vgl.draw.animation.feature.editor.drawing.OnionImages
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import com.vgl.draw.animation.feature.editor.drawing.StrokePoint
import java.io.IOException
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Playback of [EditorViewModel] (plan T-035, section 4; spec editor, KB-10, KB-8): [sampleProject], 48 frames at 12
 * fps, so frame `i` (from 0) starts `i * 1000 / 12` ms after frame 1: 83, 166, ... 1000 for frame 13. The clock of
 * the [FakeSoundPlayer] is the clock of the test; the repository draws each frame in [FakeEditorRepository] with its
 * own color. Every test that starts playback stops it in `finally`: a loop left running never lets `runTest` end.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EditorPlaybackTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val repository = FakeEditorRepository().apply {
        onionImages = { OnionImages(before = pixel(), after = pixel()) }
    }
    private val flags = FakeFeatureFlags()
    private val analytics = RecordingAnalytics()
    private val logger = RecordingAppLogger()
    private val savedState = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value))
    private val brush = EditorBrushDefaults.pencil(Background.Solid(BackgroundColor.WHITE))
    private lateinit var player: FakeSoundPlayer

    private fun pixel(): Bitmap = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)

    private fun TestScope.newViewModel(
        project: Project = sampleProject(),
        handle: SavedStateHandle = savedState,
    ): Pair<EditorViewModel, List<EditorEffect>> {
        repository.project = project
        player = FakeSoundPlayer { testScheduler.currentTime }
        val viewModel = EditorViewModel(
            handle,
            repository,
            flags,
            analytics,
            logger,
            FakeSoundSource(),
            FakeVoiceRecorder(),
            player,
        )
        val effects = mutableListOf<EditorEffect>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.uiState.collect {} }
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.effects.toList(effects) }
        return viewModel to effects
    }

    private fun EditorViewModel.ready(): EditorUiState.Ready {
        val state = uiState.value
        assertTrue("expected Ready, was $state", state is EditorUiState.Ready)
        return state as EditorUiState.Ready
    }

    private fun EditorViewModel.playback(): PlaybackUi = checkNotNull(ready().playback) { "not playing" }

    /** Moves the test's clock [millis] on and runs what is due then, the frame that starts right then included. */
    private fun TestScope.advance(millis: Long) {
        advanceTimeBy(millis)
        runCurrent()
    }

    /** Runs [block] on [viewModel], then stops playback, so a loop left running cannot hold the test. */
    private fun playing(viewModel: EditorViewModel, block: () -> Unit) {
        try {
            block()
        } finally {
            if (viewModel.ready().playback != null) viewModel.onPlayStop()
        }
    }

    private fun Bitmap.color(): Int = getPixel(0, 0)

    private fun line() = Stroke(
        brush,
        listOf(StrokePoint(100f, 100f, 1f), StrokePoint(200f, 200f, 1f), StrokePoint(300f, 300f, 1f)),
    )

    private fun stopLine(): String? = logger.entries.lastOrNull { it.message.startsWith("Play: stopped") }?.message

    @Test
    fun play_fromOpenFrame_showsFirstFrame_logsEvent() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(23)
        playing(viewModel) {
            viewModel.onPlayClick()

            val playback = viewModel.playback()
            assertEquals(23, playback.frameIndex)
            assertTrue("Loop is on at first", playback.loop)
            assertEquals(FakeEditorRepository.playbackColor(23), checkNotNull(playback.image).color())
            // The frame open for drawing stays; the timeline shows the one playing.
            assertEquals(23, viewModel.ready().frameIndex)
            assertEquals(23, viewModel.ready().shownFrameIndex)
            val event = analytics.events.single { it.name == EditorViewModel.EVENT_PLAYBACK_START }
            assertEquals(mapOf("frame_count" to "48", "fps" to "12"), event.params)
            assertTrue(logger.entries.any { it.message == "Play: start frames=48 fps=12" })
        }
    }

    @Test
    fun play_eachTap_logsEvent() = runTest {
        val (viewModel, _) = newViewModel()
        playing(viewModel) {
            viewModel.onPlayClick()
            viewModel.onPlayClick()
            viewModel.onPlayClick()
        }
        // Started twice, stopped once: one event per start, none for the stop.
        assertEquals(2, analytics.events.count { it.name == EditorViewModel.EVENT_PLAYBACK_START })
    }

    @Test
    fun play_framesFollowFrameRate() = runTest {
        val (viewModel, _) = newViewModel()
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(82)
            assertEquals(0, viewModel.playback().frameIndex)
            advance(1)
            assertEquals(1, viewModel.playback().frameIndex)
            assertEquals(FakeEditorRepository.playbackColor(1), checkNotNull(viewModel.playback().image).color())
            advance(1_000 - 83)
            assertEquals(12, viewModel.playback().frameIndex)
            assertEquals(12, viewModel.ready().shownFrameIndex)
            assertEquals("the open frame does not move", 0, viewModel.ready().frameIndex)
        }
    }

    @Test
    fun play_otherFrameRate() = runTest {
        val (viewModel, _) = newViewModel(sampleProject().copy(frameRate = FrameRate.FPS_6))
        playing(viewModel) {
            viewModel.onPlayClick()
            // At 6 fps frame 2 starts at 1000 / 6 = 166 ms.
            advance(165)
            assertEquals(0, viewModel.playback().frameIndex)
            advance(1)
            assertEquals(1, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun play_heldFrame_showsItsBeats() = runTest {
        val frames = sampleProject().frames.mapIndexed { i, frame -> if (i == 1) frame.copy(hold = 3) else frame }
        val (viewModel, _) = newViewModel(sampleProject().copy(frames = frames))
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(83)
            assertEquals(1, viewModel.playback().frameIndex)
            // Three beats: frame 3 shows at 333 ms, not at 166.
            advance(332 - 83)
            assertEquals(1, viewModel.playback().frameIndex)
            advance(1)
            assertEquals(2, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun play_fromLastFrame_startsAtFirst() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(47)
        playing(viewModel) {
            viewModel.onPlayClick()
            assertEquals(0, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun loopOn_wrapsToFirstFrame() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(46)
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(166)
            assertEquals(47, viewModel.playback().frameIndex)
            advance(1)
            assertEquals(0, viewModel.playback().frameIndex)
            advance(4_000)
            assertEquals("a second wrap", 0, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun loopOff_stopsOnLastFrame() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLoopToggle()
        viewModel.onFrameClick(46)
        playing(viewModel) {
            viewModel.onPlayClick()
            assertFalse(viewModel.playback().loop)
            advance(166)
            assertEquals(47, viewModel.playback().frameIndex)
            advance(1)
            // The last frame showed its beat: playback ends there, and it is the open frame.
            assertNull(viewModel.ready().playback)
            assertEquals(47, viewModel.ready().frameIndex)
            assertEquals(listOf("stopAll", "release"), player.events.takeLast(2))
        }
    }

    @Test
    fun loopTurnedOff_whilePlaying_endsAtEndOfPass() = runTest {
        val (viewModel, _) = newViewModel()
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(5_000)
            assertEquals("second pass, frame 13", 12, viewModel.playback().frameIndex)
            viewModel.onLoopToggle()
            assertFalse(viewModel.playback().loop)
            advance(2_999)
            assertEquals(47, viewModel.playback().frameIndex)
            advance(1)
            assertNull(viewModel.ready().playback)
            assertEquals(47, viewModel.ready().frameIndex)
        }
    }

    @Test
    fun loopTurnedOn_whilePlaying_goesOn() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLoopToggle()
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(3_000)
            viewModel.onLoopToggle()
            advance(1_500)
            assertEquals(6, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun loop_keptInSavedState() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onLoopToggle()
        assertEquals(false, savedState.get<Boolean>(EditorViewModel.KEY_LOOP))

        // Control: on again, kept on.
        viewModel.onLoopToggle()
        assertEquals(true, savedState.get<Boolean>(EditorViewModel.KEY_LOOP))
        viewModel.onLoopToggle()
        val (recreated, _) = newViewModel()
        playing(recreated) {
            recreated.onPlayClick()
            assertFalse(recreated.playback().loop)
        }
    }

    @Test
    fun stop_shownFrameBecomesOpen() = runTest {
        val (viewModel, _) = newViewModel()
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(1_000)
            val reads = repository.rendered.size
            viewModel.onPlayClick()

            assertNull(viewModel.ready().playback)
            assertEquals(12, viewModel.ready().frameIndex)
            assertEquals(12, repository.rendered.drop(reads).single())
            assertEquals(sampleFrameId(13).value, savedState.get<String>(EditorViewModel.KEY_FRAME))
            assertTrue(logger.entries.any { it.message.startsWith("Play: stopped frames=13 onTime=13") })
        }
    }

    @Test
    fun onionShown_falseWhilePlaying() {
        val onion = OnionImages(before = pixel(), after = pixel())
        val drawing = readyState(project = sampleProject(onionEnabled = true)).copy(onion = onion)
        assertTrue(drawing.onionShown)
        assertFalse(drawing.copy(playback = PlaybackUi(frameIndex = 3, image = null, loop = true)).onionShown)
    }

    @Test
    fun onion_notShownWhilePlaying_backAfterStop() = runTest {
        val (viewModel, _) = newViewModel()
        assertTrue(viewModel.ready().onionShown)
        playing(viewModel) {
            viewModel.onPlayClick()
            assertFalse(viewModel.ready().onionShown)
            advance(1_000)
            assertFalse(viewModel.ready().onionShown)

            viewModel.onPlayClick()
            // Frame 13 opens with its own onion skin.
            assertTrue(viewModel.ready().onionShown)
            assertEquals(OnionFrames(listOf(11, 10), listOf(13)), repository.onionLoads.last().frames)
        }
    }

    @Test
    fun play_takesStrokesNotSaved() = runTest {
        val (viewModel, _) = newViewModel()
        repository.holdPack()
        viewModel.onStroke(sampleFrameId(1), line())
        viewModel.onFrameClick(1)
        viewModel.onStroke(sampleFrameId(2), line())
        playing(viewModel) {
            viewModel.onPlayClick()
            // Frame 1 is still being packed: its strokes would be missing.
            assertTrue(repository.playbackOpens.isEmpty())

            repository.releasePack()
            val open = repository.playbackOpens.single()
            assertEquals(setOf(repository.project!!.layers.single().id), open.edited[sampleFrameId(1)])
            // The open frame is drawn as it is in memory.
            assertEquals(setOf(sampleFrameId(2)), open.inMemory)
        }
    }

    @Test
    fun sounds_startInStepWithFrames() = runTest {
        val (viewModel, _) = newViewModel(sampleProject(sounds = designSounds()))
        playing(viewModel) {
            viewModel.onPlayClick()
            val start = testScheduler.currentTime
            assertEquals(listOf(FakeSoundPlayer.Play(sampleMusic().id, 0, start)), player.plays)

            advance(583)
            // "Voice 1" at frame 8 (583 ms), "Boing" at frame 12 (916 ms), each from its start.
            assertEquals(FakeSoundPlayer.Play(sampleVoice().id, 0, start + 583), player.plays.last())
            advance(916 - 583)
            assertEquals(FakeSoundPlayer.Play(sampleEffect().id, 0, start + 916), player.plays.last())
            assertEquals(3, player.plays.size)
        }
    }

    @Test
    fun sounds_fromOpenFrame_startMidway() = runTest {
        val (viewModel, _) = newViewModel(sampleProject(sounds = designSounds()))
        viewModel.onFrameClick(12)
        playing(viewModel) {
            viewModel.onPlayClick()
            val start = testScheduler.currentTime
            assertEquals(
                listOf(
                    FakeSoundPlayer.Play(sampleMusic().id, 1_000, start),
                    FakeSoundPlayer.Play(sampleVoice().id, 417, start),
                    FakeSoundPlayer.Play(sampleEffect().id, 84, start),
                ),
                player.plays,
            )
        }
    }

    @Test
    fun sounds_restartWhenLoopWraps() = runTest {
        val (viewModel, _) = newViewModel(sampleProject(sounds = listOf(sampleMusic())))
        viewModel.onFrameClick(46)
        playing(viewModel) {
            viewModel.onPlayClick()
            assertEquals(3_833L, player.plays.single().fromMillis)
            val before = player.events.size
            advance(167)
            // Back on frame 1: the sounds stop, then play from the start again.
            assertEquals(listOf("stopAll", "play"), player.events.drop(before))
            assertEquals(0L, player.plays.last().fromMillis)
        }
    }

    @Test
    fun sounds_loadedOnce_beforeTheClockStarts() = runTest {
        val (viewModel, _) = newViewModel(sampleProject(sounds = listOf(sampleMusic())))
        player.holdLoad()
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(500)
            // Not started while the sounds are read: the first frame waits with them.
            assertTrue(player.plays.isEmpty())
            assertEquals(0, viewModel.playback().frameIndex)

            player.releaseLoad()
            assertEquals(1, player.loads)
            assertEquals(0L, player.plays.single().fromMillis)
            advance(83)
            assertEquals(1, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun stop_stopsAndReleasesSounds() = runTest {
        val (viewModel, _) = newViewModel(sampleProject(sounds = designSounds()))
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(1_000)
            viewModel.onPlayClick()
            assertEquals(listOf("stopAll", "release"), player.events.takeLast(2))
            // Nothing plays any more once stopped.
            val after = player.events.size
            advance(5_000)
            assertEquals(after, player.events.size)
        }
    }

    @Test
    fun actionsWhilePlaying_stopItFirst() = runTest {
        // The same type as the lists of EditorSelectionTest (receiver, not parameter): with `(EditorViewModel) -> Unit`
        // here, the Kotlin compiler of the project stops resolving `viewModel.end()` there.
        val actions = listOf<Pair<String, EditorViewModel.() -> Unit>>(
            "play again" to { onPlayClick() },
            "back of the device" to { onPlayStop() },
            "frame" to { onFrameClick(5) },
            "add frame" to { onAddFrame() },
            "duplicate frame" to { onDuplicateFrame() },
            "long press" to { onFrameLongPress(3) },
            "undo" to { onUndoClick() },
            "redo" to { onRedoClick() },
            "frame rate chip" to { onSheetOpen(EditorSheet.FRAME_RATE) },
            "export" to { onExportClick() },
            "back of the top bar" to { onBackClick() },
            "background" to { onBackground() },
            "rotation" to { onBackground(changingConfigurations = true) },
        )
        for ((name, action) in actions) {
            val (viewModel, _) = newViewModel()
            playing(viewModel) {
                viewModel.onPlayClick()
                advance(500)
                assertNotNull(name, viewModel.ready().playback)

                viewModel.action()
                assertNull("$name stops playback", viewModel.ready().playback)
                assertEquals(name, "release", player.events.last())
            }
        }
    }

    @Test
    fun screenLeft_whilePlaying_releasesSounds_drawsNoMore() = runTest {
        val (built, _) = newViewModel(sampleProject(sounds = designSounds()))
        val store = ViewModelStore()
        val factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = built as T
        }
        val viewModel = ViewModelProvider(store, factory)[EditorViewModel::class.java]
        try {
            viewModel.onPlayClick()
            advance(500)
            assertNotNull(viewModel.ready().playback)
        } finally {
            // The screen is left for good: the view model is cleared, as by the shell.
            store.clear()
        }
        assertEquals("release", player.events.last())
        val draws = repository.playbackDraws.size
        val events = player.events.size
        advance(5_000)
        assertEquals("no frame drawn after", draws, repository.playbackDraws.size)
        assertEquals("no sound after", events, player.events.size)
    }

    @Test
    fun frameTapWhilePlaying_opensThatFrame() = runTest {
        val (viewModel, _) = newViewModel()
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(1_000)
            assertEquals(12, viewModel.playback().frameIndex)
            viewModel.onFrameClick(30)
            assertNull(viewModel.ready().playback)
            assertEquals(30, viewModel.ready().frameIndex)
        }
    }

    @Test
    fun stopThenPlay_whileFirstStillOpening_onlySecondShows() = runTest {
        val (viewModel, _) = newViewModel()
        repository.holdPlaybackOpen()
        playing(viewModel) {
            viewModel.onPlayClick()
            // Stopped while its frames are still being opened, then started again from frame 6.
            viewModel.onPlayClick()
            viewModel.onFrameClick(5)
            viewModel.onPlayClick()
            assertEquals(2, repository.playbackOpens.size)

            repository.releasePlaybackOpen(1)
            assertEquals(5, viewModel.playback().frameIndex)
            // The first one comes back late: it shows nothing and lets its frames go.
            repository.releasePlaybackOpen(0)
            assertEquals(5, viewModel.playback().frameIndex)
            assertEquals(FakeEditorRepository.playbackColor(5), checkNotNull(viewModel.playback().image).color())
            assertEquals(listOf(5), repository.playbackDraws.distinct().take(1))
            assertFalse("frame 1 never drawn", 0 in repository.playbackDraws)
            // Frame 7 starts 84 ms after frame 6 (500 - 416 ms of the project).
            advance(83)
            assertEquals(5, viewModel.playback().frameIndex)
            advance(1)
            assertEquals(6, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun slowFrames_neverDrawIntoAnImageStillOnScreen() = runTest {
        // Late frames: two images can show a few milliseconds apart. An image drawn into must not be one of the four
        // shown last (the one on screen and three before it, plan T-035, section 3.1), or the screen could draw it
        // half drawn.
        repository.playbackDrawMillis = 120
        val (viewModel, _) = newViewModel()
        val shown = mutableListOf<Int>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.uiState.collect { state ->
                val image = (state as? EditorUiState.Ready)?.playback?.image ?: return@collect
                val id = System.identityHashCode(image)
                if (shown.lastOrNull() != id) shown += id
            }
        }
        val reused = mutableListOf<Int>()
        repository.onPlaybackDraw = { id -> if (id in shown.takeLast(4)) reused += shown.size }
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(120)
            advance(6_000)
        }
        assertTrue("images were shown: ${shown.size}", shown.size > 20)
        assertTrue("drawn into an image among the 4 shown last, after image $reused", reused.isEmpty())
    }

    @Test
    fun slowFrames_skipped_soundsInStep_countedLate() = runTest {
        repository.playbackDrawMillis = 120
        val (viewModel, _) = newViewModel(sampleProject(sounds = designSounds()))
        playing(viewModel) {
            viewModel.onPlayClick()
            // The first frame takes its 120 ms before the clock starts.
            advance(120)
            val start = player.plays.first().atMillis
            advance(1_000)
            // A frame a beat late shows later or not at all; the sounds keep the time of the frames.
            assertEquals(FakeSoundPlayer.Play(sampleVoice().id, 0, start + 583), player.plays[1])
            assertEquals(FakeSoundPlayer.Play(sampleEffect().id, 0, start + 916), player.plays[2])
            // Frame 13 is due; the one shown is at most two draws behind, never stuck.
            assertTrue("was ${viewModel.playback().frameIndex}", viewModel.playback().frameIndex in 9..12)
        }
        val line = checkNotNull(stopLine())
        val (frames, onTime) = Regex("frames=(\\d+) onTime=(\\d+)").find(line)!!.destructured
        assertTrue(line, onTime.toInt() < frames.toInt())
    }

    @Test
    fun twoHundredFrames_drawnWithinTheBeat_allOnTime() = runTest {
        // 200 frames x 5 layers at 12 fps, a frame drawn in 70 ms: three passes, every frame on its beat.
        repository.playbackDrawMillis = 70
        val (viewModel, _) = newViewModel(sampleLayersProject(frames = 200, extraLayers = 1))
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(70)
            advance(49_990)
            assertEquals(199, viewModel.playback().frameIndex)
        }
        assertEquals("Play: stopped frames=600 onTime=600", stopLine())
        // Control: drawn in 100 ms, frames are late.
        repository.playbackDrawMillis = 100
        val (slow, _) = newViewModel(sampleLayersProject(frames = 200, extraLayers = 1))
        playing(slow) {
            slow.onPlayClick()
            advance(100)
            advance(49_990)
        }
        val (frames, onTime) = Regex("frames=(\\d+) onTime=(\\d+)").find(checkNotNull(stopLine()))!!.destructured
        assertEquals(600, frames.toInt())
        assertTrue(onTime.toInt() < 570)
    }

    @Test
    fun openFails_stopsAndSays() = runTest {
        repository.playbackFails = IOException("unreadable")
        val (viewModel, effects) = newViewModel()
        playing(viewModel) {
            viewModel.onPlayClick()
            assertNull(viewModel.ready().playback)
            assertEquals(EditorEffect.PlaybackFailed, effects.last())
            assertTrue(logger.entries.any { it.message == "Play: failed IOException" })
        }
    }

    @Test
    fun drawFails_stopsOnShownFrame() = runTest {
        repository.playbackDrawFails = setOf(4)
        val (viewModel, effects) = newViewModel()
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(1_000)
            assertNull(viewModel.ready().playback)
            assertEquals(EditorEffect.PlaybackFailed, effects.last())
            assertTrue(viewModel.ready().frameIndex in 1..3)
            assertEquals(listOf("stopAll", "release"), player.events.takeLast(2))
        }
    }

    @Test
    fun oneFrame_playsItself() = runTest {
        val (viewModel, _) = newViewModel(sampleProject(frameCount = 1))
        playing(viewModel) {
            viewModel.onPlayClick()
            advance(500)
            assertEquals(0, viewModel.playback().frameIndex)
        }
    }

    @Test
    fun playWhileDuplicating_playsTheNewFrames_stopOpensTheFrameShown() = runTest {
        val (viewModel, _) = newViewModel()
        viewModel.onFrameClick(4)
        repository.holdReadCells()
        viewModel.onDuplicateFrame()
        playing(viewModel) {
            viewModel.onPlayClick()
            // Control: the copy is still being made, so nothing plays the frames as they were before it.
            assertEquals(48, viewModel.ready().project.frames.size)
            assertTrue(repository.playbackOpens.isEmpty())

            repository.releaseReadCells()
            runCurrent()
            val frames = viewModel.ready().project.frames.map { it.id }
            assertEquals(49, frames.size)
            assertEquals("the frames played", frames, repository.playbackOpens.single().frames)
            assertEquals(
                "49",
                analytics.events.last {
                    it.name == EditorViewModel.EVENT_PLAYBACK_START
                }.params["frame_count"],
            )

            advance(500)
            val shown = viewModel.playback().frameIndex
            assertEquals("the copy opened, then six beats", 11, shown)
            viewModel.onPlayStop()
            assertEquals(shown, viewModel.ready().frameIndex)
            assertEquals(frames[shown].value, savedState.get<String>(EditorViewModel.KEY_FRAME))
        }
    }

    @Test
    fun playWaitingForFrames_stoppedMeanwhile_neverPlays() = runTest {
        val stops = listOf<Pair<String, EditorViewModel.() -> Unit>>(
            "the app leaves the front" to { onBackground() },
            "play tapped again" to { onPlayClick() },
            "Export" to { onExportClick() },
            "a frame tapped" to { onFrameClick(7) },
        )
        stops.forEach { (name, stop) ->
            val opens = repository.playbackOpens.size
            val (viewModel, _) = newViewModel(handle = SavedStateHandle(mapOf("projectId" to SAMPLE_PROJECT_ID.value)))
            repository.holdReadCells()
            viewModel.onDuplicateFrame()
            playing(viewModel) {
                viewModel.onPlayClick()
                viewModel.stop()
                repository.releaseReadCells()
                advance(1_000)
                assertEquals("$name: the copy was made", 49, viewModel.ready().project.frames.size)
                assertNull(name, viewModel.ready().playback)
                assertEquals(name, opens, repository.playbackOpens.size)
                assertTrue(name, player.plays.isEmpty())

                // Control: play still works afterwards.
                viewModel.onPlayClick()
                assertNotNull("$name: plays again", viewModel.ready().playback)
            }
        }
    }
}
