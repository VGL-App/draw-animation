package com.vgl.draw.animation.feature.editor.drawing

import kotlin.math.abs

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
 * index of its first pixel (`y * width + x`), its length and its kind ([INSIDE], [UNDER], [ON_LINE] or [LINE_EDGE]).
 * [left], [top], [right] and [bottom] (both last ones past the end) bound every run. A few runs a row for a usual
 * area, so a step of the history keeps it without packing. For a tap on a line, [tapped] is the color tapped and
 * [limit] the tolerance, in levels of a channel, that tell its smoothed edge ([LINE_EDGE]); 0 otherwise.
 */
class FillArea(
    val width: Int,
    val runs: IntArray,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
    val tapped: Int = 0,
    val limit: Int = 0,
) {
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

        /** A pixel of the line tapped: it takes the color and keeps its own alpha. */
        const val ON_LINE = 3

        /**
         * A pixel around the line tapped, with "Fill under lines": where the layer filled holds the smoothed edge of the
         * line (see-through, of the color [tapped] within [limit]) it takes the color at its own alpha, as [ON_LINE];
         * anything else gets the color under it, as [UNDER].
         */
        const val LINE_EDGE = 4

        const val RUN_SIZE = 3
    }
}

/**
 * The fill that does not spill (spec editor, KB-4), on the pixels of what is drawn, without the background: ARGB, not
 * premultiplied, row after row. Pure, so it is tested without a canvas. One rule splits the paper into areas:
 *
 * 1. The pixels within the tolerance of the one tapped are open; the others are lines. A tap on something drawn (its
 *    alpha past the tolerance) is a line tapped itself: every open pixel joined to it takes the color at its own
 *    alpha ([FillArea.ON_LINE]), no gap is closed. "Off" closes nothing either: the open pixels joined to the tap.
 * 2. Closing gaps of up to `g` pixels, `r = ceil(g / 2)`: the "core" is the open pixels whose centre is farther than
 *    `sqrt(r² + r / 2)` from the centre of every line pixel (integer division: 1, 2.24 and 4.24 px at "Small",
 *    "Medium" and "Large"), in a straight line. A gap of `g` pixels is one whose nearest line pixels across it are
 *    `g + 1` apart, centre to centre, in any direction: no chain of core pixels crosses it (measured on gaps at every
 *    angle), while an upright gap of `g + 1` pixels has core in its middle (`r + 1` from both ends) and stays open.
 *    Each part of the core joined through four neighbours is a "group": a room wider than the gap closed.
 * 3. Every open pixel within `r` steps of the core (eight neighbours, a diagonal step only between two open pixels,
 *    never through the corner of a line) belongs to the group it is fewest steps from; as near to two groups, to
 *    none (the middle of a gap). A straight wall, and the corner pixel of a right angle, are `r` steps from the core.
 *    Only the group tapped is told apart from the others: a pixel as near to two other groups counts as theirs, not
 *    as of no group (measured: the same areas).
 * 4. A tap on a pixel of one group fills that group: its core and the pixels that belong to it. A tap on a pixel of no
 *    group (a strip or a tip thinner than the gap closed, or the middle of a gap) fills the open pixels of no group
 *    joined to it.
 * 5. "Fill under lines": the pixels of the lines up to [UNDER_LINES_PX] from the area are added as [FillArea.UNDER];
 *    for a line tapped, as [FillArea.LINE_EDGE]: the layer filled tells its smoothed edge from other lines.
 *
 * Only the group tapped against all the others is worked out, so one byte a pixel holds the steps and two owners.
 * Memory, for `n` pixels: the input, 4 `n` bytes of flags and owners, 2 `n` bytes of distance.
 */
object GapFill {
    /** How far under the lines the color goes: the smoothed edge of a line, about two pixels. */
    const val UNDER_LINES_PX = 2

    /** One pixel straight, in the units of the chamfer distance; [DIAGONAL] is one diagonal step. */
    private const val STRAIGHT = 3
    private const val DIAGONAL = 4

    /** Distances stop growing here: only distances up to a few pixels are ever asked. */
    private const val FAR = Short.MAX_VALUE.toInt()

    /** In the byte of a pixel: its steps from the core (low four bits, [NO_STEP] when farther than `r`), its owners. */
    private const val STEP_MASK = 0x0F
    private const val NO_STEP = 0x0F
    private const val TAPPED = 0x10
    private const val OTHER = 0x20
    private const val OWNERS = TAPPED or OTHER

    /**
     * The area of a tap on pixel ([x], [y]) of [pixels], [width] x [height]. Null when the tap is outside.
     */
    fun area(pixels: IntArray, width: Int, height: Int, x: Int, y: Int, spec: FillSpec): FillArea? {
        if (x !in 0 until width || y !in 0 until height) return null
        val size = width * height
        val seed = y * width + x
        val tapped = pixels[seed]
        val limit = (spec.tolerancePercent.coerceIn(0, 100) * 255 + 50) / 100
        val open = BooleanArray(size)
        for (i in 0 until size) open[i] = near(pixels[i], tapped, limit)
        val radius = (spec.closeGapsPx.coerceAtLeast(0) + 1) / 2
        val distance = ShortArray(size)
        val inside = BooleanArray(size)
        val onLine = tapped ushr 24 > limit
        if (radius == 0 || onLine) {
            floodInto(width, height, seed, inside) { open[it] }
        } else {
            closedArea(open, distance, inside, width, height, x, y, radius)
        }
        val reach = UNDER_LINES_PX * STRAIGHT
        if (spec.underLines) distanceTo(distance, width, height) { inside[it] }
        // A tap on a line: the layer filled tells its smoothed edge (FillStep), by the color tapped.
        val edgeOf = if (onLine) tapped else 0
        return runsOf(width, height, edgeOf, if (onLine) limit else 0) { index ->
            val near = spec.underLines && !open[index] && distance[index] <= reach
            when {
                inside[index] -> if (onLine) FillArea.ON_LINE else FillArea.INSIDE
                !near -> 0
                onLine -> FillArea.LINE_EDGE
                else -> FillArea.UNDER
            }
        }
    }

    /** Steps 2 to 4 of [GapFill]: the area into [inside], with [distance] to work in. */
    private fun closedArea(
        open: BooleanArray,
        distance: ShortArray,
        inside: BooleanArray,
        width: Int,
        height: Int,
        x: Int,
        y: Int,
        radius: Int,
    ) {
        val size = open.size
        val core = BooleanArray(size)
        farFromLines(open, distance, core, width, height, radius)
        val seed = y * width + x
        // The groups nearest to the tap: the first one's core into [inside], for now.
        val nearest = nearestCores(open, core, width, height, x, y, radius)
        if (nearest.isNotEmpty()) floodInto(width, height, nearest[0], inside) { core[it] }
        val tie = nearest.any { !inside[it] }
        val owner = ByteArray(size)
        for (i in 0 until size) {
            owner[i] = when {
                core[i] && inside[i] -> TAPPED
                core[i] -> OTHER
                else -> NO_STEP
            }.toByte()
        }
        stepFromCore(open, owner, width, height, radius)
        if (nearest.isNotEmpty() && !tie) {
            // The group tapped: every pixel that belongs to it alone.
            for (i in 0 until size) {
                val o = owner[i].toInt()
                inside[i] = open[i] && o and STEP_MASK != NO_STEP && o and OWNERS == TAPPED
            }
            return
        }
        // No group: the open pixels of no group joined to the tap.
        inside.fill(false)
        floodInto(width, height, seed, inside) {
            val o = owner[it].toInt()
            open[it] && (o and STEP_MASK == NO_STEP || o and OWNERS == OWNERS)
        }
    }

    /**
     * Step 2 of [GapFill]: into [core], the open pixels whose centre is farther than `sqrt(r² + r / 2)` from the centre of
     * every line pixel, in a straight line (Euclid, compared squared, no root). [horizontal] is worked in: for each
     * pixel, how far along its row the nearest line pixel is, up to `r + 1`; then the rows up to `r` above and below
     * are looked at, as no line pixel farther than that can be nearer than the limit.
     */
    private fun farFromLines(
        open: BooleanArray,
        horizontal: ShortArray,
        core: BooleanArray,
        width: Int,
        height: Int,
        radius: Int,
    ) {
        val far = radius + 1
        for (row in 0 until height) {
            var last = -1
            for (column in 0 until width) {
                val i = row * width + column
                if (!open[i]) last = column
                horizontal[i] = (if (last < 0) far else minOf(far, column - last)).toShort()
            }
            last = -1
            for (column in width - 1 downTo 0) {
                val i = row * width + column
                if (!open[i]) last = column
                if (last >= 0) horizontal[i] = minOf(horizontal[i].toInt(), last - column).toShort()
            }
        }
        val limit = radius * radius + radius / 2
        for (row in 0 until height) {
            for (column in 0 until width) {
                val i = row * width + column
                if (!open[i]) continue
                var isCore = true
                for (dy in -radius..radius) {
                    val other = row + dy
                    if (other !in 0 until height) continue
                    val h = horizontal[other * width + column].toInt()
                    if (h * h + dy * dy <= limit) {
                        isCore = false
                        break
                    }
                }
                core[i] = isCore
            }
        }
    }

    /**
     * The core pixels fewest steps from ([x], [y]) through open pixels (eight neighbours, as [walk]), within [steps]
     * steps; empty when there is none.
     */
    private fun nearestCores(
        open: BooleanArray,
        core: BooleanArray,
        width: Int,
        height: Int,
        x: Int,
        y: Int,
        steps: Int,
    ): IntArray {
        var found = IntArray(4)
        var count = 0
        var foundLayer = -1
        walk(open, width, height, x, y, steps) { index, layer ->
            if (foundLayer >= 0 && layer > foundLayer) return@walk false
            if (core[index]) {
                if (count == found.size) found = found.copyOf(count * 2)
                found[count++] = index
                foundLayer = layer
            }
            true
        }
        return found.copyOf(count)
    }

    /**
     * Step 3 of [GapFill]: sweeps [radius] times; a pixel not reached yet takes the step one past its neighbours
     * reached in the sweep before, and all their owners (both owners: as near to two groups). The core holds step 0.
     */
    private fun stepFromCore(open: BooleanArray, owner: ByteArray, width: Int, height: Int, radius: Int) {
        for (step in 1..radius) {
            val before = step - 1
            for (row in 0 until height) {
                for (column in 0 until width) {
                    val i = row * width + column
                    if (!open[i] || owner[i].toInt() and STEP_MASK != NO_STEP) continue
                    var owners = 0
                    for (sy in -1..1) {
                        val nRow = row + sy
                        if (nRow !in 0 until height) continue
                        for (sx in -1..1) {
                            if (sx == 0 && sy == 0) continue
                            val nColumn = column + sx
                            if (nColumn !in 0 until width) continue
                            val j = nRow * width + nColumn
                            if (!open[j]) continue
                            // A diagonal step only between two open pixels.
                            if (sx != 0 && sy != 0 && (!open[row * width + nColumn] || !open[nRow * width + column])) {
                                continue
                            }
                            val o = owner[j].toInt()
                            if (o and STEP_MASK == before) owners = owners or (o and OWNERS)
                        }
                    }
                    if (owners != 0) owner[i] = (step or owners).toByte()
                }
            }
        }
    }

    /**
     * Visits the open pixels from ([x], [y]) outwards, nearest first, through eight neighbours, within [steps] steps,
     * with the number of steps to each; [visit] answers false to stop. A diagonal step needs both pixels beside it
     * open. Works in a square of its own, so it costs nothing of the canvas size.
     */
    private inline fun walk(
        open: BooleanArray,
        width: Int,
        height: Int,
        x: Int,
        y: Int,
        steps: Int,
        visit: (index: Int, layer: Int) -> Boolean,
    ) {
        val side = 2 * steps + 1
        val layers = IntArray(side * side) { -1 }
        val queue = IntArray(side * side)
        var head = 0
        var tail = 0
        queue[tail++] = steps * side + steps
        layers[steps * side + steps] = 0
        while (head < tail) {
            val local = queue[head++]
            val dx = local % side - steps
            val dy = local / side - steps
            val layer = layers[local]
            if (!visit((y + dy) * width + x + dx, layer)) return
            if (layer == steps) continue
            for (sy in -1..1) {
                for (sx in -1..1) {
                    if (sx == 0 && sy == 0) continue
                    val nColumn = x + dx + sx
                    val nRow = y + dy + sy
                    if (nColumn !in 0 until width || nRow !in 0 until height) continue
                    val next = (dy + sy + steps) * side + dx + sx + steps
                    if (layers[next] >= 0 || !open[nRow * width + nColumn]) continue
                    // A diagonal step only between two open pixels.
                    if (sx != 0 && sy != 0) {
                        if (!open[(y + dy) * width + nColumn] || !open[nRow * width + x + dx]) continue
                    }
                    layers[next] = layer + 1
                    queue[tail++] = next
                }
            }
        }
    }

    /** Whether two colors are within [limit] of each other on alpha and on every premultiplied channel. */
    private fun near(a: Int, b: Int, limit: Int): Boolean {
        val alphaA = a ushr 24
        val alphaB = b ushr 24
        return abs(alphaA - alphaB) <= limit &&
            abs(channel(a, 16, alphaA) - channel(b, 16, alphaB)) <= limit &&
            abs(channel(a, 8, alphaA) - channel(b, 8, alphaB)) <= limit &&
            abs(channel(a, 0, alphaA) - channel(b, 0, alphaB)) <= limit
    }

    /**
     * Whether two colors are within [limit] of each other on every channel, not premultiplied, whatever their alpha. An
     * image keeps a see-through pixel premultiplied, rounded again each time something is drawn over it (measured:
     * `0x4A18181F` where two strokes of the ink `0x1E1E24` cross, two levels off): read back, a channel may be off by
     * two and a half levels of the premultiplied value, `2.5 × 255 / alpha`, plus one; each color adds that to [limit].
     */
    internal fun sameColor(a: Int, b: Int, limit: Int): Boolean {
        val within = limit + rounding(a ushr 24) + rounding(b ushr 24)
        return abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) <= within &&
            abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) <= within &&
            abs((a and 0xFF) - (b and 0xFF)) <= within
    }

    /** How far a channel of a pixel of [alpha] may be off once read back from an image (0 for a clear pixel). */
    private fun rounding(alpha: Int): Int = if (alpha == 0) 0 else (READ_BACK_OFF + alpha - 1) / alpha + 1

    /** The channel at [shift] of [color], premultiplied by [alpha]. */
    private fun channel(color: Int, shift: Int, alpha: Int): Int = (color shr shift and 0xFF) * alpha / 255

    /**
     * Marks in [filled] the pixels where [mask] holds joined to [seed] through their four neighbours, row by row in
     * spans; pixels marked already stop it.
     */
    private inline fun floodInto(
        width: Int,
        height: Int,
        seed: Int,
        filled: BooleanArray,
        marked: (Int) -> Unit = {},
        mask: (Int) -> Boolean,
    ) {
        if (filled[seed] || !mask(seed)) return
        var stack = IntArray(256)
        var top = 0
        stack[top++] = seed
        while (top > 0) {
            val index = stack[--top]
            if (filled[index]) continue
            val y = index / width
            val rowStart = y * width
            var left = index
            while (left > rowStart && !filled[left - 1] && mask(left - 1)) left--
            var right = index
            while (right < rowStart + width - 1 && !filled[right + 1] && mask(right + 1)) right++
            for (i in left..right) {
                filled[i] = true
                marked(i)
            }
            for (step in -1..1 step 2) {
                if (y + step !in 0 until height) continue
                val offset = step * width
                var inSpan = false
                for (i in left..right) {
                    val n = i + offset
                    val candidate = !filled[n] && mask(n)
                    if (candidate && !inSpan) {
                        if (top == stack.size) stack = stack.copyOf(stack.size * 2)
                        stack[top++] = n
                    }
                    inSpan = candidate
                }
            }
        }
    }

    /**
     * Writes into [distance], for every pixel, its chamfer distance (3 a pixel straight, 4 diagonal) to the nearest
     * pixel where [from] holds.
     */
    private inline fun distanceTo(distance: ShortArray, width: Int, height: Int, from: (Int) -> Boolean) {
        for (i in distance.indices) distance[i] = if (from(i)) 0 else FAR.toShort()
        for (y in 0 until height) {
            for (x in 0 until width) {
                val i = y * width + x
                var d = distance[i].toInt()
                if (d == 0) continue
                if (x > 0) d = minOf(d, distance[i - 1] + STRAIGHT)
                if (y > 0) {
                    d = minOf(d, distance[i - width] + STRAIGHT)
                    if (x > 0) d = minOf(d, distance[i - width - 1] + DIAGONAL)
                    if (x < width - 1) d = minOf(d, distance[i - width + 1] + DIAGONAL)
                }
                distance[i] = minOf(d, FAR).toShort()
            }
        }
        for (y in height - 1 downTo 0) {
            for (x in width - 1 downTo 0) {
                val i = y * width + x
                var d = distance[i].toInt()
                if (d == 0) continue
                if (x < width - 1) d = minOf(d, distance[i + 1] + STRAIGHT)
                if (y < height - 1) {
                    d = minOf(d, distance[i + width] + STRAIGHT)
                    if (x < width - 1) d = minOf(d, distance[i + width + 1] + DIAGONAL)
                    if (x > 0) d = minOf(d, distance[i + width - 1] + DIAGONAL)
                }
                distance[i] = minOf(d, FAR).toShort()
            }
        }
    }

    /** The runs of the pixels whose [kindOf] is not 0, row after row; [tapped] and [limit] as [FillArea] keeps them. */
    private inline fun runsOf(width: Int, height: Int, tapped: Int, limit: Int, kindOf: (Int) -> Int): FillArea {
        var runs = IntArray(RUNS_START)
        var count = 0
        var left = width
        var top = height
        var right = 0
        var bottom = 0
        for (y in 0 until height) {
            var x = 0
            while (x < width) {
                val i = y * width + x
                val kind = kindOf(i)
                if (kind == 0) {
                    x++
                    continue
                }
                var end = x + 1
                while (end < width && kindOf(y * width + end) == kind) end++
                if (count + FillArea.RUN_SIZE > runs.size) runs = runs.copyOf(runs.size * 2)
                runs[count] = i
                runs[count + 1] = end - x
                runs[count + 2] = kind
                count += FillArea.RUN_SIZE
                left = minOf(left, x)
                right = maxOf(right, end)
                top = minOf(top, y)
                bottom = y + 1
                x = end
            }
        }
        return FillArea(width, runs.copyOf(count), left, top, right, bottom, tapped, limit)
    }

    private const val RUNS_START = 3 * 1024

    /** Two and a half levels of a premultiplied channel, times 255: how far a see-through pixel may be off. */
    private const val READ_BACK_OFF = 638
}
