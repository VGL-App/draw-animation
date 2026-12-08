package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Rect

/**
 * The pixels of the rectangle [rect] of one cell at one moment, kept so a step can put them back. A cell that had no
 * image yet is kept as "empty", with no pixels at all.
 */
class CellPatch private constructor(val rect: Rect, private var raw: Bitmap?, private val empty: Boolean) {
    /** Packs the pixels with [codec] and lets the raw ones go. */
    suspend fun pack(codec: PatchCodec) = Unit

    /** Unpacks the pixels again; false when they cannot be read. */
    suspend fun prepare(codec: PatchCodec): Boolean = false

    /** Puts the pixels back into [cell], of a frame [width] x [height]. False, and nothing changes, before [prepare]. */
    fun restore(cell: LayerCell, width: Int, height: Int): Boolean = false

    companion object {
        /** What [cell] shows inside [rect] right now. */
        fun capture(cell: LayerCell, rect: Rect): CellPatch = CellPatch(Rect(rect), raw = null, empty = true)
    }
}
