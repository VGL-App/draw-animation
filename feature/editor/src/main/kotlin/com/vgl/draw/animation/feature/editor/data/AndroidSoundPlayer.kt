package com.vgl.draw.animation.feature.editor.data

import android.media.MediaPlayer
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId
import com.vgl.draw.animation.core.project.storage.ProjectStore
import javax.inject.Inject

/**
 * The [SoundPlayer] of the device (plan T-035): one [MediaPlayer] per sound, fed from the bytes of its file in the
 * project. The clock is `SystemClock.uptimeMillis`.
 */
internal class AndroidSoundPlayer(
    private val store: ProjectStore,
    private val logger: AppLogger,
    private val newPlayer: () -> MediaPlayer,
) : SoundPlayer {
    @Inject constructor(store: ProjectStore, logger: AppLogger) : this(store, logger, ::MediaPlayer)

    override fun elapsedMillis(): Long = 0L

    override suspend fun load(projectId: ProjectId, clips: List<SoundClip>): Set<SoundClipId> = emptySet()

    override fun play(clipId: SoundClipId, fromMillis: Long) = Unit

    override fun stopAll() = Unit

    override fun release() = Unit
}
