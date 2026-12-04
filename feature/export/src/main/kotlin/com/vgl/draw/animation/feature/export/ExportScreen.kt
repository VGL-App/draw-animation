package com.vgl.draw.animation.feature.export

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.AdSlot
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.model.ExportFormat
import java.util.Locale

/** Stateful entry point used by navigation (spec export, KB-1). */
@Composable
internal fun ExportRoute(
    onClose: () -> Unit,
    viewModel: ExportViewModel = hiltViewModel(),
    unlock: @Composable (
        unlocked: Boolean,
        onGranted: (adWatched: Boolean) -> Unit,
    ) -> ExportUnlock = { unlocked, onGranted ->
        rememberExportUnlock(unlocked, onGranted)
    },
    mrec: @Composable (Modifier) -> Unit = { AdSlot(AdPlacement.EXPORT_OPTIONS_MREC, it) },
) {
    Box(Modifier)
}

/** The Export screen without state. */
@Composable
internal fun ExportScreen(
    uiState: ExportUiState,
    adRequired: Boolean,
    snackbarHostState: SnackbarHostState,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onFormatClick: (ExportFormat) -> Unit,
    onResolutionClick: (Resolution) -> Unit,
    onWatermarkChange: (Boolean) -> Unit,
    onExport: () -> Unit,
    modifier: Modifier = Modifier,
    mrec: @Composable (Modifier) -> Unit = { AdSlot(AdPlacement.EXPORT_OPTIONS_MREC, it) },
    scrollState: ScrollState = rememberScrollState(),
) {
    Box(modifier)
}

/** Test tags of the Export screen, also read by the emulator scenarios. */
object ExportTestTags {
    const val SCREEN = "export_screen"
    const val CLOSE = "export_close"
    const val CONTENT = "export_content"
    const val PREVIEW = "export_preview"
    const val MREC = "export_mrec"
    const val AD_BADGE = "export_ad_badge"
    const val WATERMARK = "export_watermark"
    const val START = "export_start"
    const val RETRY = "export_retry"

    /** `export_format_mp4`, `export_format_png_sequence`, and so on. */
    fun format(format: ExportFormat): String = "export_format_" + format.name.lowercase(Locale.ROOT)

    /** `export_quality_p720`, `export_quality_p1080`. */
    fun quality(resolution: Resolution): String = "export_quality_" + resolution.name.lowercase(Locale.ROOT)
}
