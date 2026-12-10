package com.vgl.draw.animation.feature.editor.drawing

/**
 * How the fill tool finds its area (spec editor, KB-4): gaps in the lines up to [closeGapsPx] wide are closed (0: none
 * is), a pixel belongs to the area when its color is within [tolerancePercent] of the pixel tapped, and with
 * [underLines] the color also goes [GapFill.UNDER_LINES_PX] under the lines around the area.
 */
data class FillSpec(val closeGapsPx: Int, val tolerancePercent: Int, val underLines: Boolean)

/** Finds the area of a fill, as [GapFill.area] does; a test gives one that runs out of memory. */
typealias FillAreaFinder = (pixels: IntArray, width: Int, height: Int, x: Int, y: Int, spec: FillSpec) -> FillArea?

/**
 * The pixels a fill changes, as runs along the rows of a canvas [width] pixels wide: [runs] holds, run after run, the
 * index of its first pixel (`y * width + x`), its length and its kind ([INSIDE] or [UNDER]). [left], [top], [right]
 * and [bottom] (both last ones past the end) bound every run. A few runs a row for a usual area, so a step of the
 * history keeps it without packing.
 */
class FillArea(val width: Int, val runs: IntArray, val left: Int, val top: Int, val right: Int, val bottom: Int) {
    /** How many pixels the runs hold, of [kind]. */
    fun count(kind: Int): Int {
        var total = 0
        for (i in runs.indices step RUN_SIZE) if (runs[i + 2] == kind) total += runs[i + 1]
        return total
    }

    /** Calls [action] with the index and the kind of every pixel of the runs. */
    inline fun forEachPixel(action: (index: Int, kind: Int) -> Unit) {
        for (i in runs.indices step RUN_SIZE) {
            val start = runs[i]
            val kind = runs[i + 2]
            for (index in start until start + runs[i + 1]) action(index, kind)
        }
    }

    companion object {
        /** A pixel of the area itself: it takes the color. */
        const val INSIDE = 1

        /** A pixel of a line around the area: the color goes under it ("Fill under lines"). */
        const val UNDER = 2

        const val RUN_SIZE = 3
    }
}

/**
 * The fill that does not spill (spec editor, KB-4), on the pixels of what is drawn, without the background: ARGB, not
 * premultiplied, row after row. Pure, so it is tested without a canvas. Not built yet (plan T-024, tests first).
 */
object GapFill {
    /** How far under the lines the color goes: the smoothed edge of a line, about two pixels. */
    const val UNDER_LINES_PX = 2

    /**
     * The area of a tap on pixel ([x], [y]) of [pixels], [width] x [height]. Null when the tap is outside.
     */
    @Suppress("UNUSED_PARAMETER")
    fun area(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, spec: FillSpec): FillArea? = null
}
