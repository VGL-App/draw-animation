package com.vgl.draw.animation.feature.editor.data

import java.io.InputStream
import kotlin.math.min

/**
 * Reads the bytes of a picked music with as little memory as it can (plan T-032, independent review, point 1): with
 * the size the picker gives, one array of that size, read full; without it, blocks of at most [BLOCK_BYTES] up to the
 * limit, then one array. At most [max] bytes: a size over it reads nothing, a stream past it stops one byte after it.
 * Null means too large, also when the array cannot be made ([OutOfMemoryError]): the app says "This file is too
 * large", it does not stop. Throws [java.io.IOException] when the stream cannot be read.
 */
internal object MusicBytes {
    private const val BLOCK_BYTES = 1024 * 1024

    fun read(
        input: InputStream,
        declaredSize: Long?,
        max: Long,
        allocate: (Int) -> ByteArray = { ByteArray(it) },
    ): ByteArray? = try {
        if (declaredSize != null && declaredSize > max) {
            null
        } else if (declaredSize != null && declaredSize > 0) {
            readKnown(input, declaredSize.toInt(), max, allocate)
        } else {
            readBlocks(input, mutableListOf(), 0L, max, allocate)
        }
    } catch (e: OutOfMemoryError) {
        null
    }

    private fun readKnown(input: InputStream, size: Int, max: Long, allocate: (Int) -> ByteArray): ByteArray? {
        val array = allocate(size)
        var filled = 0
        while (filled < size) {
            val count = input.read(array, filled, size - filled)
            if (count < 0) return array.copyOf(filled)
            filled += count
        }
        val next = input.read()
        if (next < 0) return array
        // The provider gave less than it has: the rest is read in blocks, the limit still holds.
        return readBlocks(input, mutableListOf(array, byteArrayOf(next.toByte())), size + 1L, max, allocate)
    }

    private fun readBlocks(
        input: InputStream,
        blocks: MutableList<ByteArray>,
        start: Long,
        max: Long,
        allocate: (Int) -> ByteArray,
    ): ByteArray? {
        var total = start
        if (total > max) return null
        while (true) {
            // Never asks for more than one byte past the limit.
            val block = allocate(min(BLOCK_BYTES.toLong(), max + 1 - total).toInt())
            var filled = 0
            while (filled < block.size) {
                val count = input.read(block, filled, block.size - filled)
                if (count < 0) break
                filled += count
            }
            total += filled
            if (total > max) return null
            blocks += if (filled == block.size) block else block.copyOf(filled)
            if (filled < block.size) break
        }
        val all = allocate(total.toInt())
        var at = 0
        for (block in blocks) {
            block.copyInto(all, at)
            at += block.size
        }
        return all
    }
}
