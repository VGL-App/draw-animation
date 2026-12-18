package com.vgl.draw.animation.feature.editor.drawing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The fill that does not spill (plan T-024, section 4; spec editor, KB-4, criteria 2 and 4) on test images made of
 * hard lines: a square ring of [LINE] pixels thick, its inside [INNER] x [INNER] pixels, with a gap of a given width
 * cut through its right side. Pure: no canvas.
 */
class GapFillTest {
    private val medium = FillSpec(closeGapsPx = 4, tolerancePercent = 20, underLines = false)

    /**
     * A canvas of [SIZE] x [SIZE] transparent pixels with the ring in [color], its inside from ([RING] + [LINE]) to
     * ([RING] + [LINE] + [INNER]) on both axes, and a gap of [gap] pixels (0: none) in the middle of its right side.
     */
    private fun ring(gap: Int, color: Int = INK): IntArray {
        val pixels = IntArray(SIZE * SIZE)
        val outer = RING until RING + INNER + 2 * LINE
        for (y in outer) {
            for (x in outer) {
                val inLine = x < RING + LINE || x >= RING + LINE + INNER || y < RING + LINE || y >= RING + LINE + INNER
                if (inLine) pixels[y * SIZE + x] = color
            }
        }
        val gapTop = RING + LINE + (INNER - gap) / 2
        for (y in gapTop until gapTop + gap) {
            for (x in RING + LINE + INNER until RING + 2 * LINE + INNER) pixels[y * SIZE + x] = 0
        }
        return pixels
    }

    private fun insideRing(index: Int): Boolean {
        val x = index % SIZE
        val y = index / SIZE
        val inner = RING + LINE until RING + LINE + INNER
        return x in inner && y in inner
    }

    /** Whether pixel [index] lies outside the outer edge of the ring. */
    private fun outsideRing(index: Int): Boolean {
        val outer = RING until RING + INNER + 2 * LINE
        return index % SIZE !in outer || index / SIZE !in outer
    }

    /**
     * Pixels of [area] past the outer edge of the ring: spilled. The pixels of the gap itself, within the line, are not
     * counted: color there closes the gap, it does not leave the shape.
     */
    private fun spilled(area: FillArea): Int {
        var count = 0
        area.forEachPixel { index, _ -> if (outsideRing(index)) count++ }
        return count
    }

    private fun tapInside(pixels: IntArray, spec: FillSpec = medium): FillArea =
        checkNotNull(GapFill.area(pixels, SIZE, SIZE, CENTER, CENTER, spec))

    @Test
    fun mediumGaps_gapsOf1To4_doNotSpill_andFillTheWholeInside() {
        for (gap in listOf(0, 1, 2, 4)) {
            val pixels = ring(gap)
            val area = tapInside(pixels)
            assertEquals("gap $gap: spilled", 0, spilled(area))
            var inside = 0
            area.forEachPixel { index, kind -> if (kind == FillArea.INSIDE && insideRing(index)) inside++ }
            assertEquals("gap $gap: the whole inside", INNER * INNER, inside)
        }
    }

    @Test
    fun gapsOff_control_spillsThroughOnePixel() {
        // Control of mediumGaps_...: without closing, one pixel is enough to fill the whole canvas.
        val pixels = ring(1)
        val area = tapInside(pixels, medium.copy(closeGapsPx = 0))
        assertTrue("spilled: ${spilled(area)}", spilled(area) > SIZE * SIZE / 2)
    }

    @Test
    fun gapWiderThanLevel_fillsTheRealArea() {
        // KB-4, criterion 4: a gap of 6 px stays open at "Medium · 4 px", the color follows the real area.
        val pixels = ring(6)
        val area = tapInside(pixels)
        assertTrue("spilled: ${spilled(area)}", spilled(area) > SIZE * SIZE / 2)
    }

    @Test
    fun eachLevel_closesItsOwnWidthOnly() {
        val levels = mapOf(2 to listOf(2), 4 to listOf(4), 8 to listOf(8))
        for ((level, gaps) in levels) {
            for (gap in gaps) {
                val pixels = ring(gap)
                val closed = tapInside(pixels, medium.copy(closeGapsPx = level))
                assertEquals("level $level, gap $gap", 0, spilled(closed))
                val wider = ring(gap + 2)
                val open = tapInside(wider, medium.copy(closeGapsPx = level))
                assertTrue("level $level, gap ${gap + 2} is a real opening", spilled(open) > 0)
            }
        }
    }

    @Test
    fun tapCloseToTheLine_stillClosesTheGap() {
        val pixels = ring(4)
        // One pixel from the inner edge of the left side, inside the 2 px the line grows by.
        val area = checkNotNull(GapFill.area(pixels, SIZE, SIZE, RING + LINE + 1, CENTER, medium))
        assertEquals(0, spilled(area))
        assertTrue(area.count(FillArea.INSIDE) >= INNER * INNER)
    }

    @Test
    fun stripThinnerThanTheClosing_isFilled() {
        // A strip 3 px wide between two lines: at "Medium · 4 px" no pixel is 2 px from both, so it fills unclosed.
        val pixels = IntArray(SIZE * SIZE)
        for (y in 0 until SIZE) {
            for (x in 0 until SIZE) if (x !in 50..52) pixels[y * SIZE + x] = INK
        }
        val area = checkNotNull(GapFill.area(pixels, SIZE, SIZE, 51, 10, medium))
        assertEquals(3 * SIZE, area.count(FillArea.INSIDE))
    }

    @Test
    fun tolerance_takesNearColorsOnly() {
        // The left half a little darker than the right, 20 % apart at most: one area at 20 %, two at 10 %. Both solid:
        // a tap on something drawn, its pixels recolored (T-063).
        val pixels = IntArray(SIZE * SIZE) { if (it % SIZE < SIZE / 2) 0xFF505050.toInt() else 0xFF808080.toInt() }
        val wide = checkNotNull(GapFill.area(pixels, SIZE, SIZE, 10, 10, medium.copy(closeGapsPx = 0)))
        assertEquals(SIZE * SIZE, wide.count(FillArea.ON_LINE))
        val narrow = checkNotNull(
            GapFill.area(pixels, SIZE, SIZE, 10, 10, medium.copy(closeGapsPx = 0, tolerancePercent = 10)),
        )
        assertEquals(SIZE * SIZE / 2, narrow.count(FillArea.ON_LINE))
    }

    @Test
    fun underLines_addsTwoPixelsOfLineOnly() {
        val pixels = ring(0)
        val area = tapInside(pixels, medium.copy(underLines = true))
        // The inner two pixels of the line along the four sides; at each corner only the diagonal pixel is within
        // 2 px (chamfer distance: 4 for one diagonal step, 7 and 8 for the other three).
        val expected = 4 * 2 * INNER + 4
        assertEquals(expected, area.count(FillArea.UNDER))
        var offLine = 0
        area.forEachPixel { index, kind -> if (kind == FillArea.UNDER && pixels[index] == 0) offLine++ }
        assertEquals("under the line only", 0, offLine)
        // Control: off, nothing goes under.
        assertEquals(0, tapInside(pixels).count(FillArea.UNDER))
    }

    @Test
    fun runs_boundTheArea() {
        val area = tapInside(ring(0))
        assertEquals(RING + LINE, area.left)
        assertEquals(RING + LINE, area.top)
        assertEquals(RING + LINE + INNER, area.right)
        assertEquals(RING + LINE + INNER, area.bottom)
        assertEquals(INNER * INNER, area.count(FillArea.INSIDE))
    }

    @Test
    fun cornerTap_gapsOf1To4_doNotSpill_andFillTheWholeInside() {
        // The four inner corners: no pixel within the radius of the closing has a pixel farther from every line.
        val first = RING + LINE
        val last = RING + LINE + INNER - 1
        val corners = listOf(first to first, last to first, first to last, last to last)
        val cases = listOf(4 to 1, 4 to 2, 4 to 4, 2 to 1, 2 to 2, 8 to 4)
        for ((level, gap) in cases) {
            val pixels = ring(gap)
            for ((x, y) in corners) {
                val area = checkNotNull(GapFill.area(pixels, SIZE, SIZE, x, y, medium.copy(closeGapsPx = level)))
                assertEquals("level $level, gap $gap, tap ($x, $y): spilled", 0, spilled(area))
                var inside = 0
                area.forEachPixel { index, kind -> if (kind == FillArea.INSIDE && insideRing(index)) inside++ }
                assertEquals("level $level, gap $gap, tap ($x, $y): the whole inside", INNER * INNER, inside)
            }
        }
    }

    @Test
    fun triangleTipTap_doesNotSpill() {
        // A triangle of lines about 4 px thick, a 4 px gap in the middle of its base; taps 2 and 3 px inside each tip.
        // The top tip is narrower than the gap closed for its last pixels: a tap there fills that tip alone (plan
        // T-024, section 3.1, step 4: 12 pixels); a tap lower fills the triangle.
        val pixels = IntArray(SIZE * SIZE)
        for (index in pixels.indices) {
            val onLine = distanceToTriangle(index % SIZE + 0.5, index / SIZE + 0.5) <= 2.0
            if (onLine) pixels[index] = INK
        }
        for (y in 170 until SIZE) for (x in 98 until 102) pixels[y * SIZE + x] = 0
        val taps = listOf(100 to 28, 100 to 29, 35 to 176, 36 to 175, 164 to 176, 163 to 175)
        for ((x, y) in taps) {
            assertEquals("tap ($x, $y) is open", 0, pixels[y * SIZE + x])
            val area = checkNotNull(GapFill.area(pixels, SIZE, SIZE, x, y, medium))
            var spilled = 0
            area.forEachPixel { index, _ ->
                val px = index % SIZE + 0.5
                val py = index / SIZE + 0.5
                if (!insideTriangle(px, py) && distanceToTriangle(px, py) > 3.0) spilled++
            }
            assertEquals("tap ($x, $y): spilled", 0, spilled)
            var holdsTap = false
            area.forEachPixel { index, _ -> if (index == y * SIZE + x) holdsTap = true }
            assertTrue("tap ($x, $y): holds the tap", holdsTap)
            if (x == 100 && y <= 29) {
                assertTrue("the tip alone: ${area.count(FillArea.INSIDE)}", area.count(FillArea.INSIDE) in 1..20)
            } else {
                assertTrue("tap ($x, $y): the inside", area.count(FillArea.INSIDE) > 8000)
            }
        }
        // Control: without closing, the same tap gets out through the gap.
        val open = checkNotNull(GapFill.area(pixels, SIZE, SIZE, 100, 28, medium.copy(closeGapsPx = 0)))
        assertTrue(open.count(FillArea.INSIDE) > SIZE * SIZE / 2)
    }

    @Test
    fun roundRing_angledGaps_doNotSpill() {
        for (angle in listOf(0.0, 22.5, 45.0)) {
            for (gap in listOf(1, 2, 4)) {
                val pixels = roundRing(gap, angle)
                val area = checkNotNull(GapFill.area(pixels, SIZE, SIZE, 100, 100, medium))
                assertEquals("angle $angle, gap $gap: spilled", 0, spilledRound(area))
                assertTrue("angle $angle, gap $gap: the inside", area.count(FillArea.INSIDE) > 4900)
            }
            // Control: a 6 px gap at the same angle is a real opening.
            val wide = roundRing(6, angle)
            val open = checkNotNull(GapFill.area(wide, SIZE, SIZE, 100, 100, medium))
            assertTrue("angle $angle, gap 6: spilled ${spilledRound(open)}", spilledRound(open) > 0)
        }
    }

    @Test
    fun slantedGap_endsFiveApart_closedAtMedium() {
        // A diamond of 2 px walls at 45 degrees, |x - 30| + |y - 30| in 19..20 on a 60 px canvas; its upper right
        // wall cut where 56 <= x + y <= 61: the nearest ink ends, (37, 18) and (41, 21), are 5 apart centre to
        // centre, a 4 px gap as an upright 4 px gap. "Medium · 4 px" closes it in every direction.
        val pixels = IntArray(60 * 60)
        for (index in pixels.indices) {
            val x = index % 60
            val y = index / 60
            val onWall = kotlin.math.abs(x - 30) + kotlin.math.abs(y - 30) in 19..20
            val cut = x >= 30 && y <= 30 && x + y in 56..61
            if (onWall && !cut) pixels[index] = INK
        }
        val area = checkNotNull(GapFill.area(pixels, 60, 60, 30, 30, medium))
        var spilled = 0
        area.forEachPixel { index, _ ->
            if (kotlin.math.abs(index % 60 - 30) + kotlin.math.abs(index / 60 - 30) > 20) spilled++
        }
        assertEquals("spilled", 0, spilled)
        assertTrue("the inside: ${area.count(FillArea.INSIDE)}", area.count(FillArea.INSIDE) > 600)
    }

    @Test
    fun roundRing_slantedGapsOfFour_closedAtMedium() {
        // Round rings of 2 px lines, radius 10, 14 and 18 px, cut across the ray at 30, 35 and 40 degrees by bands
        // 3.75 to 4.75 px wide; every cut whose nearest ink ends are 5 apart centre to centre (a 4 px gap) stays
        // closed at "Medium · 4 px".
        var checked = 0
        for (radius in listOf(10, 14, 18)) {
            for (degrees in listOf(30.0, 35.0, 40.0)) {
                for (band in listOf(3.75, 4.0, 4.25, 4.5, 4.75)) {
                    val pixels = IntArray(60 * 60)
                    val ux = kotlin.math.cos(Math.toRadians(degrees))
                    val uy = kotlin.math.sin(Math.toRadians(degrees))
                    val sideA = mutableListOf<Pair<Int, Int>>()
                    val sideB = mutableListOf<Pair<Int, Int>>()
                    for (index in pixels.indices) {
                        val dx = index % 60 + 0.5 - 30
                        val dy = index / 60 + 0.5 - 30
                        val d = kotlin.math.hypot(dx, dy)
                        if (d < radius - 2 || d >= radius) continue
                        val along = dx * ux + dy * uy
                        val across = -dx * uy + dy * ux
                        if (along > 0 && kotlin.math.abs(across) < band / 2) continue
                        pixels[index] = INK
                        if (along > 0 && kotlin.math.abs(across) < band / 2 + 3) {
                            (if (across < 0) sideA else sideB) += (index % 60) to (index / 60)
                        }
                    }
                    val ends = sideA.minOf { a ->
                        sideB.minOf { b ->
                            (a.first - b.first) * (a.first - b.first) +
                                (a.second - b.second) * (a.second - b.second)
                        }
                    }
                    if (ends != 25) continue
                    checked++
                    val area = checkNotNull(GapFill.area(pixels, 60, 60, 30, 30, medium))
                    var spilled = 0
                    area.forEachPixel { index, _ ->
                        if (kotlin.math.hypot(index % 60 + 0.5 - 30, index / 60 + 0.5 - 30) > radius + 1) spilled++
                    }
                    assertEquals("radius $radius, $degrees degrees, band $band: spilled", 0, spilled)
                }
            }
        }
        assertTrue("cuts with a 4 px gap: $checked", checked >= 10)
    }

    @Test
    fun uprightGapOneWiderThanTheLevel_staysOpen() {
        // The other half of what a level means: an upright gap 1 px wider than the level is a real opening.
        for ((level, gap) in listOf(2 to 3, 4 to 5, 8 to 9)) {
            val pixels = ring(gap)
            val area = tapInside(pixels, medium.copy(closeGapsPx = level))
            assertTrue("level $level, gap $gap: spilled ${spilled(area)}", spilled(area) > SIZE * SIZE / 2)
        }
    }

    @Test
    fun curvedStripOneWiderThanTheGap_breaksIntoPieces_recordsTheLimit() {
        // A curved strip between two round rings of 2 px lines, 5 px wide at "Medium · 4 px": about as wide as the
        // gap closed plus one, it holds only scattered core pixels, each a group of its own; a tap fills a piece of
        // it, never anything past its lines (plan T-024, question 6). Control: 6 px wide, a tap fills it whole.
        for ((width, whole) in listOf(5 to false, 6 to true)) {
            val outer = 34 + width
            val pixels = IntArray(110 * 110)
            val strip = BooleanArray(pixels.size)
            for (index in pixels.indices) {
                val d = kotlin.math.hypot(index % 110 + 0.5 - 55, index / 110 + 0.5 - 55)
                if (kotlin.math.abs(d - 31) < 1 || kotlin.math.abs(d - (outer - 1)) < 1) pixels[index] = INK
                strip[index] = d > 32 && d < 32 + width
            }
            val stripTotal = pixels.indices.count { strip[it] && pixels[it] == 0 }
            for (degrees in listOf(0.0, 30.0, 45.0, 100.0)) {
                val middle = 32 + width / 2.0
                val x = (55 + middle * kotlin.math.cos(Math.toRadians(degrees))).toInt()
                val y = (55 + middle * kotlin.math.sin(Math.toRadians(degrees))).toInt()
                if (pixels[y * 110 + x] != 0) continue
                val area = checkNotNull(GapFill.area(pixels, 110, 110, x, y, medium))
                var inStrip = 0
                var past = 0
                area.forEachPixel { index, _ ->
                    val d = kotlin.math.hypot(index % 110 + 0.5 - 55, index / 110 + 0.5 - 55)
                    if (strip[index]) inStrip++
                    if (d < 30 || d > outer) past++
                }
                val message = "width $width, tap ($x, $y): $inStrip of $stripTotal"
                assertEquals("$message: past the lines", 0, past)
                if (whole) {
                    assertTrue(message, inStrip >= stripTotal * 95 / 100)
                } else {
                    assertTrue(message, inStrip < stripTotal / 5)
                }
            }
        }
    }

    @Test
    fun tapOnLine_takesTheConnectedLineOnly() {
        val pixels = ring(0)
        val area = checkNotNull(GapFill.area(pixels, SIZE, SIZE, RING + 1, CENTER, medium))
        val outer = INNER + 2 * LINE
        assertEquals("every pixel of the ring", outer * outer - INNER * INNER, area.count(FillArea.ON_LINE))
        var off = 0
        area.forEachPixel { index, _ -> if (pixels[index] != INK) off++ }
        assertEquals("nothing but the line", 0, off)
    }

    @Test
    fun tapOnLine_underLines_edgeAroundTheLine() {
        // T-063: the ring with a smoothed edge, one pixel at half alpha beside its line on both sides. A tap on the line:
        // the line is ON_LINE; every pixel near it that is not of it is LINE_EDGE, whatever its color, as the layer
        // filled decides what it holds there (FillStep); the color tapped and the tolerance go with the area.
        for (edgeColor in listOf(EDGE, OTHER_EDGE)) {
            val pixels = smoothedRing(edgeColor)
            val line = pixels.count { it == INK }
            val spec = medium.copy(underLines = true)
            val area = checkNotNull(GapFill.area(pixels, SIZE, SIZE, RING + 1, CENTER, spec))
            val label = Integer.toHexString(edgeColor)
            assertEquals("$label: the line", line, area.count(FillArea.ON_LINE))
            val kinds = IntArray(pixels.size)
            area.forEachPixel { index, kind -> kinds[index] = kind }
            val edgeOut = pixels.indices.count { pixels[it] == edgeColor && kinds[it] != FillArea.LINE_EDGE }
            assertEquals("$label: every pixel of the edge", 0, edgeOut)
            assertEquals("$label: nothing inside", 0, area.count(FillArea.INSIDE))
            assertEquals("$label: nothing under", 0, area.count(FillArea.UNDER))
            assertEquals("$label: the color tapped", INK, area.tapped)
            assertEquals("$label: the tolerance", 51, area.limit)
            // Control: off, the line only.
            val off = checkNotNull(GapFill.area(pixels, SIZE, SIZE, RING + 1, CENTER, medium))
            assertEquals("$label, off: the line only", line, off.count(FillArea.ON_LINE))
            assertEquals("$label, off: no edge", 0, off.count(FillArea.LINE_EDGE))
        }
        // Control: a tap on the paper keeps UNDER, never LINE_EDGE.
        val paper = tapInside(smoothedRing(EDGE), medium.copy(underLines = true))
        assertEquals(0, paper.count(FillArea.LINE_EDGE))
        assertTrue(paper.count(FillArea.UNDER) > 0)
    }

    @Test
    fun sameColor_readBackAtEveryAlpha_isTheSameColor() {
        // T-063: a see-through pixel is kept premultiplied, rounded again where strokes cross (measured: two levels off,
        // 0x4A18181F for the ink 0x1E1E24 at alpha 74). At 0 % it is still the same color as the solid one, at every
        // alpha and up to two levels off; the ink is never the fill color at 20 % from alpha 16 on.
        val colors = listOf(INK, 0xFFE5484D.toInt(), 0xFF3E63DD.toInt(), 0xFF30A46C.toInt(), -1, 0xFF808080.toInt())
        for (color in colors) {
            for (alpha in 1..254) {
                for (off in -2..2) {
                    val readBack = readBack(color, alpha, off)
                    assertTrue(Integer.toHexString(readBack), GapFill.sameColor(readBack, color, 0))
                }
            }
        }
        assertTrue("measured", GapFill.sameColor(0x4A18181F, INK, 0))
        for (alpha in 16..254) {
            for (off in -2..2) {
                assertTrue("alpha $alpha", !GapFill.sameColor(readBack(INK, alpha, off), 0xFF30A46C.toInt(), 51))
            }
        }
    }

    /**
     * [color] at [alpha], premultiplied, [off] levels off (rounded again by what was drawn over it), and read back as an
     * image does.
     */
    private fun readBack(color: Int, alpha: Int, off: Int): Int {
        fun channel(shift: Int): Int {
            val product = (color shr shift and 0xFF) * alpha + 128
            val premultiplied = (((product + (product shr 8)) shr 8) + off).coerceIn(0, alpha)
            return minOf(255, (premultiplied * 255 + alpha / 2) / alpha)
        }
        return (alpha shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    /** [ring] without a gap, with [edge] on the paper pixels beside its line (four neighbours), inside and outside. */
    private fun smoothedRing(edge: Int): IntArray {
        val pixels = ring(0)
        for (y in 1 until SIZE - 1) {
            for (x in 1 until SIZE - 1) {
                val i = y * SIZE + x
                val besideLine = pixels[i] == 0 && listOf(i - 1, i + 1, i - SIZE, i + SIZE).any { pixels[it] == INK }
                if (besideLine) pixels[i] = edge
            }
        }
        return pixels
    }

    @Test
    fun nestedRings_stripBetween_doesNotSpill() {
        // An outer ring, closed, around an inner ring with a gap; between them a strip 1 to 6 px wide (two eyes, a
        // double outline). The fill inside the inner ring stays inside: the strip is not a pocket of it.
        val cases = mutableListOf<List<Int>>()
        for (line in listOf(2, 4)) {
            for (strip in listOf(1, 2, 3)) for (gap in listOf(1, 2, 4)) cases += listOf(line, strip, 4, gap)
        }
        cases += listOf(4, 6, 8, 8)
        for ((line, strip, level, gap) in cases) {
            val pixels = nestedRings(line, strip, gap)
            val area = checkNotNull(GapFill.area(pixels, NEST, NEST, 60, 60, medium.copy(closeGapsPx = level)))
            var spilled = 0
            var inside = 0
            area.forEachPixel { index, kind ->
                val x = index % NEST
                val y = index / NEST
                if (x !in 27 until 93 || y !in 27 until 93) spilled++
                if (kind == FillArea.INSIDE &&
                    x in 27 + line until 93 - line &&
                    y in 27 + line until 93 - line
                ) {
                    inside++
                }
            }
            val message = "line $line, strip $strip, level $level, gap $gap"
            assertEquals("$message: spilled", 0, spilled)
            assertEquals("$message: the whole inside", (66 - 2 * line) * (66 - 2 * line), inside)
        }
        // Known limit (plan T-024, question 6): lines only 2 px thick at "Large · 8 px" let a few pixels past an 8 px
        // gap, as on the single ring; never the whole strip.
        val thin = checkNotNull(GapFill.area(nestedRings(2, 6, 8), NEST, NEST, 60, 60, medium.copy(closeGapsPx = 8)))
        var thinSpilled = 0
        thin.forEachPixel { index, _ ->
            if (index % NEST !in 27 until 93 ||
                index / NEST !in 27 until 93
            ) {
                thinSpilled++
            }
        }
        assertTrue("line 2, strip 6, level 8, gap 8: spilled $thinSpilled", thinSpilled <= 10)
        // A tap in the strip: the strip takes the color, the inner ring does not. Where a 6 px strip meets an 8 px gap
        // at "Large", the room is wider than the gap closed: a group of its own (plan T-024, section 3.1, step 2). A
        // tap away from it fills the strip but that group (60 pixels); a tap on it fills that group alone.
        val strips = listOf(listOf(2, 2, 4, 1, 0, 0), listOf(4, 3, 4, 4, 0, 0), listOf(2, 6, 8, 8, 60, 60))
        for ((line, strip, level, gap, group, junction) in strips) {
            for (tapY in listOf(40, 60)) {
                val pixels = nestedRings(line, strip, gap)
                val tapX = 93 + strip / 2
                val area = checkNotNull(GapFill.area(pixels, NEST, NEST, tapX, tapY, medium.copy(closeGapsPx = level)))
                val outerEdge = 27 - strip until 93 + strip
                var stripTotal = 0
                for (index in pixels.indices) {
                    val x = index % NEST
                    val y = index / NEST
                    val inStrip = x in outerEdge && y in outerEdge && (x !in 27 until 93 || y !in 27 until 93)
                    if (inStrip && pixels[index] == 0) stripTotal++
                }
                var stripFilled = 0
                var innerFilled = 0
                var beyond = 0
                area.forEachPixel { index, kind ->
                    val x = index % NEST
                    val y = index / NEST
                    val inStrip = x in outerEdge && y in outerEdge && (x !in 27 until 93 || y !in 27 until 93)
                    if (kind == FillArea.INSIDE && inStrip) stripFilled++
                    if (x in 27 + line until 93 - line && y in 27 + line until 93 - line) innerFilled++
                    if (x !in outerEdge || y !in outerEdge) beyond++
                }
                val message = "tap ($tapX, $tapY) in the strip: line $line, strip $strip, level $level, gap $gap"
                if (tapY == 40 || junction == 0) {
                    assertEquals(
                        "$message: the whole strip but the group where it meets the gap",
                        stripTotal - group,
                        stripFilled,
                    )
                } else {
                    assertEquals("$message: the group where the strip meets the gap", junction, stripFilled)
                }
                // Known limit, as above: 2 px lines at "Large · 8 px" let a few pixels through the 8 px gap.
                val limit = if (line == 2 && level == 8) 10 else 0
                assertTrue("$message: not the inner ring ($innerFilled)", innerFilled <= limit)
                assertEquals("$message: not past the outer ring", 0, beyond)
            }
        }
        // Control: a gap wider than the level, into a strip wide enough to have a core of its own, lets the color
        // into the strip and all around it.
        val wide = checkNotNull(GapFill.area(nestedRings(2, 10, 6), NEST, NEST, 60, 60, medium))
        assertTrue(wide.count(FillArea.INSIDE) > 66 * 66)
    }

    @Test
    fun nestedRings_gapAtTheCorner_tapOnTheInnerCorner_fillsTheInnerRing() {
        // The gap of the inner ring right under its top line; taps on the inner corner pixels beside it: the inner
        // ring takes the color, the strip does not.
        for ((line, strip, level, gap) in listOf(listOf(2, 2, 4, 1), listOf(2, 2, 4, 2), listOf(2, 6, 8, 4))) {
            val pixels = nestedRings(line, strip, gap, corner = true)
            for ((x, y) in listOf(91 - line to 27 + line, 92 - line to 27 + line, 92 - line to 28 + line)) {
                val area = checkNotNull(GapFill.area(pixels, NEST, NEST, x, y, medium.copy(closeGapsPx = level)))
                var spilled = 0
                var inside = 0
                area.forEachPixel { index, _ ->
                    val px = index % NEST
                    val py = index / NEST
                    if (px !in 27 until 93 || py !in 27 until 93) spilled++
                    if (px in 27 + line until 93 - line && py in 27 + line until 93 - line) inside++
                }
                val message = "line $line, strip $strip, level $level, gap $gap, tap ($x, $y)"
                assertEquals("$message: spilled", 0, spilled)
                assertEquals("$message: the whole inner ring", (66 - 2 * line) * (66 - 2 * line), inside)
            }
        }
    }

    @Test
    fun smallRingBesideChannel_tapInTheRing_leavesTheChannel() {
        // A small round ring of 2 px lines, its gap at the top opening into a closed channel 2 to 4 px high that runs
        // along it: the ring takes the color, the channel does not. Rings from 5 px ("Medium") and 7 px ("Large").
        val cases = mutableListOf<List<Int>>()
        for (radius in listOf(5, 6)) {
            for (gap in listOf(1, 2)) {
                for (channel in listOf(2, 3)) {
                    cases +=
                        listOf(4, radius, gap, channel)
                }
            }
        }
        for (radius in listOf(7, 9)) {
            for (gap in listOf(1, 4)) {
                for (channel in listOf(2, 4)) {
                    cases +=
                        listOf(8, radius, gap, channel)
                }
            }
        }
        for ((level, radius, gap, channel) in cases) {
            val width = 160
            val pixels = IntArray(width * 120)
            fun ink(x0: Int, y0: Int, x1: Int, y1: Int) {
                for (y in y0 until y1) for (x in x0 until x1) pixels[y * width + x] = INK
            }
            val top = 70 - radius
            for (index in pixels.indices) {
                val dx = index % width + 0.5 - 80
                val dy = index / width + 0.5 - 70
                val d = kotlin.math.hypot(dx, dy)
                val inGap = dy < 0 && kotlin.math.abs(dx) < gap / 2.0
                if (d >= radius - 2 && d < radius && !inGap) pixels[index] = INK
            }
            ink(20, top, 140, top + 2)
            ink(20, top - channel - 2, 140, top - channel)
            ink(18, top - channel - 2, 20, top + 2)
            ink(140, top - channel - 2, 142, top + 2)
            val gapLeft = if (gap > 1) 80 - gap / 2 else 80
            for (y in top until top + 2) for (x in gapLeft until gapLeft + gap) pixels[y * width + x] = 0
            val area = checkNotNull(GapFill.area(pixels, width, 120, 80, 70, medium.copy(closeGapsPx = level)))
            var inChannel = 0
            var inRing = 0
            area.forEachPixel { index, _ ->
                val x = index % width
                val y = index / width
                if (x in 20 until 140 && y in top - channel until top) inChannel++
                if (kotlin.math.hypot(x + 0.5 - 80, y + 0.5 - 70) < radius - 2) inRing++
            }
            val ringTotal = pixels.indices.count {
                pixels[it] == 0 && kotlin.math.hypot(it % width + 0.5 - 80, it / width + 0.5 - 70) < radius - 2
            }
            val message = "level $level, radius $radius, gap $gap, channel $channel"
            assertEquals("$message: the channel", 0, inChannel)
            assertEquals("$message: the ring", ringTotal, inRing)
        }
    }

    @Test
    fun cornerBesideGap_tapOnTheCorner_doesNotSpill() {
        // A ring of 2 px lines from 20 to 70 on a 90 px canvas, the gap in its right side just under its top line;
        // the tap on the inner corner pixel beside the gap is as near to the core outside as to the core inside. The
        // corner pixels beside the gap are within r steps of the core inside: the whole inside takes the color.
        for ((level, gap) in listOf(4 to 1, 4 to 2, 8 to 4)) {
            val pixels = cornerGapRing(gap)
            for ((x, y) in listOf(67 to 22, 66 to 22, 67 to 23)) {
                val area = checkNotNull(GapFill.area(pixels, 90, 90, x, y, medium.copy(closeGapsPx = level)))
                assertEquals("level $level, gap $gap, tap ($x, $y): spilled", 0, spilledPastRing(area))
                var inside = 0
                area.forEachPixel { index, _ -> if (index % 90 in 22 until 68 && index / 90 in 22 until 68) inside++ }
                assertEquals("level $level, gap $gap, tap ($x, $y): the inside", 46 * 46, inside)
            }
        }
        // A gap of exactly 8 px right at the corner, "Large · 8 px": closed too. The corner pixel (67, 22) is as near to
        // the core inside as to the core outside: a pixel of no group, filled alone; the two beside it fill the inside.
        val wide = cornerGapRing(8)
        for ((x, y) in listOf(67 to 22, 66 to 22, 67 to 23)) {
            val area = checkNotNull(GapFill.area(wide, 90, 90, x, y, medium.copy(closeGapsPx = 8)))
            var holdsTap = false
            area.forEachPixel { index, _ -> if (index == y * 90 + x) holdsTap = true }
            assertTrue(holdsTap)
            assertEquals("gap 8, tap ($x, $y): spilled", 0, spilledPastRing(area))
            var inside = 0
            area.forEachPixel { index, _ -> if (index % 90 in 22 until 68 && index / 90 in 22 until 68) inside++ }
            val expected = if (x == 67 && y == 22) 1 else 46 * 46 - 1
            assertEquals("gap 8, tap ($x, $y): filled inside", expected, inside)
        }
    }

    /** The ring of [cornerBesideGap_tapOnTheCorner_doesNotSpill] with a gap of [gap] px under its top line. */
    private fun cornerGapRing(gap: Int): IntArray {
        val pixels = IntArray(90 * 90)
        for (y in 20 until 70) {
            for (x in 20 until 70) {
                val onLine = x < 22 || x >= 68 || y < 22 || y >= 68
                val inGap = x >= 68 && y in 22 until 22 + gap
                if (onLine && !inGap) pixels[y * 90 + x] = INK
            }
        }
        return pixels
    }

    private fun spilledPastRing(area: FillArea): Int {
        var spilled = 0
        area.forEachPixel { index, _ -> if (index % 90 !in 20 until 70 || index / 90 !in 20 until 70) spilled++ }
        return spilled
    }

    @Test
    fun narrowWedge_tipLeftOut_recordsTheLimit() {
        // A wedge of 2 px lines, its tip at (10, 60), closed by a line at x 188; a tap at (150, 60). The tip, narrower
        // than the gap closed, belongs to no group and stays out, and so do the last pixels of the two corners at the
        // closing line (plan T-024, question 6). Never anything outside. Measured (section 4.1): 40 pixels at 15
        // degrees "Medium", 100 at 20 degrees "Large", 18 and 62 at 30 degrees.
        val cases = mapOf((15.0 to 4) to 40, (20.0 to 8) to 100, (30.0 to 4) to 18, (30.0 to 8) to 62)
        for ((case, most) in cases) {
            val (degrees, level) = case
            val pixels = IntArray(WEDGE_W * NEST)
            val half = Math.toRadians(degrees / 2)
            val inside = BooleanArray(pixels.size)
            for (index in pixels.indices) {
                val px = index % WEDGE_W + 0.5
                val py = index / WEDGE_W + 0.5
                val dx = px - 10
                val dy = kotlin.math.abs(py - 60)
                val toEdge = if (dx * kotlin.math.cos(half) + dy * kotlin.math.sin(half) > 0) {
                    kotlin.math.abs(-dx * kotlin.math.sin(half) + dy * kotlin.math.cos(half))
                } else {
                    kotlin.math.hypot(dx, dy)
                }
                val wall = px >= 188 && px < 190 && dy < dx * kotlin.math.tan(half) + 2
                if ((toEdge < 2 && dx > -2 && px < 190) || wall) pixels[index] = INK
                inside[index] = dx > 0 && dy < dx * kotlin.math.tan(half) && px < 188
            }
            val area = checkNotNull(GapFill.area(pixels, WEDGE_W, NEST, 150, 60, medium.copy(closeGapsPx = level)))
            val filled = BooleanArray(pixels.size)
            var outside = 0
            area.forEachPixel { index, kind ->
                if (kind == FillArea.INSIDE) filled[index] = true
                if (!inside[index]) outside++
            }
            val missing = pixels.indices.count { inside[it] && pixels[it] == 0 && !filled[it] }
            assertEquals("$degrees degrees, level $level: outside", 0, outside)
            assertTrue("$degrees degrees, level $level: missing $missing", missing <= most)
        }
    }

    /**
     * A canvas of [NEST] px: an outer closed square ring and an inner square ring from 27 to 93, both [line] px thick,
     * [strip] px apart, the inner one with a gap of [gap] px in the middle of its right side.
     */
    private operator fun <T> List<T>.component6(): T = this[5]

    private fun nestedRings(line: Int, strip: Int, gap: Int, corner: Boolean = false): IntArray {
        val pixels = IntArray(NEST * NEST)
        fun square(from: Int, to: Int) {
            for (y in from until to) {
                for (x in from until to) {
                    if (x < from + line ||
                        x >= to - line ||
                        y < from + line ||
                        y >= to - line
                    ) {
                        pixels[y * NEST + x] = INK
                    }
                }
            }
        }
        val outer = 27 - strip - line
        square(outer, NEST - outer)
        square(27, 93)
        // In the middle of the right side, or right under the top line.
        val gapTop = if (corner) 27 + line else 60 - gap / 2
        for (y in gapTop until gapTop + gap) for (x in 93 - line until 93) pixels[y * NEST + x] = 0
        return pixels
    }

    /** Distance from (x, y) to the nearest side of the triangle (100, 20), (30, 180), (170, 180). */
    private fun distanceToTriangle(x: Double, y: Double): Double = minOf(
        segment(x, y, 100.0, 20.0, 30.0, 180.0),
        segment(x, y, 30.0, 180.0, 170.0, 180.0),
        segment(x, y, 170.0, 180.0, 100.0, 20.0),
    )

    private fun insideTriangle(x: Double, y: Double): Boolean {
        fun side(ax: Double, ay: Double, bx: Double, by: Double) = (bx - ax) * (y - ay) - (by - ay) * (x - ax)
        val a = side(100.0, 20.0, 30.0, 180.0)
        val b = side(30.0, 180.0, 170.0, 180.0)
        val c = side(170.0, 180.0, 100.0, 20.0)
        return (a >= 0 && b >= 0 && c >= 0) || (a <= 0 && b <= 0 && c <= 0)
    }

    private fun segment(x: Double, y: Double, ax: Double, ay: Double, bx: Double, by: Double): Double {
        val dx = bx - ax
        val dy = by - ay
        val t = (((x - ax) * dx + (y - ay) * dy) / (dx * dx + dy * dy)).coerceIn(0.0, 1.0)
        return kotlin.math.hypot(x - (ax + t * dx), y - (ay + t * dy))
    }

    /**
     * A round ring around (100, 100), its line from 40 to 44 px from the middle, cut by a gap of [gap] px across the
     * ray at [degrees] (0: to the right, going clockwise on screen).
     */
    private fun roundRing(gap: Int, degrees: Double): IntArray {
        val pixels = IntArray(SIZE * SIZE)
        val dirX = kotlin.math.cos(Math.toRadians(degrees))
        val dirY = kotlin.math.sin(Math.toRadians(degrees))
        for (index in pixels.indices) {
            val dx = index % SIZE + 0.5 - 100
            val dy = index / SIZE + 0.5 - 100
            val radius = kotlin.math.hypot(dx, dy)
            val along = dx * dirX + dy * dirY
            val across = kotlin.math.abs(-dx * dirY + dy * dirX)
            val cut = along > 0 && across < gap / 2.0
            if (radius >= 40 && radius < 44 && !cut) pixels[index] = INK
        }
        return pixels
    }

    /** Pixels of [area] farther than 45 px from the middle of the round ring. */
    private fun spilledRound(area: FillArea): Int {
        var count = 0
        area.forEachPixel { index, _ ->
            if (kotlin.math.hypot(index % SIZE + 0.5 - 100, index / SIZE + 0.5 - 100) > 45) count++
        }
        return count
    }

    @Test
    fun outside_null() {
        val pixels = ring(0)
        assertNull(GapFill.area(pixels, SIZE, SIZE, -1, 10, medium))
        assertNull(GapFill.area(pixels, SIZE, SIZE, 10, SIZE, medium))
        // Control: the last pixel inside the canvas has an area.
        assertTrue(checkNotNull(GapFill.area(pixels, SIZE, SIZE, SIZE - 1, SIZE - 1, medium)).runs.isNotEmpty())
    }

    private companion object {
        const val SIZE = 200
        const val RING = 40
        const val LINE = 4
        const val INNER = 100
        const val CENTER = RING + LINE + INNER / 2
        const val INK = 0xFF1E1E24.toInt()

        /** The ink at half alpha: a smoothed edge, farther from the ink than the tolerance. */
        const val EDGE = 0x801E1E24.toInt()

        /** Another color at half alpha: the smoothed edge of something else than the ink. */
        const val OTHER_EDGE = 0x80E5484D.toInt()
        const val NEST = 120
        const val WEDGE_W = 200
    }
}
