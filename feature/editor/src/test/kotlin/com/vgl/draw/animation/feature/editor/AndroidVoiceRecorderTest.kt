package com.vgl.draw.animation.feature.editor

import android.content.Context
import android.media.MediaRecorder
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.logging.RecordingAppLogger
import com.vgl.draw.animation.feature.editor.data.AndroidVoiceRecorder
import com.vgl.draw.animation.feature.editor.data.VoiceRecorder
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowMediaRecorder

/**
 * [AndroidVoiceRecorder] on Robolectric's [ShadowMediaRecorder] (plan T-032, section 4): how the recorder is set, the
 * file of the recording read and then deleted, a stop with nothing recorded, and a recorder that fails to start.
 * Robolectric writes no sound: a test writes the bytes where the recorder would.
 */
@RunWith(AndroidJUnit4::class)
class AndroidVoiceRecorderTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val made = mutableListOf<MediaRecorder>()
    private var clock = 1_000L
    private val logger = RecordingAppLogger()

    /** What the recorder was told to call with its info, as the platform calls it at the limit. */
    private var infoListener: MediaRecorder.OnInfoListener? = null

    /** While set, [MediaRecorder.stop] throws, as it does once the recorder stopped by itself at the limit. */
    private var stopThrows = false

    private fun recorder(fail: Boolean = false) = AndroidVoiceRecorder(
        context = context,
        logger = logger,
        elapsedMillis = { clock },
        newRecorder = {
            // The constructor of every API level; the one with a Context needs API 31.
            @Suppress("DEPRECATION")
            object : MediaRecorder() {
                override fun start() {
                    if (fail) throw IllegalStateException("microphone busy")
                    super.start()
                }

                override fun stop() {
                    if (stopThrows) throw RuntimeException("stop failed")
                    super.stop()
                }

                override fun setOnInfoListener(listener: OnInfoListener?) {
                    infoListener = listener
                    super.setOnInfoListener(listener)
                }
            }.also { made += it }
        },
    )

    private fun shadow(): ShadowMediaRecorder = shadowOf(made.single())

    private fun voiceFiles(): List<File> = File(context.cacheDir, "voice").listFiles().orEmpty().toList()

    @Test
    fun start_setsTheRecorder() {
        val recorder = recorder()
        assertTrue(recorder.start {})
        val shadow = shadow()
        assertEquals(MediaRecorder.AudioSource.MIC, shadow.audioSource)
        assertEquals(MediaRecorder.OutputFormat.MPEG_4, shadow.outputFormat)
        assertEquals(MediaRecorder.AudioEncoder.AAC, shadow.audioEncoder)
        assertEquals(VoiceRecorder.MAX_MILLIS, shadow.maxDuration)
        val path = checkNotNull(shadow.outputPath)
        assertTrue(path, path.startsWith(File(context.cacheDir, "voice").path) && path.endsWith(".m4a"))
        assertEquals(ShadowMediaRecorder.STATE_RECORDING, shadow.state)
        recorder.cancel()
    }

    @Test
    fun stop_returnsTheFile_thenDeletesIt() = runTest {
        val recorder = recorder()
        assertTrue(recorder.start {})
        File(checkNotNull(shadow().outputPath)).writeBytes(byteArrayOf(1, 2, 3))
        clock += 2_400L

        val voice = recorder.stop()

        assertNotNull(voice)
        assertArrayEquals(byteArrayOf(1, 2, 3), voice!!.bytes)
        assertEquals(2_400L, voice.durationMillis)
        assertTrue("the file of the recording is gone", voiceFiles().isEmpty())
    }

    @Test
    fun stop_nothingRecorded_isNull() = runTest {
        val recorder = recorder()
        assertTrue(recorder.start {})
        // Control: nothing was written where the recorder records.
        assertNull(recorder.stop())
        assertTrue(voiceFiles().isEmpty())
        assertNull("a second stop has nothing to stop", recorder.stop())
    }

    @Test
    fun start_fails_isFalse_noFileLeft_logsTheKindOfError() {
        val recorder = recorder(fail = true)
        assertFalse(recorder.start {})
        assertTrue(voiceFiles().isEmpty())
        // The kind of error only, never a path (ADR-0019).
        assertEquals(listOf("Voice not started: IllegalStateException"), logger.entries.map { it.message })
    }

    @Test
    fun stop_atTheLimit_recorderThrows_keepsTheRecording() = runTest {
        val recorder = recorder()
        var limits = 0
        assertTrue(recorder.start { limits++ })
        File(checkNotNull(shadow().outputPath)).writeBytes(byteArrayOf(5, 6))
        // The platform stops by itself at 5 minutes and says so; its stop() then throws.
        checkNotNull(infoListener).onInfo(made.single(), MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED, 0)
        assertEquals(1, limits)
        stopThrows = true
        clock += VoiceRecorder.MAX_MILLIS

        val voice = recorder.stop()

        assertNotNull("the 5 minutes are kept, not dropped as too short", voice)
        assertArrayEquals(byteArrayOf(5, 6), voice!!.bytes)
        assertTrue(voiceFiles().isEmpty())
    }

    @Test
    fun stop_atTheLimit_beforeItsInfo_keepsTheRecording() = runTest {
        // "Stop" right when the platform stops by itself, before its info arrives: the length says it is the limit.
        val recorder = recorder()
        assertTrue(recorder.start {})
        File(checkNotNull(shadow().outputPath)).writeBytes(byteArrayOf(7, 8))
        stopThrows = true
        clock += VoiceRecorder.MAX_MILLIS - 500L
        val voice = recorder.stop()
        assertNotNull("a recording of the full length is kept", voice)
        assertArrayEquals(byteArrayOf(7, 8), voice!!.bytes)
    }

    @Test
    fun limitOfOneRecording_doesNotKeepTheNextShortOne() = runTest {
        // The mark of the limit belongs to one recording: the next one, too short, is still dropped.
        val recorder = recorder()
        assertTrue(recorder.start {})
        File(checkNotNull(shadow().outputPath)).writeBytes(byteArrayOf(1))
        checkNotNull(infoListener).onInfo(made.last(), MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED, 0)
        assertNotNull(recorder.stop())
        assertTrue(recorder.start {})
        File(checkNotNull(shadowOf(made.last()).outputPath)).writeBytes(byteArrayOf(2))
        stopThrows = true
        assertNull(recorder.stop())
    }

    @Test
    fun stop_throwsBeforeTheLimit_isNull() = runTest {
        // Control: the same failing stop() without the limit is a recording too short to keep.
        val recorder = recorder()
        assertTrue(recorder.start {})
        File(checkNotNull(shadow().outputPath)).writeBytes(byteArrayOf(5, 6))
        stopThrows = true
        assertNull(recorder.stop())
        assertTrue(voiceFiles().isEmpty())
    }

    @Test
    fun cancel_dropsTheFile() {
        val recorder = recorder()
        assertTrue(recorder.start {})
        File(checkNotNull(shadow().outputPath)).writeBytes(byteArrayOf(1))
        recorder.cancel()
        assertTrue(voiceFiles().isEmpty())
        // Never throws, also with nothing to cancel.
        recorder.cancel()
    }
}
