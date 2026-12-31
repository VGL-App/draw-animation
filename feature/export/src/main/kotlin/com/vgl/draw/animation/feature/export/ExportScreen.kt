package com.vgl.draw.animation.feature.export

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.AdSlot
import com.vgl.draw.animation.core.ads.InContentAds
import com.vgl.draw.animation.core.ads.NativeAdSlot
import com.vgl.draw.animation.core.ads.rememberMarkLeavingApp
import com.vgl.draw.animation.core.ads.rememberShowFullScreenAd
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.feature.export.model.ExportFormat
import java.util.Locale
import kotlinx.coroutines.launch

// Numbers of design/context/ExportScreen_options_*.md that have no Spacing token.
private val MaxContentWidth = 411.dp
private val TopBarMinHeight = 64.dp
private val ExportingTitleStart = 20.dp
private val ButtonBottomGap = 20.dp

/** Size of the close button: the touch target the spec asks for (KB-9). */
internal val TouchTarget = 48.dp

/** A window lower than this is a phone on its side: a lower top bar, the button close to the bottom. */
private val LowWindowMaxHeight = 480.dp
private val LowTopBarMinHeight = 48.dp

private val InContentPlacements =
    listOf(AdPlacement.EXPORT_OPTIONS_MREC, AdPlacement.EXPORT_WAIT_MREC, AdPlacement.EXPORT_DONE_NATIVE)

/**
 * Stateful entry point used by navigation (spec export, KB-1 to KB-7). [onClose] leaves the screen; the system Back
 * is left to the navigation host, except during an export, which it cancels, and once the files are saved. A tap on
 * an option still locked changes nothing and starts [unlock], whose grant goes to the view model, so it is not lost
 * when the activity is built again under the ad. Leaving the app stops an export, a rotation or a fold does not; the
 * screen stays on meanwhile, because a screen that turns itself off would stop it too.
 *
 * Every way out of the saved state shows [leaveAd] first, which calls `onFinished` once it closed, at once when
 * nothing shows. That the user is leaving is saved: built again under the ad, the screen closes without another one.
 *
 * On Android 8 and 9 an export starts only once saving is allowed: [storageAccess] asks at the tap.
 *
 * [unlock] is the rewarded ad `export_rw_extra` with its dialog, [mrec] draws `export_options_mrec`, [waitMrec]
 * `export_wait_mrec`, [doneNative] `export_done_native`, [leaveAd] shows `export_interstitial`, and [onLeftApp] tells
 * the ads that the user went to another app from here. Tests pass fakes.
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
    waitMrec: @Composable (Modifier) -> Unit = { AdSlot(AdPlacement.EXPORT_WAIT_MREC, it) },
    doneNative: @Composable (Modifier) -> Unit = {
        NativeAdSlot(AdPlacement.EXPORT_DONE_NATIVE, it, keepSpaceWhenEmpty = true)
    },
    leaveAd: @Composable (onFinished: () -> Unit) -> () -> Unit = {
        rememberShowFullScreenAd(AdPlacement.EXPORT_INTERSTITIAL, it)
    },
    onLeftApp: () -> Unit = rememberMarkLeavingApp(),
    storageAccess: @Composable (ExportStorageCallbacks) -> ExportStorageAccess = { rememberExportStorageAccess(it) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val noApp = stringResource(R.string.export_no_app)
    val fileGone = stringResource(R.string.export_file_gone)
    val stopped = stringResource(R.string.export_stopped)
    val stoppedNotice by viewModel.stoppedNotice.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val activity = LocalActivity.current
    val context = LocalContext.current
    val extras = unlock(uiState.choices?.extrasUnlocked == true, viewModel::onExtrasGranted)

    BackHandler(enabled = uiState is ExportUiState.Exporting) { viewModel.onCancel() }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        if (activity?.isChangingConfigurations != true) viewModel.onLeftApp()
    }
    if (uiState is ExportUiState.Exporting) KeepScreenOn()
    val leaveDone = rememberLeaveOnce(onClose, leaveAd)
    BackHandler(enabled = uiState is ExportUiState.Done) { leaveDone() }
    val afterOpening: (OpenResult) -> Unit = { result ->
        snackbarHostState.currentSnackbarData?.dismiss()
        when (result) {
            OpenResult.OPENED -> onLeftApp()
            OpenResult.NO_APP -> scope.launch { snackbarHostState.showSnackbar(noApp) }
            OpenResult.FILE_GONE -> scope.launch { snackbarHostState.showSnackbar(fileGone) }
        }
    }
    LaunchedEffect(stoppedNotice) {
        if (!stoppedNotice) return@LaunchedEffect
        // Covered, by an ad for coming back say, or built again: it starts over, until it was seen to its end.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snackbarHostState.showSnackbar(stopped, duration = SnackbarDuration.Long)
            viewModel.onStoppedNoticeShown()
        }
    }
    val storage = storageAccess(
        ExportStorageCallbacks(viewModel::onStorageAnswer, viewModel::onStorageSettingsReturn),
    )
    StorageRefusalMessage(viewModel, snackbarHostState, storage)
    // Every start of an export asks first, also "Try again".
    val withStorage: (() -> Unit) -> Unit = { start ->
        // A message would cover the ad of the next state.
        snackbarHostState.currentSnackbarData?.dismiss()
        if (storage.granted()) start() else storage.ask()
    }
    ExportScreen(
        uiState = uiState,
        adRequired = extras.adRequired,
        snackbarHostState = snackbarHostState,
        onClose = { if (uiState is ExportUiState.Done) leaveDone() else onClose() },
        onRetry = viewModel::open,
        onFormatClick = { if (viewModel.onFormatClick(it)) extras.start() },
        onResolutionClick = viewModel::onResolutionClick,
        onWatermarkChange = { if (viewModel.onWatermarkChange(it)) extras.start() },
        onExport = { withStorage(viewModel::onExport) },
        onCancel = viewModel::onCancel,
        onTryAgain = { withStorage(viewModel::onTryAgain) },
        onShare = {
            (uiState as? ExportUiState.Done)?.let { done ->
                context.shareExport(done.saved).also(viewModel::onShared).also(afterOpening)
            }
        },
        onOpenGallery = {
            (uiState as? ExportUiState.Done)?.let { done ->
                context.openInGallery(done.saved).also(viewModel::onGalleryOpened).also(afterOpening)
            }
        },
        fromLesson = viewModel.fromLesson,
        mrec = mrec,
        waitMrec = waitMrec,
        doneNative = doneNative,
    )
}

/** Says why nothing was exported after a refusal, with the way to allow it (spec export, KB-8). */
@Composable
private fun StorageRefusalMessage(
    viewModel: ExportViewModel,
    snackbarHostState: SnackbarHostState,
    storage: ExportStorageAccess,
) {
    val refusal by viewModel.storageRefusal.collectAsStateWithLifecycle()
    val message = stringResource(R.string.export_storage_refused)
    val allow = stringResource(R.string.export_storage_allow)
    val settings = stringResource(R.string.export_storage_settings)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(refusal) {
        val shown = refusal ?: return@LaunchedEffect
        // Built again, or covered: it starts over, until it was answered or seen to its end.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            val label = if (shown.canAskAgain) allow else settings
            val result = snackbarHostState.showSnackbar(message, label, duration = SnackbarDuration.Long)
            viewModel.onStorageRefusalShown(shown)
            if (result == SnackbarResult.ActionPerformed) {
                if (shown.canAskAgain) storage.ask() else storage.openSettings()
            }
        }
    }
}

/** An action that shows [leaveAd] and then calls [onClose], once however often it is called. */
@Composable
private fun rememberLeaveOnce(
    onClose: () -> Unit,
    leaveAd: @Composable (onFinished: () -> Unit) -> () -> Unit,
): () -> Unit {
    val currentOnClose by rememberUpdatedState(onClose)
    var leaving by rememberSaveable { mutableStateOf(false) }
    // Not a state: nothing is drawn from it. Set once closed, and when this composition leaves: an onFinished it handed
    // to the ad must then not close the screen that came after it.
    val closed = remember { ClosedMark() }
    DisposableEffect(Unit) { onDispose { closed.value = true } }
    val close: () -> Unit = {
        if (!closed.value) {
            closed.value = true
            currentOnClose()
        }
    }
    val showAd = leaveAd(close)
    val leavingAtStart = remember { leaving }
    LaunchedEffect(Unit) {
        if (leavingAtStart) close()
    }
    return {
        if (!leaving) {
            leaving = true
            showAd()
        }
    }
}

private class ClosedMark {
    var value = false
}

@Composable
private fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

/**
 * The Export screen without state: top bar, the options in a scrolling column, the export button pinned at the
 * bottom, 24 dp under the scrolling part so the ad never touches it. One column at most as wide as the design,
 * centred (spec export, question 12), laid out from the space it is given. [adRequired]: a locked option would ask
 * for an ad, so the locked options carry their "Ad" marks. [mrec] sits under the card of the project. [scrollState]
 * is a parameter so screenshots can open scrolled to the end. During an export the screen has no close button, only
 * "Cancel" ([onCancel]), and [waitMrec]; an error has no ad; files saved have [doneNative]. Messages show above the
 * pinned buttons. [fromLesson]: a finished lesson opened the screen, so the button that leaves it says "Back" instead
 * of "Back to editor" (spec export, question 9).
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
    onCancel: () -> Unit = {},
    onTryAgain: () -> Unit = {},
    onShare: () -> Unit = {},
    onOpenGallery: () -> Unit = {},
    fromLesson: Boolean = false,
    mrec: @Composable (Modifier) -> Unit = { AdSlot(AdPlacement.EXPORT_OPTIONS_MREC, it) },
    waitMrec: @Composable (Modifier) -> Unit = { AdSlot(AdPlacement.EXPORT_WAIT_MREC, it) },
    doneNative: @Composable (Modifier) -> Unit = {
        NativeAdSlot(AdPlacement.EXPORT_DONE_NATIVE, it, keepSpaceWhenEmpty = true)
    },
    scrollState: ScrollState = rememberScrollState(),
) {
    val backLabel = stringResource(if (fromLesson) R.string.export_back else R.string.export_back_to_editor)
    // The same list in every state: a new one would count as a new screen.
    InContentAds(InContentPlacements) {
        Surface(
            modifier = modifier.fillMaxSize().testTag(ExportTestTags.SCREEN),
            color = MaterialTheme.colorScheme.background,
        ) {
            BoxWithConstraints(contentAlignment = Alignment.TopCenter) {
                val low = maxHeight < LowWindowMaxHeight
                Column(Modifier.widthIn(max = MaxContentWidth).fillMaxHeight()) {
                    val topBarHeight = if (low) LowTopBarMinHeight else TopBarMinHeight
                    if (uiState is ExportUiState.Exporting) {
                        ExportingTopBar(minHeight = topBarHeight)
                    } else {
                        ExportTopBar(minHeight = topBarHeight, onClose = onClose)
                    }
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
                            is ExportUiState.Exporting -> ExportProgressContent(uiState, onCancel, waitMrec)
                            is ExportUiState.Error ->
                                ExportErrorContent(uiState.reason, low, backLabel, onTryAgain, onClose)
                            is ExportUiState.Done ->
                                ExportDoneContent(uiState, low, backLabel, onOpenGallery, onBack = onClose, doneNative)
                            ExportUiState.Failed -> OpenFailed(onRetry, Modifier.align(Alignment.Center))
                            ExportUiState.Loading -> Unit
                        }
                        // Above the pinned button: one message asks to tap it.
                        SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
                    }
                    if (uiState is ExportUiState.Done) {
                        ExportDoneButtons(low, backLabel, onShare, onOpenGallery, onBack = onClose)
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
            }
        }
    }
}

/** Only the title: "Cancel" is the way out of an export. */
@Composable
private fun ExportingTopBar(minHeight: Dp) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .padding(start = ExportingTitleStart, end = Spacing.sm),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text = stringResource(R.string.export_exporting), style = MaterialTheme.typography.headlineSmall)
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
    const val PROGRESS = "export_progress"
    const val CANCEL = "export_cancel"

    /** The place of `export_wait_mrec`, with the space it keeps. */
    const val WAIT_MREC = "export_wait_mrec"
    const val ERROR = "export_error"
    const val ERROR_RETRY = "export_error_retry"
    const val ERROR_BACK = "export_error_back"
    const val DONE = "export_done"
    const val SHARE = "export_share"
    const val OPEN_GALLERY = "export_open_gallery"
    const val DONE_BACK = "export_done_back"

    /** The place of `export_done_native`, with the space it keeps. */
    const val DONE_NATIVE = "export_done_native"

    /** `export_format_mp4`, `export_format_png_sequence`, and so on. */
    fun format(format: ExportFormat): String = "export_format_" + format.name.lowercase(Locale.ROOT)

    /** `export_quality_p720`, `export_quality_p1080`. */
    fun quality(resolution: Resolution): String = "export_quality_" + resolution.name.lowercase(Locale.ROOT)
}
