package com.vgl.draw.animation.feature.editor.drawing

import android.content.Context
import android.graphics.Canvas
import android.graphics.PointF
import android.graphics.Rect
import androidx.annotation.FontRes
import com.vgl.draw.animation.core.designsystem.R as DesignR
import com.vgl.draw.animation.feature.editor.R

/**
 * The three fonts of the "Text" sheet (spec editor, KB-5). "Space Grotesk" and "Inter" are the files of the design
 * system; "Marker" is Permanent Marker (Apache License 2.0, `feature/editor/third_party/permanent-marker/`).
 */
enum class TextFont(@FontRes val res: Int) {
    SPACE_GROTESK(DesignR.font.space_grotesk_bold),
    INTER(DesignR.font.inter_semibold),
    MARKER(R.font.marker),
}

/**
 * A text to stamp on the canvas: [text] (one line for each line typed), in [font], [sizePx] pixels of the canvas
 * high, in [argb].
 */
data class TextSpec(val text: String, val font: TextFont, val sizePx: Float, val argb: Int)

/**
 * Draws texts with the fonts of [TextFont]. Reading a font needs a [Context], which the view model never holds: the
 * screen makes one ([AndroidTextRasterizer]) and hands it over.
 */
interface TextRasterizer {
    /**
     * The pixels of the canvas the text of [spec] covers with [center] the middle of its box, before it is cut to a
     * canvas, as far out as [PATCH_MARGIN_PX].
     */
    fun bounds(spec: TextSpec, center: PointF): Rect

    /** Draws the text of [spec] with [center] the middle of its box. */
    fun draw(canvas: Canvas, spec: TextSpec, center: PointF)
}

/** [TextRasterizer] with the font files of the app, each read once. */
class AndroidTextRasterizer(context: Context) : TextRasterizer {
    private val appContext = context.applicationContext

    override fun bounds(spec: TextSpec, center: PointF): Rect = Rect()

    override fun draw(canvas: Canvas, spec: TextSpec, center: PointF) {
    }
}
