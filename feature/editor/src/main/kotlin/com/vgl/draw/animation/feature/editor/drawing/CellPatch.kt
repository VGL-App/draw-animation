package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect

/**
 * The pixels of the rectangle [rect] of one cell at one moment, kept so a step can put them back. A cell that had no
 * image yet is kept as "empty", with no pixels at all.
 *
 * The raw pixels take 4 bytes each, 8 MB for a whole canvas at 1080p, so they are packed soon after ([pack]) and
 * unpacked when they are needed again ([prepare]). The patch belongs to a frame and a layer by their ids, not to a
 * [Bitmap]: it goes back into whatever image the cell has when the frame was read again.
 *
 * A patch is [lost] when memory was too short to copy the pixels: it holds nothing and can never be put back.
 */
class CellPatch private constructor(
    val rect: Rect,
    private var raw: Bitmap?,
    private val empty: Boolean,
    val lost: Boolean = false,
) {
    private var png: ByteArray? = null

    /** Packs the pixels with [codec], once, and lets the raw ones go. */
    suspend fun pack(codec: PatchCodec) {
        val image = raw ?: return
        if (png == null) png = codec.packPatch(image)
        // An undo may have used the raw image meanwhile: it only read it.
        if (raw === image) raw = null
    }

    /** Unpacks the pixels again; false when they cannot be read. */
    suspend fun prepare(codec: PatchCodec): Boolean {
        if (empty || raw != null) return true
        val bytes = png ?: return false
        raw = codec.unpackPatch(bytes) ?: return false
        return true
    }

    /**
     * Puts the pixels back into [cell], of a frame [width] x [height]. False, and nothing changes, when the pixels are
     * packed: [prepare] comes first.
     */
    fun restore(cell: LayerCell, width: Int, height: Int): Boolean {
        if (empty) {
            // No image: the cell is empty already, nothing changes and nothing is marked (plan T-061).
            val image = cell.bitmap ?: return true
            if (!cell.stored) {
                // The cell had no image when the step began, and none of it ever left this memory: back to no image,
                // with nothing to write (plan T-061). The steps after this one on the cell were all undone before it.
                cell.bitmap = null
                cell.edited = false
                return true
            }
            val canvas = Canvas(image)
            canvas.clipRect(rect)
            canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        } else {
            val patch = raw ?: return false
            val image = cell.bitmap ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also {
                cell.bitmap = it
            }
            Canvas(image).drawBitmap(patch, rect.left.toFloat(), rect.top.toFloat(), REPLACE)
        }
        // The cell is no longer what was read or saved, even when it is back to that: saving has to see it.
        cell.edited = true
        return true
    }

    companion object {
        private val REPLACE = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }

        /**
         * How [capture] copies the pixels unless told otherwise. A copy even for the whole canvas: the cell's image is
         * mutable, so createBitmap never hands it back.
         */
        val copyForUndo: (Bitmap, Rect) -> Bitmap = { image, rect ->
            Bitmap.createBitmap(image, rect.left, rect.top, rect.width(), rect.height())
        }

        /**
         * What [cell] shows inside [rect] right now. A [lost] patch when [copy] runs out of memory (up to 8 MB at
         * 1080p, on the main thread): the stroke can still be drawn, it only cannot be undone (plan T-061).
         */
        fun capture(cell: LayerCell, rect: Rect, copy: (Bitmap, Rect) -> Bitmap = copyForUndo): CellPatch {
            val image = cell.bitmap ?: return CellPatch(Rect(rect), raw = null, empty = true)
            val pixels = try {
                copy(image, rect)
            } catch (e: OutOfMemoryError) {
                return CellPatch(Rect(rect), raw = null, empty = false, lost = true)
            }
            return CellPatch(Rect(rect), pixels, empty = false)
        }
    }
}
