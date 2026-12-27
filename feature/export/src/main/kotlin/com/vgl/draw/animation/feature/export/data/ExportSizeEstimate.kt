package com.vgl.draw.animation.feature.export.data

import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.render.RenderSize
import com.vgl.draw.animation.feature.export.encode.AndroidEncoder
import com.vgl.draw.animation.feature.export.encode.BYTES_PER_SAMPLE
import com.vgl.draw.animation.feature.export.encode.ExportTimeline
import com.vgl.draw.animation.feature.export.encode.soundSchedule
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions

/** About how much space an export takes, to tell the user how much to free up (plan T-045, question 3). */
internal object ExportSizeEstimate {
    /** The files, twice because they are copied into the gallery, and the decoded sounds of an MP4. */
    fun bytes(project: Project, options: ExportOptions): Long {
        val size = RenderSize.forExport(project, options.resolution)
        val pixels = size.width.toLong() * size.height * project.frames.size
        return when (options.format) {
            ExportFormat.MP4 -> {
                val timeline = ExportTimeline(project.frames.map { it.hold }, project.frameRate.fps)
                val bits = AndroidEncoder.videoBits(size.width, size.height) + AndroidEncoder.AUDIO_BITS
                val file = bits * timeline.durationMicros / MICROS_PER_SECOND / BITS_PER_BYTE
                COPIES * file + soundSchedule(project, timeline).sumOf { it.sampleCount } * BYTES_PER_SAMPLE
            }
            ExportFormat.GIF, ExportFormat.TRANSPARENT_GIF -> COPIES * pixels / GIF_PIXELS_PER_BYTE
            ExportFormat.PNG_SEQUENCE -> COPIES * pixels / PNG_PIXELS_PER_BYTE
        }
    }

    private const val COPIES = 2L
    private const val MICROS_PER_SECOND = 1_000_000L
    private const val BITS_PER_BYTE = 8L

    // Measured on a drawing of 40 strokes: 0.049 byte per pixel in a GIF, 0.186 in a PNG (plan T-045, section 4.1).
    private const val GIF_PIXELS_PER_BYTE = 10L
    private const val PNG_PIXELS_PER_BYTE = 4L
}
