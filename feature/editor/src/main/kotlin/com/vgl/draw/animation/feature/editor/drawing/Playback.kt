package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundClipId

/**
 * Where playback stands (spec editor, KB-10; plan T-035): frame [index] shows, in pass [pass] (pass 0 runs from the
 * frame play started on to the last frame, every later pass from the first frame), [atMillis] from the start of the
 * project. The frame shown changes [untilChangeMillis] later.
 */
data class PlaybackPosition(val index: Int, val pass: Long, val atMillis: Long, val untilChangeMillis: Long)

/**
 * The time of the frames of a project while it plays (spec editor, KB-9, KB-10; plan T-035): frame `i` starts at
 * [SoundPlacement.startMillis], so a frame held 3× shows three beats, as the "Frame rate" sheet and the sounds count
 * them. Always wraps from the last frame to the first: the caller ends playback when "Loop" is off.
 */
class PlaybackTimeline(frames: List<Frame>, rate: FrameRate) {
    /** How many frames play. */
    val size: Int = frames.size

    /** How long one pass of every frame lasts. */
    val lengthMillis: Long = 0L

    /** When frame [index] (from 0) starts, from the start of the project; [size] gives [lengthMillis]. */
    fun startMillis(index: Int): Long = 0L

    /** Where playback that started on frame [start] stands [elapsedMillis] later. */
    fun position(start: Int, elapsedMillis: Long): PlaybackPosition = PlaybackPosition(start, 0L, 0L, 0L)

    /** The place of the frame of [position] in the order frames show from [start]: 0 for [start], then 1, 2... */
    fun sequence(start: Int, position: PlaybackPosition): Long = 0L

    /** The frame that shows at place [sequence] of the order from [start]. */
    fun indexOf(start: Int, sequence: Long): Int = start

    companion object {
        /** The frame play starts on: the open one, or the first when the open one is the last of several. */
        fun startIndex(open: Int, size: Int): Int = open
    }
}

/** Sound [clipId] plays from [fromMillis] of its file. */
data class SoundCue(val clipId: SoundClipId, val fromMillis: Long)

/**
 * Which sounds play when (spec editor, KB-10, "the sound plays in step with the frames"; plan T-035): a sound starts
 * when its frame starts ([SoundClip.startFrameId], the start of the project when null) and plays for its duration. A
 * sound whose frame is gone never plays.
 */
object PlaybackSounds {
    /** The sounds heard at [atMillis] of the project: begun at or before it, not ended, each from where it is then. */
    fun heardAt(sounds: List<SoundClip>, frames: List<Frame>, rate: FrameRate, atMillis: Long): List<SoundCue> =
        emptyList()

    /**
     * The sounds that begin after [afterMillis] and at or before [untilMillis] of the project, each from where it is at
     * [untilMillis]: a sound of a frame that showed late or never still starts, in step.
     */
    fun begunBetween(
        sounds: List<SoundClip>,
        frames: List<Frame>,
        rate: FrameRate,
        afterMillis: Long,
        untilMillis: Long,
    ): List<SoundCue> = emptyList()
}
