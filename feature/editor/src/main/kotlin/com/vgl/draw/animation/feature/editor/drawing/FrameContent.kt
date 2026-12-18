package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.core.project.render.FrameComposer

/**
 * One layer of the open frame. [bitmap] is null for an empty cell: the image, 8 MB at 1080p, is only made by the first
 * stroke. [edited] is true once a stroke was drawn on it since the frame was read, or since its image was last taken
 * for saving ([FrameContent.takeEdited]).
 */
class LayerCell(val layerId: LayerId, val visible: Boolean, bitmap: Bitmap?) {
    var bitmap: Bitmap? = bitmap
        internal set
    var edited: Boolean = false
        internal set

    /**
     * An image of this cell is, or may soon be, outside this memory: the cell was read with an image (from the project
     * or from strokes packed and not written yet), or its image was taken for saving since. Undoing the cell back to
     * empty drops its image only while this is false: nothing then has to be written (plan T-061).
     */
    var stored: Boolean = bitmap != null
        internal set
}

/**
 * The open frame in memory: [layers] bottom to top over [background], [width] x [height] pixels of the canvas. Not a
 * data class: the images change in place, on the main thread, and two frames are the same only as the same object.
 * The images are never recycled: Compose may still draw the frame left behind once more.
 *
 * The frame shows the whole canvas, never through the virtual camera of the project: a stroke has to land under the
 * finger (plan T-019, section 8).
 *
 * The frame also copies the cells drawn on, for saving ([takeEdited]); `copyImage` makes those copies, and a test
 * replaces it with one that fails, as a device short of memory does. [copyArea] copies the part of a cell a stroke is
 * about to change, for its step of the history ([commitStep]); a test replaces it with one that throws
 * [OutOfMemoryError].
 */
class FrameContent(
    val frameId: FrameId,
    val width: Int,
    val height: Int,
    val background: FrameBackground,
    val layers: List<LayerCell>,
    private val copyImage: (Bitmap) -> Bitmap? = copyForSaving,
    internal val copyArea: (Bitmap, Rect) -> Bitmap = CellPatch.copyForUndo,
    internal val findFillArea: FillAreaFinder = GapFill::area,
) {
    /**
     * Draws [stroke] into the cell of [layerId]. False, and nothing changes, when the stroke is wholly beside the
     * canvas or the frame has no such layer.
     */
    fun commit(layerId: LayerId, stroke: Stroke): Boolean {
        val cell = layers.firstOrNull { it.layerId == layerId } ?: return false
        if (!stroke.touches(width, height)) return false
        // Nothing to erase on an empty cell: no image is made for it.
        if (stroke.brush.erase && cell.bitmap == null) return false
        val image = cell.bitmap ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { cell.bitmap = it }
        StrokeRasterizer.draw(Canvas(image), stroke)
        cell.edited = true
        return true
    }

    /**
     * Copies of the images of the layers drawn on ([LayerCell.edited]), and clears their marks: a stroke drawn after
     * this goes into the next copy, never into one being packed. On the main thread, as [commit]. The copies cannot be
     * changed; whoever packs them recycles them. A copy that cannot be made ([Bitmap.copy] gives null when memory is
     * short, 8 MB a cell at 1080p) is left out and its cell stays marked, so the next save tries again.
     */
    fun takeEdited(copy: (Bitmap) -> Bitmap? = copyImage): Map<LayerId, Bitmap> {
        val taken = mutableMapOf<LayerId, Bitmap>()
        for (cell in layers) {
            val image = cell.bitmap
            if (!cell.edited || image == null) continue
            taken[cell.layerId] = copy(image) ?: continue
            cell.edited = false
            cell.stored = true
        }
        return taken
    }

    /**
     * Draws the frame at its own size, inside its own rectangle: the background, the visible layers, and [live], the
     * stroke under the finger, right above the layer [activeLayer] it will be drawn into. An eraser under the finger
     * clears that layer only: the layer is drawn into a layer of the canvas of its own, and the eraser clears it
     * there, so the background and the layers below still show. With [eraseAll] the eraser clears every visible layer
     * that way, as [commitEraseAll] will. [mirror], the mirror of [live] while symmetry is on, is drawn the same way
     * right after it; it is only drawn with [live].
     */
    fun draw(canvas: Canvas, activeLayer: LayerId, live: Stroke?, eraseAll: Boolean = false, mirror: Stroke? = null) {
        val saved = canvas.save()
        try {
            // The background fills the whole clip, so the clip has to be the frame.
            canvas.clipRect(0, 0, width, height)
            val strokes = if (live == null) emptyList() else listOfNotNull(live, mirror)
            if (live != null && live.brush.erase && eraseAll) {
                compose(canvas, background, emptyList())
                layers.filter { it.visible && it.bitmap != null }.forEach { drawErasing(canvas, it, strokes) }
                return
            }
            val activeIndex = layers.indexOfFirst { it.layerId == activeLayer }
            val upTo = if (activeIndex < 0) layers.size else activeIndex + 1
            val liveShows = live != null && activeIndex >= 0 && layers[activeIndex].visible
            if (live != null && liveShows && live.brush.erase) {
                compose(canvas, background, layers.subList(0, activeIndex))
                drawErasing(canvas, layers[activeIndex], strokes)
            } else {
                compose(canvas, background, layers.subList(0, upTo))
                if (liveShows) strokes.forEach { StrokeRasterizer.draw(canvas, it) }
            }
            compose(canvas, background = null, layers.subList(upTo, layers.size))
        } finally {
            canvas.restoreToCount(saved)
        }
    }

    /**
     * The color seen at pixel ([x], [y]) of the canvas: the background and the visible layers, never a stroke under the
     * finger; always opaque, as the eyedropper picks it (spec editor, KB-2). Null outside the canvas.
     */
    fun colorAt(x: Int, y: Int): Int? {
        if (x !in 0 until width || y !in 0 until height) return null
        val pixel = Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(pixel)
        canvas.translate(-x.toFloat(), -y.toFloat())
        canvas.clipRect(0, 0, width, height)
        compose(canvas, background, layers)
        val color = pixel.getPixel(0, 0)
        pixel.recycle()
        return color or OPAQUE
    }

    /** [cell] with the erasers [live] over it, in a layer of the canvas of its own as large as the frame. */
    private fun drawErasing(canvas: Canvas, cell: LayerCell, live: List<Stroke>) {
        val layer = canvas.saveLayer(RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
        compose(canvas, background = null, listOf(cell))
        live.forEach { StrokeRasterizer.draw(canvas, it) }
        canvas.restoreToCount(layer)
    }

    private fun compose(canvas: Canvas, background: FrameBackground?, cells: List<LayerCell>) {
        FrameComposer.compose(
            canvas = canvas,
            width = width,
            height = height,
            background = background,
            layers = cells.map { cell -> cell.bitmap.takeIf { cell.visible } },
            camera = CAMERA_ORIGIN,
        )
    }

    companion object {
        private const val OPAQUE = 0xFF000000.toInt()

        /** How [takeEdited] copies a cell unless told otherwise: an image that cannot be changed, null without memory. */
        val copyForSaving: (Bitmap) -> Bitmap? = { it.copy(Bitmap.Config.ARGB_8888, false) }
    }
}
