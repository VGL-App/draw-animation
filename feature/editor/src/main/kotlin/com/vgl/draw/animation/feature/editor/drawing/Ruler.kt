package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Canvas

/** What a finger landing on the canvas touches of the ruler. */
enum class RulerHit { NONE, MOVE, ROTATE }

/** The ruler (spec editor, KB-5, criterion 5): stub of step 3. */
data class Ruler(val cx: Float, val cy: Float, val angleDegrees: Float) {
    companion object {
        fun default(width: Int, height: Int): Ruler = Ruler(0f, 0f, 0f)

        fun length(width: Int): Float = width * LENGTH_SHARE

        fun thickness(width: Int): Float = width * THICKNESS_SHARE

        private const val LENGTH_SHARE = 320f / 288f
        private const val THICKNESS_SHARE = 32f / 288f
    }
}

fun Ruler.hit(x: Float, y: Float, width: Int, height: Int): RulerHit = RulerHit.NONE

fun Ruler.snap(points: List<StrokePoint>, width: Int): List<StrokePoint> = points

fun Ruler.moved(dx: Float, dy: Float, width: Int, height: Int): Ruler = this

fun Ruler.rotated(fromX: Float, fromY: Float, toX: Float, toY: Float): Ruler = this

fun Canvas.drawRuler(ruler: Ruler, width: Int, fillArgb: Int, lineArgb: Int, lineWidthPx: Float) = Unit
