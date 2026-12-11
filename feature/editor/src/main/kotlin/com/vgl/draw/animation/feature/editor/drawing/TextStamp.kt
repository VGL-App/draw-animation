package com.vgl.draw.animation.feature.editor.drawing

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.Typeface
import androidx.annotation.FontRes
import androidx.core.content.res.ResourcesCompat
import com.vgl.draw.animation.core.designsystem.R as DesignR
import com.vgl.draw.animation.feature.editor.R
import kotlin.math.ceil
import kotlin.math.floor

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
    private val typefaces = mutableMapOf<TextFont, Typeface>()

    private fun paint(spec: TextSpec): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = typefaces.getOrPut(spec.font) {
            ResourcesCompat.getFont(appContext, spec.font.res) ?: Typeface.DEFAULT_BOLD
        }
        textSize = spec.sizePx
        color = spec.argb
    }

    override fun bounds(spec: TextSpec, center: PointF): Rect =
        if (SKELETON) Rect() else layout(paint(spec), spec, center).box

    override fun draw(canvas: Canvas, spec: TextSpec, center: PointF) {
        if (SKELETON) return
        val paint = paint(spec)
        val layout = layout(paint, spec, center)
        layout.lines.forEachIndexed { index, line ->
            val width = paint.measureText(line)
            canvas.drawText(line, center.x - width / 2f, layout.firstBaseline + index * layout.lineHeight, paint)
        }
    }

    private class Layout(val lines: List<String>, val box: Rect, val firstBaseline: Float, val lineHeight: Float)

    /** The lines centered on [center], one under the other, each as high as the font's line. */
    private fun layout(paint: Paint, spec: TextSpec, center: PointF): Layout {
        val lines = spec.text.split('\n')
        val metrics = paint.fontMetrics
        val lineHeight = metrics.descent - metrics.ascent
        val width = lines.maxOf { paint.measureText(it) }
        val height = lineHeight * lines.size
        val top = center.y - height / 2f
        val margin = PATCH_MARGIN_PX + paint.textSize * GLYPH_OVERHANG
        val box = Rect(
            floor(center.x - width / 2f - margin).toInt(),
            floor(top - margin).toInt(),
            ceil(center.x + width / 2f + margin).toInt(),
            ceil(top + height + margin).toInt(),
        )
        return Layout(lines, box, top - metrics.ascent, lineHeight)
    }

    private companion object {
        /** Glyphs such as Marker's may reach past their advance; this share of the size is kept around the box. */
        const val GLYPH_OVERHANG = 0.15f
    }
}
