package com.vgl.draw.animation.feature.editor

import com.vgl.draw.animation.feature.editor.data.MusicBytes
import java.io.ByteArrayInputStream
import java.io.InputStream
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * How the bytes of a picked music are read (plan T-032, independent review, point 1): one array of the size the
 * picker gives, read whole; at most [MAX] bytes; a size over the limit reads nothing; no memory for the array is "too
 * large", never a crash.
 */
class MusicBytesTest {
    private fun bytes(count: Int) = ByteArray(count) { (it % 251).toByte() }

    /** A stream that counts what was read from it. */
    private class Counting(data: ByteArray) : InputStream() {
        private val inner = ByteArrayInputStream(data)
        var read = 0L
            private set

        override fun read(): Int = inner.read().also { if (it >= 0) read++ }

        override fun read(b: ByteArray, off: Int, len: Int): Int {
            val count = inner.read(b, off, len)
            if (count > 0) read += count
            return count
        }
    }

    @Test
    fun knownSize_readsAllIntoOneArray() {
        val data = bytes(MAX)
        val sizes = mutableListOf<Int>()
        val read = MusicBytes.read(Counting(data), MAX.toLong(), MAX.toLong()) { size ->
            sizes += size
            ByteArray(size)
        }
        assertArrayEquals(data, read)
        assertEquals("one array of the size given", listOf(MAX), sizes)
    }

    @Test
    fun knownSizeOverLimit_readsNothing() {
        val input = Counting(bytes(MAX + 1))
        assertNull(MusicBytes.read(input, MAX + 1L, MAX.toLong()))
        assertEquals(0L, input.read)
    }

    @Test
    fun unknownSize_underLimit_readsAll() {
        val data = bytes(MAX - 7)
        assertArrayEquals(data, MusicBytes.read(Counting(data), null, MAX.toLong()))
    }

    @Test
    fun unknownSize_overLimit_isNull_stopsReading() {
        val input = Counting(bytes(MAX * 3))
        assertNull(MusicBytes.read(input, null, MAX.toLong()))
        assertEquals("stops right after the limit", MAX + 1L, input.read)
    }

    @Test
    fun sizeGivenTooSmall_readsWhatIsThere_upToTheLimit() {
        // A provider that says 10 bytes and gives more: the bytes are all kept, the limit still holds.
        val data = bytes(MAX - 1)
        assertArrayEquals(data, MusicBytes.read(Counting(data), 10L, MAX.toLong()))
        assertNull(MusicBytes.read(Counting(bytes(MAX + 5)), 10L, MAX.toLong()))
    }

    @Test
    fun shortStream_keepsWhatWasRead() {
        val data = bytes(6)
        assertArrayEquals(data, MusicBytes.read(Counting(data), 10L, MAX.toLong()))
    }

    @Test
    fun noMemory_isNull_notACrash() {
        val read = MusicBytes.read(Counting(bytes(MAX)), MAX.toLong(), MAX.toLong()) { throw OutOfMemoryError("test") }
        assertNull(read)
        // Also without a size given.
        assertNull(MusicBytes.read(Counting(bytes(MAX)), null, MAX.toLong()) { throw OutOfMemoryError("test") })
    }

    private companion object {
        const val MAX = 4_096
    }
}
