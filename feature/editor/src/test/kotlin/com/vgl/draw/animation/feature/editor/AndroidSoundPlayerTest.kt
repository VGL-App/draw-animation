package com.vgl.draw.animation.feature.editor

import android.media.MediaPlayer
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.LogLevel
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.storage.ProjectFile
import com.vgl.draw.animation.core.project.storage.ProjectImport
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.editor.data.AndroidSoundPlayer
import java.io.IOException
import java.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowMediaPlayer.MediaInfo
import org.robolectric.shadows.ShadowMediaPlayer.State
import org.robolectric.shadows.ShadowSystemClock

/**
 * [AndroidSoundPlayer] on Robolectric's [ShadowMediaPlayer] (plan T-035, section 4): one player per sound read from
 * the project, started where it is asked, stopped, let go. Robolectric decodes no sound: every source is a sound of
 * [SOUND_MILLIS], unless a test says otherwise.
 */
@RunWith(AndroidJUnit4::class)
class AndroidSoundPlayerTest {
    private val store = SoundStore()
    private val logger = RecordingAppLogger()
    private val made = mutableListOf<MediaPlayer>()
    private val player = AndroidSoundPlayer(store, logger) { MediaPlayer().also { made += it } }

    private val music = sampleMusic()
    private val voice = sampleVoice()
    private val effect = sampleEffect()

    @Before
    fun everySourceIsASound() {
        ShadowMediaPlayer.setMediaInfoProvider { MediaInfo(SOUND_MILLIS, 0) }
    }

    @After
    fun reset() {
        ShadowMediaPlayer.resetStaticState()
    }

    private fun put(vararg clips: SoundClip) {
        clips.forEach { store.files[ProjectFile.Sound(it.id, it.fileExtension)] = byteArrayOf(1, 2, 3) }
    }

    private fun MediaPlayer.state(): State = shadowOf(this).state

    @Test
    fun load_preparesEachSoundFound() = runTest {
        put(music, voice)
        val loaded = player.load(SAMPLE_PROJECT_ID, listOf(music, voice, effect))
        // The effect has no file: left out, the others ready.
        assertEquals(setOf(music.id, voice.id), loaded)
        assertEquals(2, made.size)
        assertTrue(made.all { it.state() == State.PREPARED })
        assertEquals(
            listOf(
                ProjectFile.Sound(music.id, "mp3"),
                ProjectFile.Sound(voice.id, "m4a"),
                ProjectFile.Sound(effect.id, "m4a"),
            ),
            store.reads,
        )
    }

    @Test
    fun play_startsFromWhereAsked() = runTest {
        put(music, voice)
        player.load(SAMPLE_PROJECT_ID, listOf(music, voice))
        player.play(music.id, 1_000)
        // The shadow ends a seek on the main looper, as the platform calls back.
        ShadowLooper.idleMainLooper()
        val (musicPlayer, voicePlayer) = made
        assertEquals(State.STARTED, musicPlayer.state())
        assertEquals(1_000, shadowOf(musicPlayer).currentPositionRaw)
        assertEquals(State.PREPARED, voicePlayer.state())
    }

    @Test
    fun play_notLoaded_doesNothing() = runTest {
        put(music)
        player.load(SAMPLE_PROJECT_ID, listOf(music))
        player.play(voice.id, 0)
        assertEquals(State.PREPARED, made.single().state())
    }

    @Test
    fun stopAll_pausesAndRewinds_playAgainFromStart() = runTest {
        put(music, voice)
        player.load(SAMPLE_PROJECT_ID, listOf(music, voice))
        player.play(music.id, 1_000)
        ShadowLooper.idleMainLooper()
        player.stopAll()
        ShadowLooper.idleMainLooper()
        val musicPlayer = made.first()
        assertEquals(State.PAUSED, musicPlayer.state())
        assertEquals(0, shadowOf(musicPlayer).currentPositionRaw)
        // A sound never started stays as it is.
        assertEquals(State.PREPARED, made[1].state())

        player.play(music.id, 0)
        assertEquals(State.STARTED, musicPlayer.state())
    }

    @Test
    fun release_letsEveryPlayerGo() = runTest {
        put(music, voice)
        player.load(SAMPLE_PROJECT_ID, listOf(music, voice))
        player.play(music.id, 0)
        assertEquals(2, made.size)
        player.release()
        assertTrue(made.all { it.state() == State.END })
        // Nothing left to play.
        player.play(music.id, 0)
        assertTrue(made.all { it.state() == State.END })
    }

    @Test
    fun loadAgain_letsTheSoundsBeforeGo() = runTest {
        put(music, voice)
        player.load(SAMPLE_PROJECT_ID, listOf(music))
        val first = made.single()
        player.load(SAMPLE_PROJECT_ID, listOf(voice))
        assertEquals(State.END, first.state())
        assertEquals(State.PREPARED, made.last().state())
    }

    @Test
    fun releaseWhileLoading_keepsNothing() = runTest {
        put(music)
        store.gate = CompletableDeferred()
        val loading = async { player.load(SAMPLE_PROJECT_ID, listOf(music)) }
        // The real clock: the read runs on a thread of Dispatchers.IO.
        withContext(Dispatchers.Default) { withTimeout(READ_WAIT_MILLIS) { store.readStarted.await() } }
        player.release()
        store.gate?.complete(Unit)
        // The load came back after playback stopped: the sound it made is let go, never played.
        assertEquals(emptySet<Any>(), loading.await())
        assertTrue(made.all { it.state() == State.END })
        player.play(music.id, 0)
        assertTrue(made.all { it.state() == State.END })
    }

    @Test
    fun unreadableOrUnplayable_leftOut_logsKindOnly() = runTest {
        put(voice)
        store.failing = setOf(ProjectFile.Sound(music.id, "mp3"))
        ShadowMediaPlayer.setMediaInfoProvider { source ->
            if (made.size == 1) null else MediaInfo(SOUND_MILLIS, 0)
        }
        val loaded = player.load(SAMPLE_PROJECT_ID, listOf(music, voice))
        assertEquals(emptySet<Any>(), loaded)
        val warnings = logger.entries.filter { it.level == LogLevel.WARN }.map { it.message }
        assertTrue("was $warnings", warnings.contains("Sound not loaded: IOException"))
        assertTrue("was $warnings", warnings.size == 2 && warnings.all { it.startsWith("Sound not loaded: ") })
        // A player that could not be made ready is let go.
        assertTrue(made.all { it.state() == State.END })
    }

    @Test
    fun elapsedMillis_isUptime() {
        val before = player.elapsedMillis()
        assertEquals(SystemClock.uptimeMillis(), before)
        ShadowSystemClock.advanceBy(Duration.ofMillis(250))
        assertEquals(before + 250, player.elapsedMillis())
    }

    /** The sound files of a project in memory; [failing] files throw; while [gate] is set, every read waits for it. */
    private class SoundStore : ProjectStore {
        val files = mutableMapOf<ProjectFile, ByteArray>()
        val reads = mutableListOf<ProjectFile>()
        var failing: Set<ProjectFile> = emptySet()
        var gate: CompletableDeferred<Unit>? = null
        val readStarted = CompletableDeferred<Unit>()

        override suspend fun readFile(id: ProjectId, file: ProjectFile): ByteArray? {
            reads += file
            readStarted.complete(Unit)
            gate?.await()
            if (file in failing) throw IOException("unreadable")
            return files[file]
        }

        override suspend fun ids(): List<ProjectId> = error("not read")

        override suspend fun read(id: ProjectId): ProjectReadResult = error("not read")

        override suspend fun write(project: Project) = error("never written")

        override suspend fun writeFile(id: ProjectId, file: ProjectFile, bytes: ByteArray) = error("never written")

        override suspend fun deleteFile(id: ProjectId, file: ProjectFile) = error("never written")

        override suspend fun delete(id: ProjectId) = error("never written")

        override suspend fun deleteIncomplete(): Int = error("never written")

        override suspend fun beginImport(): ProjectImport = error("never written")

        override suspend fun deleteAbandonedImports(): Int = error("never written")
    }

    private companion object {
        const val SOUND_MILLIS = 4_000
        const val READ_WAIT_MILLIS = 5_000L
    }
}
