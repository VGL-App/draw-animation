package com.vgl.draw.animation.feature.editor.data

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import com.vgl.draw.animation.core.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The [VoiceRecorder] of the device: [MediaRecorder] from the microphone into `cacheDir/voice/<uuid>.m4a` (MPEG-4,
 * AAC, 44.1 kHz, 96 kbps), at most [VoiceRecorder.MAX_MILLIS]. The file is read whole once stopped, then deleted; a
 * file left by a recording that was cut (the app was killed) is deleted at the next start. The duration is measured
 * with [elapsedMillis] from the start to the stop. [newRecorder] makes the recorder, so tests use Robolectric's.
 */
internal class AndroidVoiceRecorder(
    private val context: Context,
    private val logger: AppLogger,
    private val elapsedMillis: () -> Long,
    private val newRecorder: () -> MediaRecorder,
) : VoiceRecorder {
    @Inject constructor(@ApplicationContext context: Context, logger: AppLogger) : this(
        context,
        logger,
        SystemClock::elapsedRealtime,
        { platformRecorder(context) },
    )

    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    /** The recording reached [VoiceRecorder.MAX_MILLIS] and the platform stopped it by itself. */
    private var limitReached = false

    override fun start(onLimit: () -> Unit): Boolean {
        if (recorder != null) return false
        val folder = File(context.cacheDir, FOLDER)
        // Recordings cut before they were read are of nobody now.
        folder.listFiles().orEmpty().forEach { it.delete() }
        if (!folder.isDirectory && !folder.mkdirs()) return false
        val target = File(folder, "${UUID.randomUUID()}.m4a")
        val made = newRecorder()
        return try {
            made.setAudioSource(MediaRecorder.AudioSource.MIC)
            made.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            made.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            made.setAudioSamplingRate(SAMPLE_RATE)
            made.setAudioEncodingBitRate(BIT_RATE)
            made.setMaxDuration(VoiceRecorder.MAX_MILLIS)
            made.setOutputFile(target.path)
            made.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    // The platform stopped by itself: the file is whole, even if stop() throws now.
                    limitReached = true
                    onLimit()
                }
            }
            made.prepare()
            made.start()
            recorder = made
            file = target
            limitReached = false
            startedAt = elapsedMillis()
            true
        } catch (e: IOException) {
            dropFailed(made, target, e)
        } catch (e: RuntimeException) {
            // IllegalStateException and the RuntimeException of a busy microphone.
            dropFailed(made, target, e)
        }
    }

    override suspend fun stop(): RecordedVoice? {
        val running = recorder ?: return null
        val target = file
        recorder = null
        file = null
        val duration = elapsedMillis() - startedAt
        // At the limit, by its info or by the length when "Stop" came first (plan T-032, review): the mark is of
        // this recording only.
        val atLimit = limitReached || duration >= VoiceRecorder.MAX_MILLIS - LIMIT_MARGIN_MILLIS
        limitReached = false
        val stopped = try {
            running.stop()
            true
        } catch (e: RuntimeException) {
            // Thrown when nothing was recorded yet: too short to keep. At the limit the platform already stopped and
            // finished the file, so it is kept (plan T-032, review, point 3).
            if (!atLimit) logger.warn(TAG, "Voice too short: ${e.javaClass.simpleName}")
            atLimit
        } finally {
            running.release()
        }
        return withContext(Dispatchers.IO) {
            try {
                val bytes = target?.takeIf { stopped && it.isFile }?.readBytes()?.takeIf { it.isNotEmpty() }
                bytes?.let { RecordedVoice(it, duration) }
            } catch (e: IOException) {
                null
            } finally {
                target?.delete()
            }
        }
    }

    override fun cancel() {
        val running = recorder ?: return
        recorder = null
        limitReached = false
        try {
            running.stop()
        } catch (e: RuntimeException) {
            // Nothing recorded yet; dropped all the same.
        } finally {
            running.release()
        }
        file?.delete()
        file = null
    }

    /** The microphone did not start: the kind of error is logged, never the path (ADR-0019). */
    private fun dropFailed(made: MediaRecorder, target: File, error: Exception): Boolean {
        logger.warn(TAG, "Voice not started: ${error.javaClass.simpleName}")
        made.release()
        target.delete()
        return false
    }

    private companion object {
        const val TAG = "Editor"

        /** A recording this close to [VoiceRecorder.MAX_MILLIS] is at the limit, its info come or not. */
        const val LIMIT_MARGIN_MILLIS = 1_000
        const val FOLDER = "voice"
        const val SAMPLE_RATE = 44_100
        const val BIT_RATE = 96_000

        fun platformRecorder(context: Context): MediaRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(context)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }
    }
}
