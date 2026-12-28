package com.vgl.draw.animation.feature.export

import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.data.SavedExport
import com.vgl.draw.animation.feature.export.model.ExportFormat
import com.vgl.draw.animation.feature.export.model.ExportOptions

/** Every state of the Export screen (spec export, KB-1 to KB-7). */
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

    /**
     * Files are being made with the choices of [base], which the screen goes back to. [framePreview] is a frame just
     * made, null until one is read. [secondsLeft] is null while it cannot be told.
     */
    data class Exporting(
        val base: Options,
        val framePreview: ImageBitmap?,
        val framesDone: Int,
        val frameCount: Int,
        val secondsLeft: Int?,
    ) : ExportUiState {
        /** Rounded down, so 100 means that every frame is made. */
        val percent: Int get() = framesDone * 100 / frameCount
    }

    /** The export with the choices of [base] did not finish. */
    data class Error(val base: Options, val reason: ExportFailure) : ExportUiState

    /** The export with the choices of [base] is in the gallery. */
    data class Done(val base: Options, val saved: SavedExport) : ExportUiState
}

/** The choices behind this state, null when no project is open. */
internal val ExportUiState.choices: ExportUiState.Options?
    get() = when (this) {
        is ExportUiState.Options -> this
        is ExportUiState.Exporting -> base
        is ExportUiState.Error -> base
        is ExportUiState.Done -> base
        ExportUiState.Loading, ExportUiState.Failed -> null
    }

/** The same state with other [choices]; unchanged when no project is open. */
internal fun ExportUiState.withChoices(choices: ExportUiState.Options): ExportUiState = when (this) {
    is ExportUiState.Options -> choices
    is ExportUiState.Exporting -> copy(base = choices)
    is ExportUiState.Error -> copy(base = choices)
    is ExportUiState.Done -> copy(base = choices)
    ExportUiState.Loading, ExportUiState.Failed -> this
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

/**
 * Saving to the gallery was refused. With [canAskAgain] the system asks once more, else only the settings help. Each
 * refusal is its own object, so a new one shows again while the message of the last is still closing.
 */
class StorageRefusal(val canAskAgain: Boolean)
