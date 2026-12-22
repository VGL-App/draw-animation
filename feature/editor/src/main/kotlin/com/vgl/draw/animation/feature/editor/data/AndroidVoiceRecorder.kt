package com.vgl.draw.animation.feature.editor.data

import android.content.Context
import android.media.MediaRecorder
import android.os.SystemClock
import com.vgl.draw.animation.core.logging.AppLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** The [VoiceRecorder] of the device. */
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
        { error("not yet") },
    )

    override fun start(onLimit: () -> Unit): Boolean = false

    override suspend fun stop(): RecordedVoice? = null

    override fun cancel() = Unit
}
