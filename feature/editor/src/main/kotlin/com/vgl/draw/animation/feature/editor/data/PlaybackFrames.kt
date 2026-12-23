package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap

/**
 * The frames of a project as playback shows them (spec editor, KB-10; plan T-035): the background and the visible
 * layers bottom to top, no onion skin, at [width] x [height], smaller than the canvas of a 1080p project so a frame is
 * drawn within its beat. Made by [EditorRepository.openPlayback]; it keeps nothing a garbage collector cannot take.
 */
interface PlaybackFrames {
    val width: Int
    val height: Int

    /**
     * Draws frame [frameIndex] into [target], [width] x [height], ARGB_8888, over what it held. Throws
     * [java.io.IOException] when the project files cannot be read, [OutOfMemoryError] when a cell cannot be decoded.
     */
    suspend fun drawInto(target: Bitmap, frameIndex: Int)

    companion object {
        /**
         * The long side of a frame played is at least this: the cells of a 1080p project (1920 px) are decoded at half
         * their size, 960 px, those of 720p (1280 px) at their own size.
         */
        const val MIN_LONG_SIDE = 960

        /** The reduction cells are decoded with for a canvas whose long side is [longSide]: a power of two. */
        fun sampleSize(longSide: Int): Int {
            var sample = 1
            while (longSide / (sample * 2) >= MIN_LONG_SIDE) sample *= 2
            return sample
        }
    }
}
