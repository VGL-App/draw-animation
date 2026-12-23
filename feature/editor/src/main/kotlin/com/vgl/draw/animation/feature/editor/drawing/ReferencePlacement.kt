package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.ReferenceLayer

/** Which image of the reference layer a frame shows, and where on the canvas (spec editor, KB-12; plan T-036). */
object ReferencePlacement {
    private const val OPAQUE = 255
    private const val PERCENT = 100

    /**
     * The image under frame [frameIndex] of [frames]: the photo under every frame; of a video the image of the beat the
     * frame starts at, a frame held 3× taking three beats. Null once the video is over.
     */
    fun imageIndex(reference: ReferenceLayer, frames: List<Frame>, frameIndex: Int): Int? = null

    /** The whole of [image], as large as fits a frame of [width] x [height], in its middle. */
    fun place(image: Bitmap, width: Int, height: Int): RectF = RectF()

    /** Draws [image] on a frame of [width] x [height] at [opacityPercent]. */
    fun draw(canvas: Canvas, image: Bitmap, width: Int, height: Int, opacityPercent: Int) {
        // Shell
    }
}
