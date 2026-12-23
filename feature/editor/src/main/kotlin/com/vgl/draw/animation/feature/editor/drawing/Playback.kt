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

    /** When each frame starts, and at [size] the end: `beats * 1000 / fps`, as [SoundPlacement.startMillis]. */
    private val starts = LongArray(size + 1).also { starts ->
        var beats = 0L
        for (index in 0..size) {
            starts[index] = beats * MILLIS_PER_SECOND / rate.fps
            if (index < size) beats += frames[index].hold
        }
    }

    /** How long one pass of every frame lasts. */
    val lengthMillis: Long = starts[size]

    /** When frame [index] (from 0) starts, from the start of the project; [size] gives [lengthMillis]. */
    fun startMillis(index: Int): Long = starts[index.coerceIn(0, size)]

    /** Where playback that started on frame [start] stands [elapsedMillis] later. */
    fun position(start: Int, elapsedMillis: Long): PlaybackPosition {
        val at = startMillis(start) + elapsedMillis.coerceAtLeast(0L)
        val pass: Long
        val inPass: Long
        if (at < lengthMillis || lengthMillis <= 0L) {
            pass = 0L
            inPass = at.coerceAtMost((lengthMillis - 1).coerceAtLeast(0L))
        } else {
            val rest = at - lengthMillis
            pass = 1 + rest / lengthMillis
            inPass = rest % lengthMillis
        }
        val index = indexAt(inPass)
        return PlaybackPosition(index, pass, inPass, startMillis(index + 1) - inPass)
    }

    /** The place of the frame of [position] in the order frames show from [start]: 0 for [start], then 1, 2... */
    fun sequence(start: Int, position: PlaybackPosition): Long = if (position.pass == 0L) {
        (position.index - start).toLong()
    } else {
        (size - start) + (position.pass - 1) * size + position.index
    }

    /** The frame that shows at place [sequence] of the order from [start]. */
    fun indexOf(start: Int, sequence: Long): Int {
        val firstPass = (size - start).toLong()
        return if (sequence < firstPass) start + sequence.toInt() else ((sequence - firstPass) % size).toInt()
    }

    /** The last frame that starts at or before [atMillis] of a pass. */
    private fun indexAt(atMillis: Long): Int {
        var low = 0
        var high = size - 1
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (starts[middle] <= atMillis) low = middle else high = middle - 1
        }
        return low
    }

    companion object {
        private const val MILLIS_PER_SECOND = 1_000L

        /** The frame play starts on: the open one, or the first when the open one is the last of several. */
        fun startIndex(open: Int, size: Int): Int = if (size > 1 && open >= size - 1) 0 else open.coerceIn(0, size - 1)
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
        sounds.mapNotNull { clip ->
            val start = startOf(clip, frames, rate) ?: return@mapNotNull null
            val into = atMillis - start
            if (into >= 0 && into < clip.durationMillis) SoundCue(clip.id, into) else null
        }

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
    ): List<SoundCue> = sounds.mapNotNull { clip ->
        val start = startOf(clip, frames, rate) ?: return@mapNotNull null
        val into = untilMillis - start
        if (start > afterMillis && into >= 0 && into < clip.durationMillis) SoundCue(clip.id, into) else null
    }

    private fun startOf(clip: SoundClip, frames: List<Frame>, rate: FrameRate): Long? {
        val frameId = clip.startFrameId ?: return 0L
        val index = frames.indexOfFirst { it.id == frameId }
        return if (index < 0) null else SoundPlacement.startMillis(frames, index, rate)
    }
}
