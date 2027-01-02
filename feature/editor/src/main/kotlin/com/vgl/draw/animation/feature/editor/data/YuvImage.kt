package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import android.graphics.Rect
import android.media.MediaFormat
import java.nio.ByteBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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
    fun toBitmap(maxSide: Int): Bitmap {
        val step = (max(crop.width(), crop.height()) / maxSide).coerceAtLeast(1)
        val width = crop.width() / step
        val height = crop.height() / step
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val colors = matrix()
        val light = IntArray(width)
        val pixels = IntArray(width)
        val yRow = Row(y)
        val uRow = Row(u)
        val vRow = Row(v)
        for (line in 0 until height) {
            val top = crop.top + line * step
            light.fill(0)
            for (row in top until top + step) {
                yRow.load(row)
                addLight(light, yRow.bytes, step)
            }
            uRow.load((top + step / 2) / 2)
            vRow.load((top + step / 2) / 2)
            toRgb(pixels, light, uRow.bytes, vRow.bytes, step, colors)
            bitmap.setPixels(pixels, 0, width, 0, line, width, 1)
        }
        return bitmap
    }

    private fun addLight(light: IntArray, row: ByteArray, step: Int) {
        val stride = y.pixelStride
        var at = crop.left * stride
        for (x in light.indices) {
            var sum = 0
            repeat(step) {
                sum += row[at].toInt() and BYTE
                at += stride
            }
            light[x] += sum
        }
    }

    private fun toRgb(pixels: IntArray, light: IntArray, us: ByteArray, vs: ByteArray, step: Int, colors: Matrix) {
        val square = step * step
        val dark = if (fullRange) 0 else DARK
        for (x in pixels.indices) {
            val column = (crop.left + x * step + step / 2) / 2
            val cu = (us[column * u.pixelStride].toInt() and BYTE) - NO_COLOR
            val cv = (vs[column * v.pixelStride].toInt() and BYTE) - NO_COLOR
            val base = (light[x] / square - dark) * colors.light + HALF
            val red = ((base + cv * colors.redOfV) shr SHIFT).coerceIn(0, BYTE)
            val green = ((base - cu * colors.greenOfU - cv * colors.greenOfV) shr SHIFT).coerceIn(0, BYTE)
            val blue = ((base + cu * colors.blueOfU) shr SHIFT).coerceIn(0, BYTE)
            pixels[x] = OPAQUE or (red shl 16) or (green shl 8) or blue
        }
    }

    private class Matrix(val light: Int, val redOfV: Int, val greenOfU: Int, val greenOfV: Int, val blueOfU: Int)

    /** From the shares of red and blue in the light of the standard, in 1/65536. */
    private fun matrix(): Matrix {
        val bt709 = when (standard) {
            null, 0 -> min(crop.width(), crop.height()) >= HD_LINES
            else -> standard == MediaFormat.COLOR_STANDARD_BT709
        }
        val red = if (bt709) 0.2126 else 0.299
        val blue = if (bt709) 0.0722 else 0.114
        val green = 1 - red - blue
        val lightScale = if (fullRange) 1.0 else 255.0 / 219
        val colorScale = if (fullRange) 1.0 else 255.0 / 224
        fun fixed(value: Double) = (value * (1 shl SHIFT)).roundToInt()
        return Matrix(
            light = fixed(lightScale),
            redOfV = fixed(2 * (1 - red) * colorScale),
            greenOfU = fixed(2 * (1 - blue) * blue / green * colorScale),
            greenOfV = fixed(2 * (1 - red) * red / green * colorScale),
            blueOfU = fixed(2 * (1 - blue) * colorScale),
        )
    }

    /** A row of [plane] copied out at once: reading a buffer byte by byte is slow. */
    private class Row(private val plane: YuvPlane) {
        val bytes = ByteArray(plane.rowStride)
        private val buffer = plane.bytes.duplicate()
        private var loaded = -1

        fun load(row: Int) {
            if (row == loaded) return
            buffer.position(row * plane.rowStride)
            buffer.get(bytes, 0, min(bytes.size, buffer.remaining()))
            loaded = row
        }
    }

    private companion object {
        const val BYTE = 0xFF
        const val OPAQUE = 0xFF shl 24
        const val DARK = 16
        const val NO_COLOR = 128
        const val HD_LINES = 720
        const val SHIFT = 16
        const val HALF = 1 shl (SHIFT - 1)
    }
}
