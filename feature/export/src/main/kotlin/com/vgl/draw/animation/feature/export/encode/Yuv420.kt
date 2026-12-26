package com.vgl.draw.animation.feature.export.encode

import java.nio.ByteBuffer

/** An image in YUV 4:2:0, BT.709, limited range: the Y plane, then U, then V, without gaps (I420). */
internal class Yuv420Image(val width: Int, val height: Int) {
    init {
        require(width > 0 && height > 0 && width % 2 == 0 && height % 2 == 0) { "Size must be even" }
    }

    val chromaWidth: Int = width / 2
    val chromaHeight: Int = height / 2
    val uOffset: Int = width * height
    val vOffset: Int = uOffset + chromaWidth * chromaHeight
    val data: ByteArray = ByteArray(vOffset + chromaWidth * chromaHeight)
}

/** One plane of an encoder's input image. The last row may hold fewer than [rowStride] bytes. */
internal class YuvPlane(val buffer: ByteBuffer, val rowStride: Int, val pixelStride: Int)

internal class YuvPlanes(val y: YuvPlane, val u: YuvPlane, val v: YuvPlane)

/**
 * Converts opaque ARGB [pixels] (rows without gaps) into [target]. Each chroma sample is the average of its 2 × 2
 * pixels. Integer arithmetic with [SHIFT] fraction bits: this runs for every pixel of every exported frame.
 */
internal fun argbToYuv420(pixels: IntArray, target: Yuv420Image) {
    val width = target.width
    val height = target.height
    require(pixels.size >= width * height) { "Too few pixels" }
    val out = target.data
    for (index in 0 until width * height) {
        val p = pixels[index]
        out[index] = ((Y_R * (p shr 16 and 0xFF) + Y_G * (p shr 8 and 0xFF) + Y_B * (p and 0xFF) + Y_BASE) shr SHIFT)
            .toByte()
    }
    var chroma = 0
    for (row in 0 until height step 2) {
        var i = row * width
        for (column in 0 until target.chromaWidth) {
            val a = pixels[i]
            val b = pixels[i + 1]
            val c = pixels[i + width]
            val d = pixels[i + width + 1]
            val red = (a shr 16 and 0xFF) + (b shr 16 and 0xFF) + (c shr 16 and 0xFF) + (d shr 16 and 0xFF)
            val green = (a shr 8 and 0xFF) + (b shr 8 and 0xFF) + (c shr 8 and 0xFF) + (d shr 8 and 0xFF)
            val blue = (a and 0xFF) + (b and 0xFF) + (c and 0xFF) + (d and 0xFF)
            // Sums of four pixels: two more fraction bits.
            out[target.uOffset + chroma] =
                ((U_R * red + U_G * green + U_B * blue + CHROMA_BASE) shr (SHIFT + 2)).toByte()
            out[target.vOffset + chroma] =
                ((V_R * red + V_G * green + V_B * blue + CHROMA_BASE) shr (SHIFT + 2)).toByte()
            chroma++
            i += 2
        }
    }
}

/** Copies this image into the planes of an encoder, touching only the bytes of the image. */
internal fun Yuv420Image.copyTo(planes: YuvPlanes) {
    copyPlane(0, width, height, planes.y)
    copyPlane(uOffset, chromaWidth, chromaHeight, planes.u)
    copyPlane(vOffset, chromaWidth, chromaHeight, planes.v)
}

private fun Yuv420Image.copyPlane(offset: Int, columns: Int, rows: Int, plane: YuvPlane) {
    // A duplicate keeps the position of the encoder's own buffer.
    val buffer = plane.buffer.duplicate()
    val start = buffer.position()
    val rowBytes = (columns - 1) * plane.pixelStride + 1
    // U and V often share one buffer, one byte apart: the bytes in between are read first and written back unchanged.
    val row = if (plane.pixelStride == 1) null else ByteArray(rowBytes)
    for (y in 0 until rows) {
        val from = offset + y * columns
        buffer.position(start + y * plane.rowStride)
        if (row == null) {
            buffer.put(data, from, columns)
        } else {
            buffer.get(row)
            for (x in 0 until columns) row[x * plane.pixelStride] = data[from + x]
            buffer.position(start + y * plane.rowStride)
            buffer.put(row)
        }
    }
}

// BT.709 (Kr = 0.2126, Kb = 0.0722) into limited range, Y 16 to 235 and U, V 16 to 240, times 2^16.
private const val SHIFT = 16
private const val Y_R = 11_966
private const val Y_G = 40_254
private const val Y_B = 4_064
private const val Y_BASE = (16 shl SHIFT) + (1 shl (SHIFT - 1))
private const val U_R = -6_596
private const val U_G = -22_189
private const val U_B = 28_785
private const val V_R = 28_785
private const val V_G = -26_145
private const val V_B = -2_640
private const val CHROMA_BASE = (128 shl (SHIFT + 2)) + (1 shl (SHIFT + 1))
