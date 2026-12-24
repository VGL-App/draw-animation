package com.vgl.draw.animation.feature.editor

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** The part of the drawing screen a step of the tour points at; [corner] is the corner of that part. */
enum class TourTarget(val corner: Dp) {
    TOOLBAR(14.dp),
    OPTIONS(14.dp),
    LAYERS(8.dp),
    FRAMES(8.dp),
    ONION(8.dp),
    PLAY(24.dp),
    FPS(8.dp),
    MORE(8.dp),
    EXPORT(14.dp),
}

/** The nine steps of the tour of the drawing screen, in order (spec editor, KB-17; plan T-038). */
enum class TourStep(val target: TourTarget, @StringRes val title: Int, @StringRes val body: Int) {
    DRAW(TourTarget.TOOLBAR, R.string.editor_tour_draw_title, R.string.editor_tour_draw_body),
    COLOR(TourTarget.OPTIONS, R.string.editor_tour_color_title, R.string.editor_tour_color_body),
    LAYERS(TourTarget.LAYERS, R.string.editor_tour_layers_title, R.string.editor_tour_layers_body),
    FRAMES(TourTarget.FRAMES, R.string.editor_tour_frames_title, R.string.editor_tour_frames_body),
    ONION(TourTarget.ONION, R.string.editor_tour_onion_title, R.string.editor_tour_onion_body),
    PLAY(TourTarget.PLAY, R.string.editor_tour_play_title, R.string.editor_tour_play_body),
    SPEED(TourTarget.FPS, R.string.editor_tour_speed_title, R.string.editor_tour_speed_body),
    MORE(TourTarget.MORE, R.string.editor_tour_more_title, R.string.editor_tour_more_body),
    EXPORT(TourTarget.EXPORT, R.string.editor_tour_export_title, R.string.editor_tour_export_body),
    ;

    /** The step after this one, null after the last. */
    val next: TourStep? get() = entries.getOrNull(ordinal + 1)
}

/** The part of the screen the tour points at now, and where it is in the root once laid out. */
internal class TourFocus(val target: TourTarget) {
    var bounds by mutableStateOf<Rect?>(null)

    /** True once it was given the time to show: without [visible] by then, it is not on this screen. */
    var waited by mutableStateOf(false)

    /** Where it shows; null before it is laid out, while it is still scrolled out of view, and when it is not there. */
    val visible: Rect? get() = bounds?.takeIf { it.width > 0 && it.height > 0 }
}

/** The step that shows and where. Kept while the place of the next one is not known yet: the card then goes there once. */
private class TourShown {
    var step: TourStep? = null
    var focus: TourFocus? = null
}

/** Null while no tour shows: [tourTarget] then changes nothing. */
internal val LocalTourFocus = compositionLocalOf<TourFocus?> { null }

/** Marks what a step of the tour points at. While its step shows, it scrolls into view and tells where it is. */
@Composable
internal fun Modifier.tourTarget(target: TourTarget): Modifier {
    val focus = LocalTourFocus.current
    if (focus?.target != target) return this
    val requester = remember(focus) { BringIntoViewRequester() }
    LaunchedEffect(focus) { requester.bringIntoView() }
    return this.bringIntoViewRequester(requester).onGloballyPositioned { focus.bounds = it.boundsInRoot() }
}

/**
 * Where the card goes, in the area of [area] under the top bar: beside [target] when it fits there, over it when not,
 * beside it and moved up when it fits neither way; at the top when the target is above the area (the top bar); in the
 * middle without a target. Always [margin] inside the area. [gap] is kept from the target, [drop] is how far below the
 * top of the target a card beside it starts.
 */
internal fun coachMarkPlace(
    target: Rect?,
    area: IntSize,
    card: IntSize,
    gap: Float,
    drop: Float,
    margin: Float,
): IntOffset {
    val centered = Offset((area.width - card.width) / 2f, (area.height - card.height) / 2f)
    val place = if (target == null) {
        centered
    } else {
        val besideX = when {
            target.right + gap + card.width + margin <= area.width -> target.right + gap
            target.left - gap - card.width - margin >= 0 -> target.left - gap - card.width
            else -> null
        }
        val besideFits = target.top + drop + card.height + margin <= area.height
        val over = Offset(target.center.x - card.width / 2f, target.top - gap - card.height)
        when {
            target.bottom <= 0 -> Offset(over.x, margin)
            besideX != null && besideFits -> Offset(besideX, target.top + drop)
            over.y >= margin -> over
            // Neither fits whole (a phone on its side): beside, moved up into the area, still off the target.
            besideX != null -> Offset(besideX, target.top + drop)
            else -> over
        }
    }
    return IntOffset(
        place.x.coerceIn(margin, maxOf(margin, area.width - card.width - margin)).roundToInt(),
        place.y.coerceIn(margin, maxOf(margin, area.height - card.height - margin)).roundToInt(),
    )
}

/**
 * The tour over the area under the top bar (design/context/EditorScreen_tour_light.md): dark but for what the step
 * points at, which has a ring, and the card of the step. It takes every touch of the area; the top bar still works.
 * The ring of "Export" lies in the top bar, outside this area: nothing clips it.
 *
 * What a step points at tells its place only after it is laid out, a frame later. Until then the step before still shows
 * (nothing but the dark on the first), so the card does not jump over the middle.
 */
@Composable
internal fun EditorTour(
    step: TourStep,
    focus: TourFocus,
    onNext: () -> Unit,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    var origin by remember { mutableStateOf(Offset.Zero) }
    LaunchedEffect(focus) {
        repeat(PLACE_FRAMES) { withFrameNanos {} }
        // Laid out but not in view: it is being scrolled there.
        if (focus.bounds != null) delay(SCROLL_WAIT_MS)
        focus.waited = true
    }
    val shown = remember { TourShown() }
    if (focus.visible != null || focus.waited) {
        shown.step = step
        shown.focus = focus
    }
    val shownStep = shown.step
    val corner = shown.focus?.target?.corner ?: 0.dp
    val target = shown.focus?.visible?.translate(-origin)
    Layout(
        content = { if (shownStep != null) CoachMark(shownStep, onNext, onSkip) },
        modifier = modifier
            .testTag(EditorTestTags.TOUR)
            // Screen readers read the card first; what it covers does nothing meanwhile ([EditorScreen]).
            .semantics {
                isTraversalGroup = true
                traversalIndex = -1f
            }
            .onGloballyPositioned { origin = it.positionInRoot() }
            .pointerInput(Unit) { detectTapGestures {} }
            .drawBehind {
                val scrim = colors.scrim.copy(alpha = SCRIM_ALPHA)
                if (target == null) {
                    drawRect(scrim)
                    return@drawBehind
                }
                val hole = Path().apply {
                    addRoundRect(RoundRect(target, CornerRadius(corner.toPx())))
                }
                clipPath(hole, ClipOp.Difference) { drawRect(scrim) }
                val width = RingWidth.toPx()
                val ring = target.inflate(RingSpace.toPx() - width / 2)
                drawRoundRect(
                    color = colors.primary,
                    topLeft = ring.topLeft,
                    size = Size(ring.width, ring.height),
                    cornerRadius = CornerRadius((corner + RingSpace).toPx() - width / 2),
                    style = Stroke(width),
                )
            },
    ) { measurables, constraints ->
        val margin = Spacing.sm.toPx()
        val room = (margin * 2).roundToInt()
        val card = measurables.singleOrNull()?.measure(
            Constraints(
                maxWidth = minOf(CardWidth.roundToPx(), (constraints.maxWidth - room).coerceAtLeast(0)),
                maxHeight = (constraints.maxHeight - room).coerceAtLeast(0),
            ),
        )
        layout(constraints.maxWidth, constraints.maxHeight) {
            if (card == null) return@layout
            val place = coachMarkPlace(
                target = target,
                area = IntSize(constraints.maxWidth, constraints.maxHeight),
                card = IntSize(card.width, card.height),
                gap = CardGap.toPx(),
                drop = CardDrop.toPx(),
                margin = margin,
            )
            card.place(place)
        }
    }
}

/** The card: "1 / 9", title, text, "Skip tour" and "Next". The text scrolls when the card is too low for it. */
@Composable
private fun CoachMark(step: TourStep, onNext: () -> Unit, onSkip: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(EditorTestTags.TOUR_CARD)
            .clip(RoundedCornerShape(CardCorner))
            .background(colors.inverseSurface)
            .padding(start = Spacing.md, top = CardTop, end = CardEnd, bottom = Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        ) {
            Text(
                text = stringResource(R.string.editor_frame_counter, step.ordinal + 1, TourStep.entries.size),
                modifier = Modifier.testTag(EditorTestTags.TOUR_COUNT),
                color = colors.inverseOnSurface.copy(alpha = COUNT_ALPHA),
                style = type.labelSmall,
            )
            Text(
                text = stringResource(step.title),
                modifier = Modifier.semantics { heading() },
                color = colors.inverseOnSurface,
                style = type.titleMedium,
            )
            Text(text = stringResource(step.body), color = colors.inverseOnSurface, style = type.bodyMedium)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .height(TouchTarget)
                    .testTag(EditorTestTags.TOUR_SKIP)
                    .clickable(role = Role.Button, onClick = onSkip)
                    .padding(start = Spacing.xs, end = SkipEnd),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.editor_tour_skip),
                    color = colors.inverseOnSurface.copy(alpha = SKIP_ALPHA),
                    style = type.labelLarge,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .height(TouchTarget)
                    .widthIn(min = TouchTarget)
                    .testTag(EditorTestTags.TOUR_NEXT)
                    .clickable(role = Role.Button, onClick = onNext),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .height(NextHeight)
                        .clip(RoundedCornerShape(CardCorner))
                        .background(colors.primary)
                        .padding(horizontal = Spacing.md),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(
                            if (step.next == null) R.string.editor_tour_done else R.string.editor_tour_next,
                        ),
                        color = colors.onPrimary,
                        style = type.labelLarge,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

// Numbers of design/context/EditorScreen_tour_*.md that have no Spacing token: the card 260 dp wide beside the
// toolbar, 12 dp from it and 10 dp below its top; the ring 2 dp wide, its outer edge 4 dp outside the toolbar.
private const val SCRIM_ALPHA = 0.55f
private const val COUNT_ALPHA = 0.7f
private const val SKIP_ALPHA = 0.8f

// How long the place of a step is waited for before its card goes to the middle.
private const val PLACE_FRAMES = 2
private const val SCROLL_WAIT_MS = 500L
private val RingWidth = 2.dp
private val RingSpace = 4.dp
private val CardWidth = 260.dp
private val CardGap = 12.dp
private val CardDrop = 10.dp
private val CardCorner = 14.dp
private val CardTop = 14.dp
private val CardEnd = 12.dp
private val SkipEnd = 12.dp
private val NextHeight = 40.dp
