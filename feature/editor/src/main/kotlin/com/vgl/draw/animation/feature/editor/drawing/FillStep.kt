package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.Deflater
import java.util.zip.Inflater

/**
 * One tap of the fill tool on the cell of [layerId] (spec editor, KB-4): one step of the history. [before] is what the
 * cell showed in the box of the area before the fill: undo puts it back. Redo paints the area in [argb] again over those
 * same pixels, which gives the same result. The area is kept as runs: a few runs a row for a usual area; an area of
 * many small pieces (dots of chalk left out of it) has more than [PACK_RUNS_ABOVE] ints of runs, which [pack] packs
 * with the step.
 */
class FillStep(
    override val frameId: FrameId,
    val layerId: LayerId,
    area: FillArea,
    val argb: Int,
    val before: CellPatch,
) : EditorStep {
    override val label: String = "fill"

    private val width = area.width
    private val left = area.left
    private val top = area.top
    private val right = area.right
    private val bottom = area.bottom
    private val tapped = area.tapped
    private val limit = area.limit

    /** How many runs the area has. */
    val runCount: Int = area.runs.size / FillArea.RUN_SIZE

    private var kept: FillArea? = area
    private var packed: ByteArray? = null

    /** Whether the runs are kept as they are, not packed. */
    val runsKept: Boolean get() = kept != null

    /** The size of the packed runs, 0 while they are kept as they are. */
    val packedBytes: Int get() = packed?.size ?: 0

    override suspend fun prepare(codec: PatchCodec): Boolean = before.prepare(codec)

    override fun undo(frame: FrameContent?): Boolean {
        if (frame == null || frame.frameId != frameId) return false
        val cell = frame.layers.firstOrNull { it.layerId == layerId } ?: return false
        return before.restore(cell, frame.width, frame.height)
    }

    override fun redo(frame: FrameContent?): Boolean {
        if (frame == null || frame.frameId != frameId) return false
        // Unpacked for this redo only: the step stays small.
        val area = kept ?: FillArea(width, unpackRuns(checkNotNull(packed)), left, top, right, bottom, tapped, limit)
        return frame.paintFill(layerId, area, argb)
    }

    override suspend fun pack(codec: PatchCodec) {
        before.pack(codec)
        val area = kept ?: return
        if (area.runs.size <= PACK_RUNS_ABOVE) return
        packed = packRuns(area.runs)
        kept = null
    }

    companion object {
        /** Runs of more ints than this (256 KB) are packed with the step. */
        const val PACK_RUNS_ABOVE = 65_536

        /** The runs, each start as the step from the start before (small, repeated numbers), deflated. */
        private fun packRuns(runs: IntArray): ByteArray {
            val steps = runs.copyOf()
            for (i in steps.size - FillArea.RUN_SIZE downTo FillArea.RUN_SIZE step FillArea.RUN_SIZE) {
                steps[i] -= steps[i - FillArea.RUN_SIZE]
            }
            val bytes = ByteBuffer.allocate(steps.size * Int.SIZE_BYTES)
            bytes.asIntBuffer().put(steps)
            val deflater = Deflater(Deflater.BEST_SPEED)
            try {
                deflater.setInput(bytes.array())
                deflater.finish()
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(CHUNK)
                while (!deflater.finished()) out.write(chunk, 0, deflater.deflate(chunk))
                return out.toByteArray()
            } finally {
                deflater.end()
            }
        }

        private fun unpackRuns(packed: ByteArray): IntArray {
            val inflater = Inflater()
            try {
                inflater.setInput(packed)
                val out = ByteArrayOutputStream()
                val chunk = ByteArray(CHUNK)
                while (!inflater.finished()) out.write(chunk, 0, inflater.inflate(chunk))
                val bytes = ByteBuffer.wrap(out.toByteArray())
                val runs = IntArray(bytes.remaining() / Int.SIZE_BYTES).also { bytes.asIntBuffer().get(it) }
                for (i in FillArea.RUN_SIZE until runs.size step FillArea.RUN_SIZE) {
                    runs[i] +=
                        runs[i - FillArea.RUN_SIZE]
                }
                return runs
            } finally {
                inflater.end()
            }
        }

        private const val CHUNK = 64 * 1024
    }
}

/**
 * Fills the area tapped at pixel ([x], [y]) in [argb], made opaque, into the cell of [layerId], and gives the step that
 * takes it back (spec editor, KB-4). The area is found on what the visible layers show, without the background
 * ([FrameContent.findFillArea], [GapFill]); its own pixels take the color, the pixels of "Fill under lines" get it under
 * what the cell holds there, and only where the cell holds something: the color never covers a line of another layer.
 * A line tapped takes the color at the alpha of each of its pixels in the cell, smoothed edge included (the
 * see-through pixels around it of the color tapped, in the cell): it is not made thicker, and a line of another layer
 * is not recolored. Null, and nothing changes, when the tap is outside the canvas, the frame has no such layer, or the
 * fill changes no pixel. Throws [OutOfMemoryError] when the area cannot be looked for; nothing has changed then.
 */
fun FrameContent.commitFill(layerId: LayerId, x: Int, y: Int, spec: FillSpec, argb: Int): FillStep? {
    val cell = layers.firstOrNull { it.layerId == layerId } ?: return null
    if (x !in 0 until width || y !in 0 until height) return null
    val area = findFillArea(visiblePixels(), width, height, x, y, spec) ?: return null
    if (area.runs.isEmpty()) return null
    val color = argb or OPAQUE
    val image = cell.bitmap
    val box = if (image != null) readBox(image, area) else IntArray(boxSize(area))
    if (!fillBox(box, area, color)) return null
    val before = CellPatch.capture(cell, Rect(area.left, area.top, area.right, area.bottom), copyArea)
    writeBox(cell, area, box)
    return FillStep(frameId, layerId, area, color, before)
}

/** Paints [area] in [argb] into the cell of [layerId], as [commitFill] does. False when the frame has no such layer. */
internal fun FrameContent.paintFill(layerId: LayerId, area: FillArea, argb: Int): Boolean {
    val cell = layers.firstOrNull { it.layerId == layerId } ?: return false
    val image = cell.bitmap
    val box = if (image != null) readBox(image, area) else IntArray(boxSize(area))
    fillBox(box, area, argb)
    writeBox(cell, area, box)
    return true
}

private fun boxSize(area: FillArea): Int = (area.right - area.left) * (area.bottom - area.top)

/** The pixels of [image] in the box of [area], read at once. */
private fun readBox(image: Bitmap, area: FillArea): IntArray {
    val boxWidth = area.right - area.left
    val box = IntArray(boxSize(area))
    image.getPixels(box, 0, boxWidth, area.left, area.top, boxWidth, area.bottom - area.top)
    return box
}

/** Writes [box] into the cell, which gets an image when it has none. */
private fun FrameContent.writeBox(cell: LayerCell, area: FillArea, box: IntArray) {
    val image = cell.bitmap ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { cell.bitmap = it }
    val boxWidth = area.right - area.left
    image.setPixels(box, 0, boxWidth, area.left, area.top, boxWidth, area.bottom - area.top)
    cell.edited = true
}

/** Fills [area] in [box], the pixels of its box; true when any pixel changed. */
private fun fillBox(box: IntArray, area: FillArea, argb: Int): Boolean {
    val boxWidth = area.right - area.left
    var changed = false
    area.forEachPixel { index, kind ->
        val local = (index / area.width - area.top) * boxWidth + index % area.width - area.left
        val pixel = box[local]
        val next = filled(pixel, kind, argb, area)
        // The image keeps its pixels premultiplied: a see-through pixel read back may differ from the color written
        // and still be the same pixel.
        if (premultiplied(next) != premultiplied(pixel)) {
            box[local] = next
            changed = true
        }
    }
    return changed
}

/** [argb] premultiplied by its alpha, rounded as the image does. */
private fun premultiplied(argb: Int): Int {
    val alpha = argb ushr 24
    fun channel(shift: Int): Int {
        val product = (argb shr shift and 0xFF) * alpha + 128
        return (product + (product shr 8)) shr 8
    }
    return argb and OPAQUE or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
}

/**
 * A pixel of the cell once filled: the color itself inside the area, the color under it on the lines, the color at the
 * pixel's own alpha on the line tapped and on its smoothed edge in the cell (nothing where the cell holds nothing: a
 * line of another layer).
 */
private fun filled(pixel: Int, kind: Int, argb: Int, area: FillArea): Int {
    if (kind == FillArea.INSIDE) return argb
    val alpha = pixel ushr 24
    // Its own edge: see-through, or solid and off by rounding where strokes cross, of the color tapped.
    val ownEdge = kind == FillArea.LINE_EDGE && alpha > 0 && GapFill.sameColor(pixel, area.tapped, area.limit)
    if (kind == FillArea.ON_LINE || ownEdge) return if (alpha == 0) pixel else argb and RGB or (alpha shl 24)
    // Under nothing: the color would cover a line of another layer.
    if (alpha == 0 || alpha == 255) return pixel
    val rest = 255 - alpha
    fun mix(shift: Int): Int = ((pixel shr shift and 0xFF) * alpha + (argb shr shift and 0xFF) * rest + 127) / 255
    return OPAQUE or (mix(16) shl 16) or (mix(8) shl 8) or mix(0)
}

/** What the visible layers show, without the background, as ARGB pixels row after row. */
private fun FrameContent.visiblePixels(): IntArray {
    val pixels = IntArray(width * height)
    val shown = layers.filter { it.visible }.mapNotNull { it.bitmap }
    when (shown.size) {
        0 -> Unit
        1 -> shown.single().getPixels(pixels, 0, width, 0, 0, width, height)
        else -> {
            val together = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(together)
            shown.forEach { canvas.drawBitmap(it, 0f, 0f, null) }
            together.getPixels(pixels, 0, width, 0, 0, width, height)
            together.recycle()
        }
    }
    return pixels
}

private const val OPAQUE = 0xFF000000.toInt()
private const val RGB = 0x00FFFFFF
