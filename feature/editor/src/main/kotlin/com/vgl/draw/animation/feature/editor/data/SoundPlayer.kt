package com.vgl.draw.animation.feature.editor.data

import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId

/**
 * Plays the sounds of a project while it plays (spec editor, KB-10; plan T-035), and gives the clock the frames and
 * the sounds share. One player per view model. Never throws: a sound that cannot be read or played is left out, the
 * frames play on. Logs hold the kind of error only (ADR-0019).
 */
interface SoundPlayer {
    /** A clock that never goes back, in milliseconds: playback times its frames and its sounds by it. */
    fun elapsedMillis(): Long

    /**
     * Reads the files of [clips] of project [projectId] and makes each ready to play, after the sounds of a load before
     * are let go. Answers the sounds that are ready.
     */
    suspend fun load(projectId: ProjectId, clips: List<SoundClip>): Set<SoundClipId>

    /** Starts sound [clipId], loaded, from [fromMillis] of its file; nothing when it is not loaded. */
    fun play(clipId: SoundClipId, fromMillis: Long)

    /** Stops every sound playing, each where it is; the sounds stay loaded. Does not wait for the device (plan T-068). */
    fun stopAll()

    /** Stops and lets go of every sound loaded. */
    fun release()
}
