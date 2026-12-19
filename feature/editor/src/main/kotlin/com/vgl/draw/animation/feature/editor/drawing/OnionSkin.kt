package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import com.vgl.draw.animation.core.project.model.OnionSkinSettings

/** The frames whose drawing shows under the open one (spec editor, KB-8): indexes from 0, nearest first. */
data class OnionFrames(val before: List<Int>, val after: List<Int>) {
    val isEmpty: Boolean get() = before.isEmpty() && after.isEmpty()

    companion object {
        val NONE = OnionFrames(emptyList(), emptyList())
    }
}

/** The frames around frame [index] of [count] that [settings] shows. */
fun onionFrames(settings: OnionSkinSettings, index: Int, count: Int): OnionFrames = OnionFrames.NONE

/** The drawings of the frames before and after, each one image as large as the canvas, ready to be tinted. */
class OnionImages(val before: Bitmap?, val after: Bitmap?) {
    fun draw(canvas: Canvas, beforeArgb: Int, afterArgb: Int, opacityPercent: Int) = Unit
}

/** The color of the frames before: the one of the project, the theme's ([theme]) unless set. */
fun OnionSkinSettings.beforeColor(theme: Int): Int = beforeColorArgb ?: theme

/** The color of the frames after: the one of the project, the theme's ([theme]) unless set. */
fun OnionSkinSettings.afterColor(theme: Int): Int = afterColorArgb ?: theme
