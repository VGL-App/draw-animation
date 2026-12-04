package com.vgl.draw.animation.feature.export

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.AdSlot
import com.vgl.draw.animation.core.ads.InContentAds
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.model.ExportFormat
import java.util.Locale
import kotlinx.coroutines.launch

// Numbers of design/context/ExportScreen_options_*.md that have no Spacing token.
private val MaxContentWidth = 411.dp
private val TopBarMinHeight = 64.dp
private val ButtonBottomGap = 20.dp

/** Size of the close button: the touch target the spec asks for (KB-9). */
internal val TouchTarget = 48.dp

/** A window lower than this is a phone on its side: a lower top bar, the button close to the bottom. */
private val LowWindowMaxHeight = 480.dp
private val LowTopBarMinHeight = 48.dp

/**
 * Stateful entry point used by navigation (spec export, KB-1 to KB-3). [onClose] leaves the screen; the system Back
 * is left to the navigation host. A tap on an option still locked changes nothing and starts [unlock], whose grant
 * goes to the view model, so it is not lost when the activity is built again under the ad. [unlock] is the rewarded
 * ad `export_rw_extra` with its dialog and [mrec] draws `export_options_mrec`; tests pass fakes for both.
 * "Export MP4" only says "Coming soon" until files are made (T-045).
 */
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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val comingSoon = stringResource(R.string.export_coming_soon)
    val extras = unlock((uiState as? ExportUiState.Options)?.extrasUnlocked == true, viewModel::onExtrasGranted)
    ExportScreen(
        uiState = uiState,
        adRequired = extras.adRequired,
        snackbarHostState = snackbarHostState,
        onClose = onClose,
        onRetry = viewModel::open,
        onFormatClick = { if (viewModel.onFormatClick(it)) extras.start() },
        onResolutionClick = viewModel::onResolutionClick,
        onWatermarkChange = { if (viewModel.onWatermarkChange(it)) extras.start() },
        onExport = {
            scope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(comingSoon)
            }
        },
        mrec = mrec,
    )
}

/**
 * The Export screen without state: top bar, the options in a scrolling column, the export button pinned at the
 * bottom, 24 dp under the scrolling part so the ad never touches it. One column at most as wide as the design,
 * centred (spec export, question 12), laid out from the space it is given. [adRequired]: a locked option would ask
 * for an ad, so the locked options carry their "Ad" marks. [mrec] sits under the card of the project. [scrollState]
 * is a parameter so screenshots can open scrolled to the end. Messages show at the bottom, over the pinned button.
 *
 * The root is a [Surface]: it gives the texts and the close icon their color in the dark theme.
 */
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
    InContentAds(listOf(AdPlacement.EXPORT_OPTIONS_MREC)) {
        Surface(
            modifier = modifier.fillMaxSize().testTag(ExportTestTags.SCREEN),
            color = MaterialTheme.colorScheme.background,
        ) {
            BoxWithConstraints(contentAlignment = Alignment.TopCenter) {
                val low = maxHeight < LowWindowMaxHeight
                Column(Modifier.widthIn(max = MaxContentWidth).fillMaxHeight()) {
                    ExportTopBar(minHeight = if (low) LowTopBarMinHeight else TopBarMinHeight, onClose = onClose)
                    Box(Modifier.weight(1f).fillMaxWidth()) {
                        when (uiState) {
                            is ExportUiState.Options -> ExportOptionsContent(
                                state = uiState,
                                adRequired = adRequired,
                                onFormatClick = onFormatClick,
                                onResolutionClick = onResolutionClick,
                                onWatermarkChange = onWatermarkChange,
                                mrec = mrec,
                                scrollState = scrollState,
                            )
                            ExportUiState.Failed -> OpenFailed(onRetry, Modifier.align(Alignment.Center))
                            ExportUiState.Loading -> Unit
                        }
                    }
                    if (uiState is ExportUiState.Options) {
                        PrimaryButton(
                            text = stringResource(startLabel(uiState.options.format)),
                            onClick = onExport,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    start = Spacing.md,
                                    top = Spacing.lg,
                                    end = Spacing.md,
                                    bottom = if (low) Spacing.xs else ButtonBottomGap,
                                )
                                .testTag(ExportTestTags.START),
                            icon = painterResource(R.drawable.ic_export_ios_share),
                        )
                    }
                }
                SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
            }
        }
    }
}

/** The close button and the title. At least [minHeight] high, so the title is not cut at a large font size. */
@Composable
private fun ExportTopBar(minHeight: Dp, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(start = Spacing.xs, end = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(TouchTarget).testTag(ExportTestTags.CLOSE)) {
            Icon(painterResource(R.drawable.ic_export_close), stringResource(R.string.export_close))
        }
        Text(text = stringResource(R.string.export_title), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun OpenFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.export_open_failed), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onRetry, modifier = Modifier.testTag(ExportTestTags.RETRY)) {
            Text(stringResource(R.string.export_retry))
        }
    }
}

/** The label of the pinned button (spec export, KB-2). */
private fun startLabel(format: ExportFormat): Int = when (format) {
    ExportFormat.MP4 -> R.string.export_start_mp4
    ExportFormat.GIF -> R.string.export_start_gif
    ExportFormat.PNG_SEQUENCE -> R.string.export_start_png_sequence
    ExportFormat.TRANSPARENT_GIF -> R.string.export_start_transparent_gif
}

/** Test tags of the Export screen, also read by the emulator scenarios. */
object ExportTestTags {
    const val SCREEN = "export_screen"
    const val CLOSE = "export_close"

    /** The scrolling part between the top bar and the pinned button. */
    const val CONTENT = "export_content"
    const val PREVIEW = "export_preview"

    /** The place of `export_options_mrec`, with the space it keeps. */
    const val MREC = "export_mrec"

    /** On each format still locked behind the rewarded ad. */
    const val AD_BADGE = "export_ad_badge"
    const val WATERMARK = "export_watermark"
    const val START = "export_start"
    const val RETRY = "export_retry"

    /** `export_format_mp4`, `export_format_png_sequence`, and so on. */
    fun format(format: ExportFormat): String = "export_format_" + format.name.lowercase(Locale.ROOT)

    /** `export_quality_p720`, `export_quality_p1080`. */
    fun quality(resolution: Resolution): String = "export_quality_" + resolution.name.lowercase(Locale.ROOT)
}
