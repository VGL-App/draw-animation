package com.vgl.draw.animation.feature.export.encode

import java.nio.ByteBuffer
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Yuv420Test {
    @Test
    fun bt709_knownColors() {
        val expected = mapOf(
            WHITE to YuvColor(235, 128, 128),
            0xFF000000.toInt() to YuvColor(16, 128, 128),
            RED to YuvColor(63, 102, 240),
            GREEN to YuvColor(173, 42, 26),
            BLUE to YuvColor(32, 240, 118),
        )
        for ((argb, color) in expected) {
            val actual = yuvOf(argb)
            val message = "#%08X: $actual".format(argb)
            assertTrue(message, abs(color.y - actual.y) <= 1)
            assertTrue(message, abs(color.u - actual.u) <= 1)
            assertTrue(message, abs(color.v - actual.v) <= 1)
        }
    }

    @Test
    fun chroma_averagesFourPixels_lumaKeepsEach() {
        val image = Yuv420Image(4, 2)

        argbToYuv420(intArrayOf(RED, BLUE, WHITE, WHITE, BLUE, RED, WHITE, WHITE), image)

        assertEquals(yuvOf(RED).y, image.colorAt(0, 0).y)
        assertEquals(yuvOf(BLUE).y, image.colorAt(1, 0).y)
        assertTrue(abs((yuvOf(RED).u + yuvOf(BLUE).u) / 2 - image.colorAt(0, 0).u) <= 1)
        assertTrue(abs((yuvOf(RED).v + yuvOf(BLUE).v) / 2 - image.colorAt(0, 0).v) <= 1)
        assertEquals(yuvOf(WHITE), image.colorAt(2, 0))
    }

    @Test
    fun strides_respected() {
        val image = Yuv420Image(4, 4)
        for (i in image.data.indices) image.data[i] = (i + 1).toByte()
        // Rows of 6 bytes in every plane; the last row holds only its own bytes.
        val luma = ByteArray(22) { X }
        val u = ByteArray(8) { X }
        val v = ByteArray(8) { X }

        image.copyTo(YuvPlanes(YuvPlane(ByteBuffer.wrap(luma), 6, 1), plane(u, 0, 8, 1), plane(v, 0, 8, 1)))

        assertArrayEquals(
            byteArrayOf(1, 2, 3, 4, X, X, 5, 6, 7, 8, X, X, 9, 10, 11, 12, X, X, 13, 14, 15, 16),
            luma,
        )
        assertArrayEquals(byteArrayOf(17, 18, X, X, X, X, 19, 20), u)
        assertArrayEquals(byteArrayOf(21, 22, X, X, X, X, 23, 24), v)
    }

    /** U and V in one buffer, one byte apart, as most phones have them. */
    @Test
    fun pixelStride2_otherPlaneKept() {
        val image = Yuv420Image(4, 4)
        for (i in image.data.indices) image.data[i] = (i + 1).toByte()
        val chroma = ByteArray(10) { X }

        image.copyTo(
            YuvPlanes(
                YuvPlane(ByteBuffer.allocateDirect(16), 4, 1),
                plane(chroma, 0, 9, 2),
                plane(chroma, 1, 10, 2),
            ),
        )

        assertArrayEquals(byteArrayOf(17, 21, 18, 22, X, X, 19, 23, 20, 24), chroma)
    }

    private fun plane(bytes: ByteArray, start: Int, end: Int, pixelStride: Int): YuvPlane {
        val buffer = ByteBuffer.wrap(bytes)
        buffer.position(start)
        buffer.limit(end)
        return YuvPlane(buffer.slice(), 6, pixelStride)
    }

    private companion object {
        const val X: Byte = 99
    }
}
