package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId

/**
 * Something drawn at once into the box [before] covers on the cell of [layerId]: a shape or a text (spec editor,
 * KB-5). [before] is what the box showed before, [after] what it showed after: undo puts [before] back, redo puts
 * [after] back, so redo needs neither the shape nor the font again.
 */
class PatchStep(
    override val frameId: FrameId,
    val layerId: LayerId,
    override val label: String,
    val before: CellPatch,
    val after: CellPatch,
) : EditorStep {
    override suspend fun prepare(codec: PatchCodec): Boolean = before.prepare(codec)

    override suspend fun prepareRedo(codec: PatchCodec): Boolean = after.prepare(codec)

    override fun undo(frame: FrameContent?): Boolean = put(frame, before)

    override fun redo(frame: FrameContent?): Boolean = put(frame, after)

    private fun put(frame: FrameContent?, patch: CellPatch): Boolean {
        if (frame == null || frame.frameId != frameId) return false
        val cell = frame.layers.firstOrNull { it.layerId == layerId } ?: return false
        return patch.restore(cell, frame.width, frame.height)
    }

    override suspend fun pack(codec: PatchCodec) {
        before.pack(codec)
        after.pack(codec)
    }
}

/**
 * Draws with [draw] into the cell of [layerId], only inside [box] (cut to the canvas), and gives the step that takes
 * it back, named [label]. The cell gets an image when it has none. Null, and nothing changes, when the frame has no
 * such layer or the box lies wholly beside the canvas. When memory is too short to keep the box, the drawing is still
 * done and the step's patch is [CellPatch.lost], as a stroke's (plan T-061).
 */
fun FrameContent.commitPatch(layerId: LayerId, box: Rect, label: String, draw: (Canvas) -> Unit): PatchStep? {
    if (SKELETON) return null
    val cell = layers.firstOrNull { it.layerId == layerId } ?: return null
    val area = Rect(box)
    if (!area.intersect(0, 0, width, height) || area.isEmpty) return null
    val before = CellPatch.capture(cell, area, copyArea)
    val image = cell.bitmap ?: Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { cell.bitmap = it }
    val canvas = Canvas(image)
    canvas.clipRect(area)
    draw(canvas)
    cell.edited = true
    val after = CellPatch.capture(cell, area, copyArea)
    return PatchStep(frameId, layerId, label, before, after)
}

/** Trial skeleton only: true until the code commit. */
internal val SKELETON: Boolean get() = System.getProperty("t025.full") == null
