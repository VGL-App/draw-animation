package com.vgl.draw.animation.feature.export

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.feature.export.data.ExportFailure
import com.vgl.draw.animation.feature.export.model.ExportFormat

// Numbers of design/context/ExportScreen_exporting_*.md and ExportScreen_error_*.md that have no Spacing token.
private val PreviewMaxHeight = 284.dp
private val PreviewMinHeight = 56.dp
private val BarHeight = 8.dp
private val ErrorCircle = 72.dp
private val ErrorIcon = 36.dp

/** The ad of 300 x 250 dp and the space between it and what is above and under it. */
private val AdGap = Spacing.lg
private val AdSpace = 250.dp + AdGap * 2

/** The scrolling part without the picture, at the normal text size: its top padding, texts, bar, button and gaps. */
private val AroundPreview = Spacing.lg + 28.dp + BarHeight + 16.dp + TouchTarget + Spacing.md * 4

/** The smallest picture for which the ad is pinned; with less space the ad scrolls under "Cancel". */
private val PinnedPreviewMinHeight = 96.dp

/**
 * An export running (spec export, KB-4): the frame being made, the progress, "Cancel", then the ad. The ad is pinned
 * at the bottom where there is room, else it is the last thing of the scrolling column; "Cancel" is never closer to
 * it than [AdGap]. The picture takes what is left, so "Cancel" shows without scrolling at the normal text size. The
 * space of the ad is always counted, so nothing jumps when it comes.
 */
@Composable
internal fun ExportProgressContent(
    state: ExportUiState.Exporting,
    onCancel: () -> Unit,
    waitMrec: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val pinned = maxHeight >= AdSpace + AroundPreview + PinnedPreviewMinHeight
        val previewRoom = maxHeight - AroundPreview - if (pinned) AdSpace else 0.dp
        val preview = previewSize(state.base.project, maxWidth - Spacing.lg * 2, minOf(previewRoom, PreviewMaxHeight))
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Progress(state, preview, onCancel)
                if (!pinned) WaitAd(waitMrec)
            }
            if (pinned) WaitAd(waitMrec)
        }
    }
}

@Composable
private fun Progress(state: ExportUiState.Exporting, preview: DpSize?, onCancel: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = Modifier.fillMaxWidth().padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (preview != null) {
            ProjectPreview(
                project = state.base.project,
                preview = state.framePreview ?: state.base.preview,
                watermark = state.base.options.watermark,
                modifier = Modifier.size(preview),
            )
        }
        Text(
            text = stringResource(makingLabel(state.base.options.format)),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        LinearProgressIndicator(
            progress = { state.framesDone.toFloat() / state.frameCount },
            modifier = Modifier
                .fillMaxWidth()
                .height(BarHeight)
                .clip(CircleShape)
                .testTag(ExportTestTags.PROGRESS),
            color = colors.primary,
            trackColor = colors.surfaceContainerHigh,
            strokeCap = StrokeCap.Round,
            gapSize = 0.dp,
            drawStopIndicator = {},
        )
        // Two lines when the text is large.
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = stringResource(R.string.export_frames_done, state.framesDone, state.frameCount),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.labelMedium,
            )
            val seconds = state.secondsLeft
            Text(
                text = if (seconds == null) {
                    stringResource(R.string.export_percent, state.percent)
                } else {
                    stringResource(R.string.export_percent_time_left, state.percent, seconds)
                },
                style = MaterialTheme.typography.labelMedium,
            )
        }
        PlainButton(stringResource(R.string.export_cancel), onCancel, Modifier.testTag(ExportTestTags.CANCEL))
    }
}

/** `export_wait_mrec`, [AdGap] under what is above it. Takes no space until an ad has shown, except at the bottom. */
@Composable
private fun WaitAd(waitMrec: @Composable (Modifier) -> Unit) {
    val held = remember { HeldHeight() }
    Box(
        modifier = Modifier.fillMaxWidth().testTag(ExportTestTags.WAIT_MREC).heldSpace(held, AdGap),
        contentAlignment = Alignment.TopCenter,
    ) {
        waitMrec(Modifier)
    }
    Spacer(Modifier.height(AdGap))
}

/** An export that did not finish (spec export, KB-6). No ad here. [backLabel] is the label of the button that leaves. */
@Composable
internal fun ExportErrorContent(
    reason: ExportFailure,
    low: Boolean,
    backLabel: String,
    onTryAgain: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().testTag(ExportTestTags.ERROR)) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier.size(ErrorCircle).background(colors.errorContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_export_error),
                    contentDescription = null,
                    modifier = Modifier.size(ErrorIcon),
                    tint = colors.onErrorContainer,
                )
            }
            Text(
                text = stringResource(R.string.export_error_title),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                text = when (reason) {
                    is ExportFailure.LowStorage ->
                        stringResource(R.string.export_error_low_storage, reason.freeUpMegabytes)
                    ExportFailure.SizeNotSupported -> stringResource(R.string.export_error_size)
                    ExportFailure.Other -> stringResource(R.string.export_error_other)
                },
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        Column(
            modifier = Modifier.padding(
                start = Spacing.md,
                top = Spacing.sm,
                end = Spacing.md,
                bottom = if (low) Spacing.xs else Spacing.lg,
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            PrimaryButton(
                text = stringResource(R.string.export_retry),
                onClick = onTryAgain,
                modifier = Modifier.fillMaxWidth().testTag(ExportTestTags.ERROR_RETRY),
                icon = rememberVectorPainter(Icons.Rounded.Refresh),
            )
            PlainButton(
                text = backLabel,
                onClick = onBack,
                modifier = Modifier.testTag(ExportTestTags.ERROR_BACK),
            )
        }
    }
}

@Composable
internal fun PlainButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = TouchTarget),
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
    ) {
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

/** The largest size of the project's shape inside [maxWidth] x [maxHeight]; null when that is too low to be useful. */
private fun previewSize(project: Project, maxWidth: Dp, maxHeight: Dp): DpSize? {
    if (maxHeight < PreviewMinHeight) return null
    val canvas = canvasSize(project.aspectRatio, project.resolution)
    val scale = minOf(maxWidth / canvas.width, maxHeight / canvas.height)
    return DpSize(scale * canvas.width, scale * canvas.height)
}

private fun makingLabel(format: ExportFormat): Int = when (format) {
    ExportFormat.MP4 -> R.string.export_making_video
    ExportFormat.GIF, ExportFormat.TRANSPARENT_GIF -> R.string.export_making_gif
    ExportFormat.PNG_SEQUENCE -> R.string.export_making_images
}
