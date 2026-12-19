package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import com.vgl.draw.animation.core.project.model.OnionSkinSettings

/** The frames whose drawing shows under the open one (spec editor, KB-8): indexes from 0, nearest first. */
data class OnionFrames(val before: List<Int>, val after: List<Int>) {
    val isEmpty: Boolean get() = before.isEmpty() && after.isEmpty()

    companion object {
        val NONE = OnionFrames(emptyList(), emptyList())
    }
}

/**
 * The frames around frame [index] of [count] that [settings] shows: up to `framesBefore` frames before it and
 * `framesAfter` after it. With `loop` the count goes round the ends, so the last frame comes before the first one;
 * without it, a frame beyond an end is left out. The open frame is never one of them, and a frame is shown once: a
 * frame already before is not after too. None when the onion skin is off or the project has one frame.
 */
fun onionFrames(settings: OnionSkinSettings, index: Int, count: Int): OnionFrames {
    if (!settings.enabled || count <= 1 || index !in 0 until count) return OnionFrames.NONE
    val taken = mutableSetOf(index)

    fun side(frames: Int, step: Int): List<Int> = buildList {
        // A count read from a file may be larger than the slider allows: more than the frames there are adds nothing.
        for (distance in 1..frames.coerceIn(0, count)) {
            val raw = index + step * distance
            val at = if (settings.loop) Math.floorMod(raw, count) else raw
            if (at !in 0 until count) break
            if (taken.add(at)) add(at)
        }
    }
    val before = side(settings.framesBefore, step = -1)
    val after = side(settings.framesAfter, step = 1)
    return OnionFrames(before, after)
}

/**
 * The drawings of the frames before and after, each one image as large as the canvas (null for a side without
 * frames): only their alpha is read, the color comes when drawn. Two images whatever the number of frames, so memory
 * does not grow with it (8 MB each at 1080p). Not recycled when replaced: Compose may still draw them once more.
 */
class OnionImages(val before: Bitmap?, val after: Bitmap?) {
    /**
     * Draws both over [canvas] at the size of the canvas, the frames before in [beforeArgb] and the frames after in
     * [afterArgb], each at [opacityPercent] (100 is opaque).
     */
    fun draw(canvas: Canvas, beforeArgb: Int, afterArgb: Int, opacityPercent: Int) {
        val alpha = opacityPercent.coerceIn(0, MAX_PERCENT) * OPAQUE_ALPHA / MAX_PERCENT
        before?.let { canvas.drawBitmap(it, 0f, 0f, tint(beforeArgb, alpha)) }
        after?.let { canvas.drawBitmap(it, 0f, 0f, tint(afterArgb, alpha)) }
    }

    private fun tint(argb: Int, alpha: Int) = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        // Every pixel drawn takes the color, keeping its own alpha; the paint's alpha is the opacity chosen.
        colorFilter = PorterDuffColorFilter(argb or OPAQUE, PorterDuff.Mode.SRC_IN)
        this.alpha = alpha
    }

    private companion object {
        const val MAX_PERCENT = 100
        const val OPAQUE_ALPHA = 255
        const val OPAQUE = 0xFF000000.toInt()
    }
}

/** The color of the frames before: the one of the project, the theme's ([theme]) unless set. */
fun OnionSkinSettings.beforeColor(theme: Int): Int = beforeColorArgb ?: theme

/** The color of the frames after: the one of the project, the theme's ([theme]) unless set. */
fun OnionSkinSettings.afterColor(theme: Int): Int = afterColorArgb ?: theme
