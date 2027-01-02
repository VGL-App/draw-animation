package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing

// Numbers of design/context/LessonsScreen_opening_*.md and LessonsScreen_open-failed_*.md that have no token.
private val CardMaxWidth = 328.dp
private val CardCorner = 20.dp
private val SpinnerSize = 40.dp
private val SpinnerStroke = 4.dp
private val ButtonCorner = 14.dp
private val ButtonMinHeight = 48.dp
private val ButtonPadding = PaddingValues(start = 20.dp, top = 12.dp, end = 24.dp, bottom = 12.dp)

/**
 * The dialog of a lesson being opened (spec lessons, KB-3, KB-4): "Opening lesson…" with a spinner, or "Couldn't open
 * the lesson" with "Cancel" and "Try again", or "Start over" when its drawing is broken. One window for all, so the
 * app's "no internet" dialog, opened by a failed download, stays above it. A tap outside does nothing; Back is
 * [onCancel].
 */
@Composable
internal fun LessonOpenDialog(
    state: LessonOpeningUi,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onStartOver: () -> Unit,
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .padding(horizontal = Spacing.md)
                .widthIn(max = CardMaxWidth)
                .fillMaxWidth()
                .clip(RoundedCornerShape(CardCorner))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .testTag(LessonsTestTags.OPEN_DIALOG)
                .verticalScroll(rememberScrollState())
                .padding(start = Spacing.lg, top = Spacing.lg, end = Spacing.lg, bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            when (state) {
                is LessonOpeningUi.Opening -> Opening(state.title)
                is LessonOpeningUi.Failed -> NotOpened(
                    message = stringResource(R.string.lessons_open_failed_message),
                    action = stringResource(R.string.lessons_retry),
                    actionTag = LessonsTestTags.OPEN_RETRY,
                    onCancel = onCancel,
                    onAction = onRetry,
                )
                is LessonOpeningUi.Broken -> NotOpened(
                    message = stringResource(R.string.lessons_open_broken_message),
                    action = stringResource(R.string.lessons_open_start_over),
                    actionTag = LessonsTestTags.OPEN_START_OVER,
                    onCancel = onCancel,
                    onAction = onStartOver,
                )
            }
        }
    }
}

@Composable
private fun Opening(lessonTitle: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            DialogTitle(stringResource(R.string.lessons_opening_title))
            DialogText(lessonTitle)
        }
        CircularProgressIndicator(
            modifier = Modifier.size(SpinnerSize).testTag(LessonsTestTags.OPEN_SPINNER),
            color = MaterialTheme.colorScheme.primary,
            strokeWidth = SpinnerStroke,
        )
    }
}

/** "Couldn't open the lesson": why, "Cancel", and the button [action] with the way on. */
@Composable
private fun NotOpened(
    message: String,
    action: String,
    actionTag: String,
    onCancel: () -> Unit,
    onAction: () -> Unit,
) {
    DialogTitle(stringResource(R.string.lessons_open_failed_title))
    DialogText(message)
    // Wraps when the font is too large for one row.
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        // Explicit colors: a text button on the card would otherwise pick its own (CLAUDE.md, step 10).
        TextButton(
            onClick = onCancel,
            shape = RoundedCornerShape(ButtonCorner),
            contentPadding = ButtonPadding,
            colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.heightIn(min = ButtonMinHeight).testTag(LessonsTestTags.OPEN_CANCEL),
        ) {
            Text(stringResource(R.string.lessons_open_cancel), style = MaterialTheme.typography.labelLarge)
        }
        PrimaryButton(
            text = action,
            onClick = onAction,
            modifier = Modifier.testTag(actionTag),
        )
    }
}

@Composable
private fun DialogTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurface)
}

@Composable
private fun DialogText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
