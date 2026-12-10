package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId

/**
 * One tap of the fill tool on the cell of [layerId] (spec editor, KB-4): one step of the history. [before] is what the
 * cell showed in the box of the area before the fill: undo puts it back. Redo paints the area in [argb] again. Not
 * built yet (plan T-024, tests first): the runs are always kept, never packed.
 */
class FillStep(
    override val frameId: FrameId,
    val layerId: LayerId,
    private val area: FillArea,
    val argb: Int,
    val before: CellPatch,
) : EditorStep {
    override val label: String = "fill"

    /** How many runs the area has. */
    val runCount: Int = area.runs.size / FillArea.RUN_SIZE

    /** Whether the runs are kept as they are, not packed. */
    val runsKept: Boolean get() = true

    /** The size of the packed runs, 0 while they are kept as they are. */
    val packedBytes: Int get() = 0

    override suspend fun prepare(codec: PatchCodec): Boolean = before.prepare(codec)

    override fun undo(frame: FrameContent?): Boolean {
        if (frame == null || frame.frameId != frameId) return false
        val cell = frame.layers.firstOrNull { it.layerId == layerId } ?: return false
        return before.restore(cell, frame.width, frame.height)
    }

    override fun redo(frame: FrameContent?): Boolean {
        if (frame == null || frame.frameId != frameId) return false
        return frame.paintFill(layerId, area, argb)
    }

    override suspend fun pack(codec: PatchCodec) {
        before.pack(codec)
    }

    companion object {
        /** Runs of more ints than this (256 KB) are packed with the step. */
        const val PACK_RUNS_ABOVE = 65_536
    }
}

/**
 * Fills the area tapped at pixel ([x], [y]) in [argb] into the cell of [layerId], and gives the step that takes it
 * back (spec editor, KB-4). Not built yet (plan T-024, tests first): always null.
 */
@Suppress("UNUSED_PARAMETER")
fun FrameContent.commitFill(layerId: LayerId, x: Int, y: Int, spec: FillSpec, argb: Int): FillStep? = null

/** Paints [area] in [argb] into the cell of [layerId], as [commitFill] does. Not built yet: always false. */
@Suppress("UNUSED_PARAMETER")
internal fun FrameContent.paintFill(layerId: LayerId, area: FillArea, argb: Int): Boolean = false
