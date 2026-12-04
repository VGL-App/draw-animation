package com.vgl.draw.animation.feature.export

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.data.ExportRepository
import com.vgl.draw.animation.feature.export.model.ExportFormat
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The options of the Export screen (spec export, KB-1 to KB-3). */
@HiltViewModel
class ExportViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: ExportRepository,
    private val analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    private val state = MutableStateFlow<ExportUiState>(ExportUiState.Loading)
    val uiState: StateFlow<ExportUiState> = state.asStateFlow()

    /** Opens the project of the destination: when the screen opens, and again from "Try again". */
    fun open() = Unit

    /** True when [format] is still locked: nothing changed, and the screen asks for the rewarded ad. */
    fun onFormatClick(format: ExportFormat): Boolean = false

    fun onResolutionClick(resolution: Resolution) = Unit

    /** True when turning the watermark off is still locked: nothing changed, and the screen asks for the ad. */
    fun onWatermarkChange(enabled: Boolean): Boolean = false

    /** The rewarded action was granted; [adWatched] when an ad was really watched for it. */
    fun onExtrasGranted(adWatched: Boolean) = Unit

    internal companion object {
        const val LOG_TAG = "Export"
        const val EVENT_EXPORT_OPTION_UNLOCK_REWARDED = "export_option_unlock_rewarded"
        const val PARAM_OPTION = "option"
        const val KEY_PROJECT_ID = "projectId"
    }
}
