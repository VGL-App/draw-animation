package com.vgl.draw.animation.feature.projects

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vgl.draw.animation.core.designsystem.component.ProgressBar
import com.vgl.draw.animation.core.designsystem.theme.Spacing

// Numbers of design/context/ProjectsScreen_restoring_*.md and ProjectsScreen_restore-error_*.md that have no token.
private val ProgressCardMaxWidth = 348.dp
private val ErrorCardMaxWidth = 328.dp
private val CardCorner = 20.dp
private val HeroIcon = 28.dp
private val ButtonCorner = 14.dp
private val ButtonMinHeight = 48.dp
private val ButtonPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 24.dp, bottom = 12.dp)

// 348 dp on a 360 dp window leaves 6 dp each side, so the inside is 300 dp, the width an MREC needs (ads-guide.md).
private val ProgressCardSideMargin = 6.dp

// The design's card without its ad (562 - 250 dp): the card's bottom is placed as if it were centred at this height
// plus the tallest ad seen, so "Cancel" stays in place when the text or the ad changes height.
private val ProgressCardHeightWithoutAd = 312.dp

/**
 * The dialog shown while a backup file is restored (spec projects, KB-9): icon, title ("Restoring “<name>”", the
 * project count for a file of several projects, or "Restoring…" before the summary is read), text, progress, frames
 * and percent, then [ad] (`restore_mrec`) last in the scrolling part, and "Cancel" pinned under it, 24 dp from the
 * ad's visible part. A tap outside does nothing; Back is "Cancel". The card's bottom edge is anchored, so content or
 * an ad that changes height moves the top edge, never "Cancel" under the user's finger.
 */
@Composable
internal fun RestoreProgressDialog(
    state: RestoreUi.Restoring,
    ad: @Composable (Modifier) -> Unit,
    onCancel: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        val density = LocalDensity.current
        // The tallest the ad has been in this dialog, in px.
        var reservedAd by remember { mutableIntStateOf(0) }
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            val reserved = with(density) { reservedAd.toDp() }
            val bottom = ((maxHeight - ProgressCardHeightWithoutAd - reserved) / 2).coerceAtLeast(0.dp)
            Column(
                modifier = Modifier
                    .padding(bottom = bottom)
                    .padding(horizontal = ProgressCardSideMargin)
                    .widthIn(max = ProgressCardMaxWidth)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(CardCorner))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .testTag(RestoreTestTags.DIALOG)
                    .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .testTag(RestoreTestTags.SCROLL),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_restore),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(HeroIcon),
                    )
                    Text(
                        text = restoringTitle(state),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.projects_restoring_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val fraction = if (state.totalFrames > 0) {
                        (state.doneFrames.toFloat() / state.totalFrames).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    ProgressBar(progress = { fraction })
                    if (state.summaryKnown) RestoreMeta(state)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .onSizeChanged { if (it.height > reservedAd) reservedAd = it.height },
                        contentAlignment = Alignment.TopCenter,
                    ) { ad(Modifier) }
                }
                Spacer(Modifier.height(Spacing.md))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = Spacing.sm),
                    horizontalArrangement = Arrangement.End,
                ) {
                    // Explicit colors: a text button on the card would otherwise pick its own (CLAUDE.md, step 10).
                    TextButton(
                        onClick = onCancel,
                        shape = RoundedCornerShape(ButtonCorner),
                        contentPadding = ButtonPadding,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.heightIn(min = ButtonMinHeight).testTag(RestoreTestTags.CANCEL),
                    ) {
                        Text(
                            text = stringResource(R.string.projects_restoring_cancel),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun restoringTitle(state: RestoreUi.Restoring): String {
    val name = state.projectName
    return when {
        !state.summaryKnown -> stringResource(R.string.projects_restoring_title_unknown)
        name != null -> stringResource(R.string.projects_restoring_title, name)
        else -> pluralStringResource(R.plurals.projects_restoring_title_many, state.projectCount, state.projectCount)
    }
}

/** "<done> of <total> frames" on the left, the percent (rounded down) on the right. */
@Composable
private fun RestoreMeta(state: RestoreUi.Restoring) {
    val percent = if (state.totalFrames > 0) {
        (state.doneFrames.toLong() * 100 / state.totalFrames).toInt().coerceIn(0, 100)
    } else {
        0
    }
    Row(Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.projects_restoring_frames, state.doneFrames, state.totalFrames),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(R.string.projects_restoring_percent, percent),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * The dialog shown when a backup file cannot be restored (spec projects, KB-10): "Can't open this file", the text of
 * [kind], "Close" and "Choose another file". No ad.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RestoreErrorDialog(kind: RestoreErrorKind, onClose: () -> Unit, onChooseAnother: () -> Unit) {
    BasicAlertDialog(onDismissRequest = onClose) {
        Column(
            modifier = Modifier
                .widthIn(max = ErrorCardMaxWidth)
                .clip(RoundedCornerShape(CardCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .testTag(RestoreTestTags.ERROR_DIALOG)
                .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_error),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(HeroIcon),
            )
            Text(
                text = stringResource(R.string.projects_restore_error_title),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(kind.textRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
            ) {
                TextButton(
                    onClick = onClose,
                    shape = RoundedCornerShape(ButtonCorner),
                    contentPadding = ButtonPadding,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                    modifier = Modifier.heightIn(min = ButtonMinHeight).testTag(RestoreTestTags.ERROR_CLOSE),
                ) {
                    Text(
                        text = stringResource(R.string.projects_restore_error_close),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Button(
                    onClick = onChooseAnother,
                    shape = RoundedCornerShape(ButtonCorner),
                    contentPadding = ButtonPadding,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier.heightIn(min = ButtonMinHeight).testTag(RestoreTestTags.ERROR_CHOOSE),
                ) {
                    Text(
                        text = stringResource(R.string.projects_restore_error_choose),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
    }
}

private val RestoreErrorKind.textRes: Int
    get() = when (this) {
        RestoreErrorKind.NOT_A_BACKUP -> R.string.projects_restore_error_damaged
        RestoreErrorKind.NEWER_VERSION -> R.string.projects_restore_error_newer
        RestoreErrorKind.NO_SPACE -> R.string.projects_message_no_space
        RestoreErrorKind.WRITE_FAILED -> R.string.projects_restore_error_failed
    }

/** Tags of the restore dialogs for UI tests. */
object RestoreTestTags {
    const val DIALOG = "restore_dialog"
    const val SCROLL = "restore_scroll"
    const val CANCEL = "restore_cancel"
    const val ERROR_DIALOG = "restore_error_dialog"
    const val ERROR_CLOSE = "restore_error_close"
    const val ERROR_CHOOSE = "restore_error_choose"
}
