package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.CAMERA_ORIGIN
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.core.project.render.FrameComposer
import com.vgl.draw.animation.core.project.render.cameraMatrix

/**
 * One layer of the open frame. [bitmap] is null for an empty cell: the image, 8 MB at 1080p, is only made by the first
 * stroke. [edited] is true once a stroke was drawn on it since the frame was read, or since its image was last taken
 * for saving ([FrameContent.takeEdited]).
 */
class LayerCell(val layerId: LayerId, visible: Boolean, bitmap: Bitmap?) {
    /** Follows the layer's switch in the project ([FrameContent.arrange]): a hidden cell is not drawn. */
    var visible: Boolean = visible
        internal set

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
 * The frame shows the whole canvas, not through the virtual camera of the project: a stroke has to land under the
 * finger (plan T-019, section 8). Only [draw] takes a camera, for the camera tool, which draws nothing (plan T-037).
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
    layers: List<LayerCell>,
    private val copyImage: (Bitmap) -> Bitmap? = copyForSaving,
    internal val copyArea: (Bitmap, Rect) -> Bitmap = CellPatch.copyForUndo,
    internal val findFillArea: FillAreaFinder = GapFill::area,
) {
    /** The cells drawn, bottom to top, in the order and with the switches of the project's layers ([arrange]). */
    var layers: List<LayerCell> = layers
        private set

    /**
     * Cells of layers the project no longer has (an add of a layer undone, plan T-027): not drawn, but still saved
     * ([takeEdited], [cells]), and put back as they are when the layer comes back. Every one is kept as long as this
     * frame, also once written: a write may still fail and mark it again, and its image is what the disk has.
     */
    private var detached: List<LayerCell> = emptyList()

    /** Every cell in memory: [layers], then the detached ones. Saving and its marks go over all of them. */
    val cells: List<LayerCell> get() = layers + detached

    /**
     * Puts the cells in the order of [projectLayers], bottom to top, with their switches. A cell kept is the same
     * object with the same image; a layer without a cell here gets its detached cell back, or an empty one (no image
     * is made); a cell whose layer is not in [projectLayers] is detached. On the main thread, as [commit].
     */
    fun arrange(projectLayers: List<Layer>) {
        val known = cells.associateBy { it.layerId }
        layers = projectLayers.map { layer ->
            (known[layer.id] ?: LayerCell(layer.id, layer.visible, bitmap = null)).also { it.visible = layer.visible }
        }
        val ids = projectLayers.mapTo(HashSet()) { it.id }
        detached = known.values.filter { it.layerId !in ids }
    }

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
        for (cell in cells) {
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
     * right after it; it is only drawn with [live]. [activeOverlay] draws over the active layer in a layer of the
     * canvas of its own, as the eraser: a selection being dragged puts back what is under it there (plan T-062).
     * [underlay], the onion skin (plan T-029), draws right over the background, under every layer; it never goes into
     * a cell, so neither saving nor [colorAt] sees it. Through [camera] go a photo of the background, the underlay and
     * the layers, as in playback and the exported file; strokes, erasers and overlays only come without one.
     */
    fun draw(
        canvas: Canvas,
        activeLayer: LayerId,
        live: Stroke?,
        eraseAll: Boolean = false,
        mirror: Stroke? = null,
        activeOverlay: ((Canvas) -> Unit)? = null,
        underlay: ((Canvas) -> Unit)? = null,
        camera: CameraKey = CAMERA_ORIGIN,
    ) {
        val saved = canvas.save()
        try {
            // The background fills the whole clip, so the clip has to be the frame.
            canvas.clipRect(0, 0, width, height)
            val strokes = if (live == null) emptyList() else listOfNotNull(live, mirror)
            // The background, then the onion skin (plan T-029) under every layer, whichever way they are drawn.
            compose(canvas, background, emptyList(), camera)
            if (underlay != null) {
                val under = canvas.save()
                canvas.concat(cameraMatrix(camera, width, height))
                underlay(canvas)
                canvas.restoreToCount(under)
            }
            if (live != null && live.brush.erase && eraseAll) {
                layers.filter { it.visible && it.bitmap != null }.forEach { drawErasing(canvas, it, strokes) }
                return
            }
            val activeIndex = layers.indexOfFirst { it.layerId == activeLayer }
            val upTo = if (activeIndex < 0) layers.size else activeIndex + 1
            val liveShows = live != null && activeIndex >= 0 && layers[activeIndex].visible
            val overlayShows = activeOverlay != null && activeIndex >= 0 && layers[activeIndex].visible
            if (activeOverlay != null && overlayShows) {
                // The selection dragged (plan T-062): drawn into the active layer only, so it may replace its pixels.
                compose(canvas, background = null, layers.subList(0, activeIndex))
                val layer = canvas.saveLayer(RectF(0f, 0f, width.toFloat(), height.toFloat()), null)
                compose(canvas, background = null, listOf(layers[activeIndex]))
                activeOverlay(canvas)
                canvas.restoreToCount(layer)
            } else if (live != null && liveShows && live.brush.erase) {
                compose(canvas, background = null, layers.subList(0, activeIndex))
                drawErasing(canvas, layers[activeIndex], strokes)
            } else {
                compose(canvas, background = null, layers.subList(0, upTo), camera)
                if (liveShows) strokes.forEach { StrokeRasterizer.draw(canvas, it) }
            }
            compose(canvas, background = null, layers.subList(upTo, layers.size), camera)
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

    private fun compose(
        canvas: Canvas,
        background: FrameBackground?,
        cells: List<LayerCell>,
        camera: CameraKey = CAMERA_ORIGIN,
    ) {
        FrameComposer.compose(
            canvas = canvas,
            width = width,
            height = height,
            background = background,
            layers = cells.map { cell -> cell.bitmap.takeIf { cell.visible } },
            camera = camera,
        )
    }

    companion object {
        private const val OPAQUE = 0xFF000000.toInt()

        /** How [takeEdited] copies a cell unless told otherwise: an image that cannot be changed, null without memory. */
        val copyForSaving: (Bitmap) -> Bitmap? = { it.copy(Bitmap.Config.ARGB_8888, false) }
    }
}
