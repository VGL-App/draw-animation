package com.vgl.draw.animation.feature.export

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions

/** Every state of the Export screen (spec export, KB-1 to KB-3). Later tickets add the states of an export. */
sealed interface ExportUiState {
    data object Loading : ExportUiState

    /** The project could not be opened; the screen offers "Try again". */
    data object Failed : ExportUiState

    /**
     * The user chooses. [preview] is the first frame of [project], null until it is read or when it cannot be read.
     * [extrasUnlocked]: the three extra options ([ExportExtra]) were opened for this visit of the screen.
     */
    data class Options(
        val project: Project,
        val preview: ImageBitmap?,
        val options: ExportOptions,
        val extrasUnlocked: Boolean,
    ) : ExportUiState
}

/**
 * The options one rewarded ad opens together (spec export, KB-3). [code] is the value of the `option` parameter of
 * `export_option_unlock_rewarded`.
 */
enum class ExportExtra(val code: String) {
    NO_WATERMARK("no_watermark"),
    PNG_SEQUENCE("png_sequence"),
    TRANSPARENT_GIF("transparent_gif"),
    ;

    /** [options] with this extra chosen. */
    fun applyTo(options: ExportOptions): ExportOptions = when (this) {
        NO_WATERMARK -> options.copy(watermark = false)
        PNG_SEQUENCE -> options.copy(format = ExportFormat.PNG_SEQUENCE)
        TRANSPARENT_GIF -> options.copy(format = ExportFormat.TRANSPARENT_GIF)
    }

    companion object {
        /** The extra that choosing [format] needs; null for the free formats. */
        fun of(format: ExportFormat): ExportExtra? = when (format) {
            ExportFormat.MP4, ExportFormat.GIF -> null
            ExportFormat.PNG_SEQUENCE -> PNG_SEQUENCE
            ExportFormat.TRANSPARENT_GIF -> TRANSPARENT_GIF
        }
    }
}
