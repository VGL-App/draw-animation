package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import android.media.MediaFormat
import java.io.Closeable
import java.io.IOException

/** The frames of a video, decoded once from its start, in the order they show (plan T-069). Not thread safe. */
internal interface VideoFrames : Closeable {
    /** How far to turn a frame clockwise to stand upright. */
    val degrees: Int

    /** The time of every frame up to [untilMicros], sorted. Call once, before the first [read]. */
    suspend fun times(untilMicros: Long): List<Long>

    /** The next frame; gives back the one before. Waits a few milliseconds at most. */
    fun read(): VideoStep

    /** The frame just [read], as stored (not turned); a frame much larger than [maxSide] is brought down. */
    fun image(maxSide: Int): Bitmap
}

internal sealed interface VideoStep {
    data class Frame(val timeMicros: Long) : VideoStep

    /** The decoder has nothing ready. */
    data object NotYet : VideoStep

    data object End : VideoStep
}

/** Why a video is left to the slow way. [reason] is ours, never a name or an address: it goes into the log (ADR-0019). */
internal class VideoNotRead(val reason: String) : IOException(reason)

internal fun isPlain(format: android.media.MediaFormat): Boolean = true
