package com.vgl.draw.animation.feature.export

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.feature.export.data.SavedExport

// Numbers of design/context/ExportScreen_done_*.md that have no Spacing token.
private val PreviewHeight = 142.dp
private val CheckSize = 40.dp
private val ContentGap = 12.dp

// As PrimaryButton, which it stands under.
private val ButtonCorner = 16.dp
private val ButtonMinHeight = 52.dp
private val ButtonIconSize = 18.dp

/** The space between the ad and any button (spec export, section 5). */
private val AdGap = Spacing.lg

/**
 * The files are in the gallery (spec export, KB-5): the first frame, the check mark, where they are, then the ad
 * `export_done_native`. In a [low] window "Open in Gallery" and "Back to editor" are at the end of this scrolling part,
 * so something of it still shows above the pinned "Share"; else they are pinned too ([ExportDoneButtons]). [backLabel]
 * is the label of the latter, "Back" when a finished lesson opened the screen.
 */
@Composable
internal fun ExportDoneContent(
    state: ExportUiState.Done,
    low: Boolean,
    backLabel: String,
    onOpenGallery: () -> Unit,
    onBack: () -> Unit,
    doneNative: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val held = remember { HeldHeight() }
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag(ExportTestTags.DONE)
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(ContentGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val project = state.base.project
            val canvas = canvasSize(project.aspectRatio, project.resolution)
            ProjectPreview(
                project = project,
                preview = state.base.preview,
                watermark = state.base.options.watermark,
                modifier = Modifier.size(PreviewHeight * canvas.width / canvas.height, PreviewHeight),
            )
            Icon(
                painter = painterResource(R.drawable.ic_export_check_circle),
                contentDescription = null,
                modifier = Modifier.size(CheckSize),
                tint = colors.primary,
            )
            Text(
                text = stringResource(R.string.export_saved),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            Text(
                text = savedLine(state.saved),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
            )
        }
        Box(Modifier.fillMaxWidth().testTag(ExportTestTags.DONE_NATIVE).heldSpace(held, ContentGap)) {
            doneNative(Modifier.fillMaxWidth())
        }
        if (low) {
            Spacer(Modifier.height(AdGap))
            OpenGalleryButton(onOpenGallery)
            Spacer(Modifier.height(Spacing.sm))
            BackButton(backLabel, onBack)
        }
    }
}

/** "Movies/Frameloop/Bouncing ball.mp4 · 2.4 MB". */
@Composable
private fun savedLine(saved: SavedExport): String {
    val size = Formatter.formatShortFileSize(LocalContext.current, saved.totalBytes)
    return stringResource(R.string.export_saved_path, saved.path, size)
}

/** The buttons pinned under [ExportDoneContent], [AdGap] under it; only "Share" in a [low] window. */
@Composable
internal fun ExportDoneButtons(
    low: Boolean,
    backLabel: String,
    onShare: () -> Unit,
    onOpenGallery: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier.padding(
            start = Spacing.md,
            top = AdGap,
            end = Spacing.md,
            bottom = if (low) Spacing.xs else Spacing.lg,
        ),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        PrimaryButton(
            text = stringResource(R.string.export_share),
            onClick = onShare,
            modifier = Modifier.fillMaxWidth().testTag(ExportTestTags.SHARE),
            icon = rememberVectorPainter(Icons.Outlined.Share),
        )
        if (!low) {
            OpenGalleryButton(onOpenGallery)
            BackButton(backLabel, onBack)
        }
    }
}

@Composable
private fun OpenGalleryButton(onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = ButtonMinHeight).testTag(ExportTestTags.OPEN_GALLERY),
        shape = RoundedCornerShape(ButtonCorner),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(painterResource(R.drawable.ic_export_photo_library), null, Modifier.size(ButtonIconSize))
        Spacer(Modifier.width(Spacing.sm))
        Text(text = stringResource(R.string.export_open_gallery), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun BackButton(label: String, onClick: () -> Unit) {
    PlainButton(label, onClick, Modifier.testTag(ExportTestTags.DONE_BACK))
}
