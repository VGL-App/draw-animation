package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.FrameRate
import com.vgl.draw.animation.core.project.model.SoundClip
import com.vgl.draw.animation.core.project.model.SoundType
import java.util.Locale

/**
 * Where the sounds of a project sit on its frames (spec editor, KB-13; plan T-032). A frame held 3× lasts three beats
 * of `1 / fps` seconds, as playback and export count it ([playSeconds]).
 */
object SoundPlacement {
    private const val MILLIS_PER_SECOND = 1_000L
    private const val SECONDS_PER_MINUTE = 60L
    private const val MILLIS_PER_TENTH = 100L
    private const val TENTHS_PER_SECOND = 10.0

    /** When frame [index] (from 0) starts playing, in milliseconds from the start of the project. */
    fun startMillis(frames: List<Frame>, index: Int, rate: FrameRate): Long =
        beatsBefore(frames, index) * MILLIS_PER_SECOND / rate.fps

    /**
     * The index of the last frame a sound [durationMillis] long, from frame [startIndex], is still heard on: the last
     * frame that starts before the sound ends, never past the last frame. In whole numbers: beat `b` starts at
     * `b * 1000 / fps` ms, so it starts before the end when `b * 1000 < start * 1000 + duration * fps`.
     */
    fun lastFrameIndex(frames: List<Frame>, startIndex: Int, durationMillis: Long, rate: FrameRate): Int {
        val end = beatsBefore(frames, startIndex) * MILLIS_PER_SECOND + durationMillis * rate.fps
        var beat = beatsBefore(frames, startIndex)
        var last = startIndex
        for (index in startIndex until frames.size) {
            if (beat * MILLIS_PER_SECOND >= end) break
            last = index
            beat += frames[index].hold
        }
        return last
    }

    /**
     * [sounds] with every sound that starts at a frame of [before] gone from [after] moved to the nearest frame before
     * it still in [after], or to the first frame of [after] when none is: `project.json` refuses a sound that starts
     * at no frame (plan T-032, question 8). The same list when nothing moved.
     */
    fun reattach(sounds: List<SoundClip>, before: List<Frame>, after: List<Frame>): List<SoundClip> {
        if (after.isEmpty()) return sounds
        val kept = after.mapTo(HashSet()) { it.id }
        if (sounds.all { it.startFrameId == null || it.startFrameId in kept }) return sounds
        return sounds.map { sound ->
            val start = sound.startFrameId
            if (start == null ||
                start in kept
            ) {
                sound
            } else {
                sound.copy(startFrameId = reattachFrame(start, before, after))
            }
        }
    }

    /**
     * The frame a sound that starts at [start] starts at once [before] became [after]: [start] when still there, else
     * the nearest frame before it still in [after], else the first of [after]. The one rule for a sound saved and for
     * the voice being recorded (plan T-032, review, note 11).
     */
    fun reattachFrame(start: FrameId, before: List<Frame>, after: List<Frame>): FrameId {
        if (after.isEmpty() || after.any { it.id == start }) return start
        val kept = after.mapTo(HashSet()) { it.id }
        val from = before.indexOfFirst { it.id == start }
        return (from - 1 downTo 0).firstOrNull { before[it].id in kept }?.let { before[it].id } ?: after.first().id
    }

    /** The number of the next voice: "Voice 3" after two voices, whatever their names. */
    fun nextVoiceNumber(sounds: List<SoundClip>): Int = sounds.count { it.type == SoundType.VOICE } + 1

    /** [millis] as minutes and seconds, "m:ss", rounded down. */
    fun clock(millis: Long): String {
        val seconds = millis.coerceAtLeast(0L) / MILLIS_PER_SECOND
        return String.format(Locale.ROOT, "%d:%02d", seconds / SECONDS_PER_MINUTE, seconds % SECONDS_PER_MINUTE)
    }

    /** [millis] in seconds, rounded half up to a tenth: 4049 ms is 4.0, 4050 ms is 4.1. */
    fun seconds(millis: Long): Double =
        ((millis.coerceAtLeast(0L) + MILLIS_PER_TENTH / 2) / MILLIS_PER_TENTH) / TENTHS_PER_SECOND

    private fun beatsBefore(frames: List<Frame>, index: Int): Long =
        frames.take(index.coerceIn(0, frames.size)).sumOf { it.hold.toLong() }
}
