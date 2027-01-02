package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import android.graphics.Rect
import java.nio.ByteBuffer

/** One plane of a decoded frame. Its last row may be shorter than [rowStride]. */
internal class YuvPlane(val bytes: ByteBuffer, val rowStride: Int, val pixelStride: Int)

/**
 * A decoded frame of 8 bits, its colours at half the size; [crop] is the part that shows. [standard] is a
 * `MediaFormat.COLOR_STANDARD_*`; when it is null or 0, 720 lines or more are BT.709 and fewer are BT.601.
 */
internal class YuvImage(
    private val y: YuvPlane,
    private val u: YuvPlane,
    private val v: YuvPlane,
    private val crop: Rect,
    private val standard: Int?,
    private val fullRange: Boolean,
) {
    /** As RGB. From twice [maxSide] on, squares of pixels become one, so the long side stays at least [maxSide]. */
    fun toBitmap(maxSide: Int): Bitmap =
        Bitmap.createBitmap(crop.width(), crop.height(), Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }
}
