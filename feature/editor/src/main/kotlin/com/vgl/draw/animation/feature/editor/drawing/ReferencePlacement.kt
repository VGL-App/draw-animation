package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.ReferenceLayer
import com.vgl.draw.animation.core.project.model.ReferenceType
import kotlin.math.min

/** Which image of the reference layer a frame shows, and where on the canvas (spec editor, KB-12; plan T-036). */
object ReferencePlacement {
    private const val OPAQUE = 255
    private const val PERCENT = 100

    /**
     * The image under frame [frameIndex] of [frames]: the photo under every frame; of a video the image of the beat the
     * frame starts at, a frame held 3× taking three beats. Null once the video is over.
     */
    fun imageIndex(reference: ReferenceLayer, frames: List<Frame>, frameIndex: Int): Int? = when (reference.type) {
        ReferenceType.IMAGE -> 0
        ReferenceType.VIDEO -> frames.take(frameIndex).sumOf { it.hold }.takeIf { it < reference.frameCount }
    }

    /** The whole of [image], as large as fits a frame of [width] x [height], in its middle. */
    fun place(image: Bitmap, width: Int, height: Int): RectF {
        val scale = min(width.toFloat() / image.width, height.toFloat() / image.height)
        val left = (width - image.width * scale) / 2f
        val top = (height - image.height * scale) / 2f
        return RectF(left, top, left + image.width * scale, top + image.height * scale)
    }

    /** Draws [image] on a frame of [width] x [height] at [opacityPercent]. */
    fun draw(canvas: Canvas, image: Bitmap, width: Int, height: Int, opacityPercent: Int) {
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = opacityPercent * OPAQUE / PERCENT }
        canvas.drawBitmap(image, null, place(image, width, height), paint)
    }
}
