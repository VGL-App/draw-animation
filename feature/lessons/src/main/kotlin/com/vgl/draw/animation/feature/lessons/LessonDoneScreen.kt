package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.InContentAds
import com.vgl.draw.animation.core.ads.NativeAdSlot
import com.vgl.draw.animation.core.ads.rememberShowFullScreenAd
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.ProjectId

// Numbers of design/context/LessonDoneScreen_*.md that have no Spacing token.
private val MaxContentWidth = 411.dp
private val TopBarMinHeight = 56.dp
private val TouchTarget = 48.dp
private val PreviewHeight = 178.dp
private val PreviewCorner = 8.dp
private val CelebrationSize = 32.dp
private val ContentGap = 12.dp

// As PrimaryButton, which it stands under.
private val ButtonCorner = 16.dp
private val ButtonMinHeight = 52.dp
private val ButtonIconSize = 18.dp

/** On a shared row the longer label, "Export my animation", gets more room inside a button of the same width. */
private val SharedRowButtonPadding = PaddingValues(horizontal = Spacing.sm)

/** A window lower than this is a phone on its side: the two buttons share a row, close to the bottom. */
private val LowWindowMaxHeight = 480.dp

/** The space between the ad and anything of the app to tap (spec lessons, KB-9). */
private val AdGap = Spacing.lg

/** The ad under the result, the only one inside the screen (spec lessons, section 5). */
internal val LESSON_DONE_AD = AdPlacement.LESSON_DONE_NATIVE

/** The ad of "Next lesson". */
internal val LESSON_NEXT_AD = AdPlacement.LESSON_NEXT_INTER

/** One fixed list: a new one would count as a new screen. */
internal val LessonDoneInContentAds: List<AdPlacement> = listOf(LESSON_DONE_AD)

/**
 * Stateful entry point used by navigation (spec lessons, KB-5 to KB-7). [onClose] leaves the screen; the system Back
 * is left to the navigation host. [onOpenLesson] opens the drawing screen on the project of the next lesson and
 * returns false when it did not; [onExport] opens the Export screen on the project just made; [onComingSoon] says
 * that the drawing screen is off. [nextAd] shows `lesson_next_inter` before the next lesson opens
 * ([rememberLessonOpenGate]) and [doneNative] draws `lesson_done_native`; tests pass fakes.
 *
 * The screen stays under the Export screen, so its buttons do one thing at a time: none works while the screen is on
 * its way out, and nothing is exported while the next lesson opens, which would otherwise show once the user is back.
 */
@Composable
fun LessonDoneRoute(
    onClose: () -> Unit,
    onOpenLesson: (ProjectId) -> Boolean,
    onExport: (ProjectId) -> Unit,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LessonDoneViewModel = hiltViewModel(),
    nextAd: @Composable (onFinished: () -> Unit) -> () -> Unit = { rememberShowFullScreenAd(LESSON_NEXT_AD, it) },
    doneNative: @Composable (Modifier) -> Unit = { NativeAdSlot(LESSON_DONE_AD, it, keepSpaceWhenEmpty = true) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    // Not lifecycle-aware, as in LessonsRoute: the dialog would stay over the drawing screen until this one faded out.
    val opening by viewModel.opening.collectAsState()
    val currentOnComingSoon by rememberUpdatedState(onComingSoon)
    val gate = rememberLessonOpenGate(
        ready = viewModel.ready,
        onOpenLesson = onOpenLesson,
        onOpened = viewModel::onLessonOpened,
        onNotOpened = viewModel::onLessonNotOpened,
        startAd = nextAd,
    )
    LaunchedEffect(viewModel) {
        viewModel.comingSoon.collect { currentOnComingSoon() }
    }
    LessonDoneScreen(
        uiState = uiState,
        onClose = { if (!gate.leaving) onClose() },
        onNext = { if (!gate.leaving) viewModel.onNext() },
        onExport = {
            val openingNext = viewModel.opening.value != null || viewModel.ready.value != null
            if (!gate.leaving && !openingNext) viewModel.projectId?.let(onExport)
        },
        onSaveRetry = { if (!gate.leaving) viewModel.onSaveRetry() },
        modifier = modifier,
        opening = opening,
        onOpenCancel = viewModel::onOpenCancel,
        onOpenRetry = viewModel::onOpenRetry,
        onOpenStartOver = viewModel::onOpenStartOver,
        doneNative = doneNative,
    )
}

/**
 * The "Lesson complete" screen without state: top bar, the result in a scrolling column that ends with the ad, and
 * the buttons pinned at the bottom, so an ad that comes or goes never moves them. One column at most as wide as the
 * design, centred, laid out from the space it is given. The message that the progress was not saved has a row of its
 * own between the two, so it covers neither the ad nor the buttons. [opening] is the dialog of the next lesson.
 *
 * The root is a [Surface]: it gives the texts and the close icon their color in the dark theme.
 */
@Composable
fun LessonDoneScreen(
    uiState: LessonDoneUiState,
    onClose: () -> Unit,
    onNext: () -> Unit,
    onExport: () -> Unit,
    onSaveRetry: () -> Unit,
    modifier: Modifier = Modifier,
    opening: LessonOpeningUi? = null,
    onOpenCancel: () -> Unit = {},
    onOpenRetry: () -> Unit = {},
    onOpenStartOver: () -> Unit = {},
    doneNative: @Composable (Modifier) -> Unit = { NativeAdSlot(LESSON_DONE_AD, it, keepSpaceWhenEmpty = true) },
) {
    if (opening != null) LessonOpenDialog(opening, onOpenCancel, onOpenRetry, onOpenStartOver)
    InContentAds(LessonDoneInContentAds) {
        Surface(
            modifier = modifier.fillMaxSize().testTag(LessonDoneTestTags.SCREEN),
            color = MaterialTheme.colorScheme.background,
        ) {
            BoxWithConstraints(contentAlignment = Alignment.TopCenter) {
                val low = maxHeight < LowWindowMaxHeight
                Column(Modifier.widthIn(max = MaxContentWidth).fillMaxHeight()) {
                    val state = uiState as? LessonDoneUiState.Ready
                    DoneTopBar(title = state?.let { doneTitle(it) }, onClose = onClose)
                    if (state != null) {
                        DoneContent(state, doneNative, Modifier.weight(1f))
                        if (state.notSaved) NotSavedMessage(onSaveRetry)
                        DoneButtons(state, low, onNext, onExport)
                    }
                }
            }
        }
    }
}

/** "Lesson 1 · Bouncing ball"; without a number, the name as it is. */
@Composable
private fun doneTitle(state: LessonDoneUiState.Ready): String? = when {
    state.name == null -> null
    state.number == null -> state.name
    else -> stringResource(R.string.lessons_project_name, state.number, state.name)
}

/** At least [TopBarMinHeight] high, so the title is not cut at a large text size. */
@Composable
private fun DoneTopBar(title: String?, onClose: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TopBarMinHeight)
            .padding(start = Spacing.xs, end = Spacing.md),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.size(TouchTarget).testTag(LessonDoneTestTags.CLOSE)) {
            Icon(Icons.Rounded.Close, stringResource(R.string.lessons_done_close))
        }
        if (title != null) {
            Text(
                text = title,
                modifier = Modifier.testTag(LessonDoneTestTags.TITLE),
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DoneContent(
    state: LessonDoneUiState.Ready,
    doneNative: @Composable (Modifier) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val held = remember { HeldHeight() }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(LessonDoneTestTags.CONTENT)
            .verticalScroll(rememberScrollState())
            .padding(start = Spacing.md, top = Spacing.sm, end = Spacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(ContentGap),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            state.animation?.let { Preview(it) }
            Icon(
                painter = painterResource(R.drawable.ic_lessons_celebration),
                contentDescription = null,
                modifier = Modifier.size(CelebrationSize),
                tint = colors.primary,
            )
            Text(
                text = stringResource(R.string.lessons_done_title),
                modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center,
            )
            state.animation?.let {
                Text(
                    text = summary(it, state),
                    modifier = Modifier.testTag(LessonDoneTestTags.SUMMARY),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Box(Modifier.fillMaxWidth().testTag(LessonDoneTestTags.AD).heldSpace(held, ContentGap)) {
            doneNative(Modifier.fillMaxWidth())
        }
    }
}

/** The first frame, [PreviewHeight] high, or lower when its shape is too wide for the screen. */
@Composable
private fun Preview(animation: AnimationUi) {
    Box(
        modifier = Modifier
            .heightIn(max = PreviewHeight)
            .aspectRatio(animation.aspectRatio)
            .testTag(LessonDoneTestTags.PREVIEW)
            .clip(RoundedCornerShape(PreviewCorner))
            .background(animation.background),
    ) {
        if (animation.preview != null) {
            Image(
                bitmap = animation.preview,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}

/** "12 frames · 1.0 s", then the next lesson, or that every lesson is done after the last one. */
@Composable
private fun summary(animation: AnimationUi, state: LessonDoneUiState.Ready): String {
    val frames = animation.frameCount
    val seconds = animation.seconds
    return when {
        state.next != null ->
            pluralStringResource(R.plurals.lessons_done_summary_next, frames, frames, seconds, state.next)
        state.allDone -> pluralStringResource(R.plurals.lessons_done_summary_finished, frames, frames, seconds)
        else -> pluralStringResource(R.plurals.lessons_done_summary, frames, frames, seconds)
    }
}

/** Stays until the progress is saved, [AdGap] under the scrolling part: its button is never close to the ad. */
@Composable
private fun NotSavedMessage(onRetry: () -> Unit) {
    Snackbar(
        modifier = Modifier
            .padding(start = Spacing.md, top = AdGap, end = Spacing.md)
            .testTag(LessonDoneTestTags.NOT_SAVED)
            .semantics { liveRegion = LiveRegionMode.Polite },
        action = {
            // Explicit colors: a text button would otherwise take the primary color (CLAUDE.md, step 10).
            TextButton(
                onClick = onRetry,
                modifier = Modifier.testTag(LessonDoneTestTags.SAVE_RETRY),
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary),
            ) {
                Text(stringResource(R.string.lessons_retry), style = MaterialTheme.typography.labelLarge)
            }
        },
    ) {
        Text(stringResource(R.string.lessons_done_not_saved), style = MaterialTheme.typography.bodyMedium)
    }
}

/** The buttons pinned at the bottom, [AdGap] under what is above them; nothing at all without a button. */
@Composable
private fun DoneButtons(state: LessonDoneUiState.Ready, low: Boolean, onNext: () -> Unit, onExport: () -> Unit) {
    val hasNext = state.next != null
    if (!hasNext && !state.canExport) return
    val area = Modifier.fillMaxWidth().padding(
        start = Spacing.md,
        top = AdGap,
        end = Spacing.md,
        bottom = if (low) Spacing.xs else Spacing.lg,
    )
    if (low && hasNext && state.canExport) {
        Row(area, Arrangement.spacedBy(Spacing.sm), Alignment.CenterVertically) {
            NextButton(onNext, Modifier.weight(1f))
            SecondaryExportButton(onExport, Modifier.weight(1f), SharedRowButtonPadding)
        }
    } else {
        Column(area, Arrangement.spacedBy(Spacing.sm)) {
            if (hasNext) NextButton(onNext, Modifier.fillMaxWidth())
            if (state.canExport && hasNext) SecondaryExportButton(onExport, Modifier.fillMaxWidth())
            if (state.canExport && !hasNext) {
                PrimaryButton(
                    text = stringResource(R.string.lessons_done_export),
                    onClick = onExport,
                    modifier = Modifier.fillMaxWidth().testTag(LessonDoneTestTags.EXPORT),
                    icon = painterResource(R.drawable.ic_lessons_ios_share),
                )
            }
        }
    }
}

@Composable
private fun NextButton(onClick: () -> Unit, modifier: Modifier) {
    PrimaryButton(
        text = stringResource(R.string.lessons_done_next),
        onClick = onClick,
        modifier = modifier.testTag(LessonDoneTestTags.NEXT),
        icon = rememberVectorPainter(Icons.AutoMirrored.Rounded.ArrowForward),
    )
}

/** "Export my animation" next to "Next lesson", which is the main button. */
@Composable
private fun SecondaryExportButton(
    onClick: () -> Unit,
    modifier: Modifier,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = ButtonMinHeight).testTag(LessonDoneTestTags.EXPORT),
        shape = RoundedCornerShape(ButtonCorner),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        contentPadding = contentPadding,
    ) {
        Icon(painterResource(R.drawable.ic_lessons_ios_share), null, Modifier.size(ButtonIconSize))
        Spacer(Modifier.width(Spacing.sm))
        Text(
            text = stringResource(R.string.lessons_done_export),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
        )
    }
}

/** The tallest height the ad ever had. Not a state: it changes only while the ad is measured. */
private class HeldHeight {
    var value = 0
}

/**
 * Keeps the tallest height the ad ever had, plus [gap] above it, so nothing jumps when an ad that showed goes away. An
 * ad that never had a height takes no space, and no gap. As the ad slots of `:feature:export`.
 */
private fun Modifier.heldSpace(held: HeldHeight, gap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    held.value = maxOf(held.value, placeable.height)
    val top = if (held.value > 0) gap.roundToPx() else 0
    layout(placeable.width, top + held.value) { placeable.place(0, top) }
}

/** Tags for UI tests and scenario files. */
object LessonDoneTestTags {
    const val SCREEN = "lesson_done_screen"
    const val CLOSE = "lesson_done_close"
    const val TITLE = "lesson_done_title"

    /** The scrolling part between the top bar and the pinned buttons. */
    const val CONTENT = "lesson_done_content"
    const val PREVIEW = "lesson_done_preview"
    const val SUMMARY = "lesson_done_summary"

    /** The place of `lesson_done_native`, with the space it keeps. */
    const val AD = "lesson_done_ad"
    const val NOT_SAVED = "lesson_done_not_saved"
    const val SAVE_RETRY = "lesson_done_save_retry"
    const val NEXT = "lesson_done_next"
    const val EXPORT = "lesson_done_export"
}
