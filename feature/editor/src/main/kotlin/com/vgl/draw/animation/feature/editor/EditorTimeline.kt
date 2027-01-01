package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.FrameId
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

// Numbers of design/context/EditorScreen_drawing-no-ad_*.md that have no Spacing token.
internal val ControlsHeight = 52.dp
private val FramesHeight = 64.dp
private val FramesSidePadding = 12.dp
internal val FrameGap = 6.dp
private val AddFrameWidth = 36.dp
private val AddFrameIconSize = 22.dp
private val CurrentFrameBorder = 2.dp
private val ChipHorizontalPadding = 12.dp
private val ChipVerticalPadding = 6.dp
private val ChipGap = 6.dp
private val ChipIconSize = 18.dp
private val DashLength = 4.dp
private val DashedBorderWidth = 1.dp

/** Height of the timeline as one row, and the width its row of buttons takes there (a phone on its side). */
private val OneRowHeight = 72.dp
private val OneRowControlsWidth = 343.dp

/** How many thumbnails show before the current frame when the strip opens, as on the design. */
private const val FRAMES_BEFORE_CURRENT = 3

/**
 * The timeline: the row of buttons (onion chip and frame counter, play, frame rate chip, "Paste frames" once frames
 * were copied, and duplicate) over the row of frames. With [oneRow] both share one row, frames first. While frames
 * are selected ([EditorUiState.Ready.frameSelection]) the bar of the selection takes the place of the row of buttons
 * (plan T-030). Choosing a frame, the onion chip ([onOnionClick]) and [actions] work in this version. While the
 * animation plays ([EditorUiState.Ready.playback]) the "Loop" chip takes the place of the onion chip, play becomes
 * stop, and the counter and the strip follow the frame playing (plan T-035). [thumbnails] gives the drawings of the
 * frames (plan T-059).
 */
@Composable
internal fun EditorTimeline(
    state: EditorUiState.Ready,
    oneRow: Boolean,
    onFrameClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onOnionClick: () -> Unit = {},
    actions: EditorTimelineActions = EditorTimelineActions(),
    thumbnails: TimelineThumbnails = TimelineThumbnails(),
) {
    val background = modifier
        .fillMaxWidth()
        .background(MaterialTheme.colorScheme.surfaceContainer)
        .testTag(EditorTestTags.TIMELINE)
    val controls: @Composable (Modifier) -> Unit = { controlsModifier ->
        if (state.frameSelection != null) {
            TimelineSelectionBar(state, actions, controlsModifier)
        } else {
            TimelineControls(state, onOnionClick, actions, controlsModifier)
        }
    }
    if (oneRow) {
        Row(background.height(OneRowHeight), verticalAlignment = Alignment.CenterVertically) {
            TimelineFrames(
                state,
                onFrameClick,
                actions,
                thumbnails,
                Modifier.weight(1f).tourTarget(TourTarget.FRAMES),
            )
            controls(Modifier.width(OneRowControlsWidth))
        }
    } else {
        Column(
            modifier = background.padding(top = Spacing.xs, bottom = Spacing.md),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            controls(Modifier.fillMaxWidth())
            TimelineFrames(
                state,
                onFrameClick,
                actions,
                thumbnails,
                Modifier.fillMaxWidth().tourTarget(TourTarget.FRAMES),
            )
        }
    }
}

/**
 * Three groups spread over the width. The row scrolls sideways when the groups do not fit (a large font, a 320 dp
 * window), so every button stays reachable.
 */
@Composable
private fun TimelineControls(
    state: EditorUiState.Ready,
    onOnionClick: () -> Unit,
    actions: EditorTimelineActions,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val project = state.project
    BoxWithConstraints(modifier.height(ControlsHeight)) {
        Row(
            modifier = Modifier
                .fillMaxHeight()
                .horizontalScroll(rememberScrollState())
                .widthIn(min = maxWidth)
                .padding(horizontal = Spacing.sm),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val playback = state.playback
                if (playback != null) {
                    // "Loop" off looks like a plain chip, as the onion chip off (plan T-035).
                    Chip(
                        tag = EditorTestTags.LOOP,
                        text = stringResource(R.string.editor_loop),
                        icon = R.drawable.ic_editor_repeat,
                        container = if (playback.loop) colors.primaryContainer else colors.surfaceContainerHigh,
                        content = if (playback.loop) colors.onPrimaryContainer else colors.onSurface,
                        onClick = actions.onLoopToggle,
                        toggled = playback.loop,
                    )
                } else {
                    val onion = project.onionSkin
                    // An onion skin that is off looks like a plain chip (plan T-018, question 5).
                    Chip(
                        tag = EditorTestTags.ONION,
                        text = stringResource(R.string.editor_onion_chip, onion.framesBefore, onion.framesAfter),
                        icon = R.drawable.ic_editor_animation,
                        container = if (onion.enabled) colors.primaryContainer else colors.surfaceContainerHigh,
                        content = if (onion.enabled) colors.onPrimaryContainer else colors.onSurface,
                        // Opens the "Onion skin" sheet (plan T-029).
                        onClick = onOnionClick,
                        modifier = Modifier.tourTarget(TourTarget.ONION),
                    )
                }
                Text(
                    text = stringResource(
                        R.string.editor_frame_counter,
                        state.shownFrameIndex + 1,
                        project.frames.size,
                    ),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                )
            }
            Box(
                modifier = Modifier
                    .tourTarget(TourTarget.PLAY)
                    .size(TouchTarget)
                    .testTag(EditorTestTags.PLAY)
                    .clip(CircleShape)
                    .background(colors.primary)
                    .clickable(role = Role.Button, onClick = actions.onPlay),
                contentAlignment = Alignment.Center,
            ) {
                val playing = state.playback != null
                Icon(
                    painter = painterResource(
                        if (playing) R.drawable.ic_editor_pause else R.drawable.ic_editor_play_arrow,
                    ),
                    contentDescription = stringResource(
                        if (playing) R.string.editor_stop_playing else R.string.editor_play,
                    ),
                    tint = colors.onPrimary,
                )
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Chip(
                    tag = EditorTestTags.FPS,
                    text = stringResource(R.string.editor_fps_chip, project.frameRate.fps),
                    icon = null,
                    container = colors.surfaceContainerHigh,
                    content = colors.onSurface,
                    // Opens the "Frame rate" sheet (plan T-031).
                    onClick = actions.onFpsClick,
                    modifier = Modifier.tourTarget(TourTarget.FPS),
                )
                if (state.copiedFrames > 0) {
                    IconButton(
                        onClick = actions.onFramesPaste,
                        modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.PASTE_FRAMES),
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_editor_content_paste),
                            stringResource(R.string.editor_paste_frames),
                        )
                    }
                }
                IconButton(
                    onClick = actions.onDuplicateFrame,
                    modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.DUPLICATE),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_editor_library_add),
                        stringResource(R.string.editor_duplicate_frame),
                    )
                }
            }
        }
    }
}

/**
 * A chip of the design inside a touch target 48 dp high; with [toggled], a switch that is on or off for screen readers
 * ("Loop", plan T-035).
 */
@Composable
private fun Chip(
    tag: String,
    text: String,
    icon: Int?,
    container: Color,
    content: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    toggled: Boolean? = null,
) {
    Box(
        modifier = modifier
            .height(TouchTarget)
            .widthIn(min = TouchTarget)
            .testTag(tag)
            .then(
                if (toggled == null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier.toggleable(value = toggled, role = Role.Switch, onValueChange = { onClick() })
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            modifier = Modifier
                .clip(RoundedCornerShape(Spacing.sm))
                .background(container)
                .padding(horizontal = ChipHorizontalPadding, vertical = ChipVerticalPadding),
            horizontalArrangement = Arrangement.spacedBy(ChipGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Icon(
                    painterResource(icon),
                    contentDescription = null,
                    modifier = Modifier.size(ChipIconSize),
                    tint = content,
                )
            }
            Text(text = text, color = content, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/**
 * The strip of thumbnails, exactly a whole number of them wide, then the add button, which therefore always shows.
 * A thumbnail shows the drawing of its frame over the paper, under the border and the check, once [thumbnails] has it
 * (plan T-059); the strip reports the frames it shows, so only those are drawn. A long press, then a drag, selects
 * frames ([frameRangeGesture]); while frames are selected a tap checks or unchecks one, and the selected ones
 * have the border and the check of the design. A screen reader selects through the long click action of a thumbnail,
 * then checks and unchecks with a click. Once the frames change, the strip scrolls to the current frame when it
 * is not shown.
 */
@Composable
private fun TimelineFrames(
    state: EditorUiState.Ready,
    onFrameClick: (Int) -> Unit,
    actions: EditorTimelineActions,
    thumbnails: TimelineThumbnails,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val project = state.project
    val ratio = project.aspectRatio.ratio
    val thumbWidth = min(FramesHeight, FramesHeight * ratio)
    val thumbHeight = thumbWidth / ratio
    val thumbShape = RoundedCornerShape(Spacing.sm)
    val paper = project.backgroundColor()
    BoxWithConstraints(modifier.height(FramesHeight)) {
        val stripSpace = maxWidth - FramesSidePadding * 2 - AddFrameWidth - FrameGap
        val shown = max(1, ((stripSpace + FrameGap) / (thumbWidth + FrameGap)).toInt())
        // Not rememberLazyListState: it would keep the old position after a rotation, and the current frame could
        // then sit outside the strip.
        // The frame playing while the animation plays, the open one otherwise (plan T-035).
        val current = state.shownFrameIndex
        val listState = remember(shown) {
            LazyListState(max(0, current - minOf(FRAMES_BEFORE_CURRENT, shown - 1)))
        }
        // Not on the first composition, which has no layout yet: the strip opens where listState puts it. Only for a
        // current frame wholly out of the strip: a tap on one half shown does not make the strip jump.
        LaunchedEffect(listState, current, project.frames.size) {
            val visible = listState.layoutInfo.visibleItemsInfo
            if (visible.isEmpty()) return@LaunchedEffect
            if (visible.any { it.index == current }) return@LaunchedEffect
            // Before the strip: it becomes the first one shown; after it: the last one.
            val before = current < visible.first().index
            listState.scrollToItem(max(0, if (before) current else current - shown + 1))
        }
        // By the key of each thumbnail, its frame: its index may already be another frame's once the frames change. A strip
        // not laid out yet shows nothing, which is no report.
        val onShown by rememberUpdatedState(thumbnails.onShown)
        LaunchedEffect(listState) {
            snapshotFlow { listState.layoutInfo.visibleItemsInfo.map { FrameId(it.key as String) } }
                .filter { it.isNotEmpty() }
                .distinctUntilChanged()
                .collect { onShown(it) }
        }
        val selection = state.frameSelection
        val selectFrames = stringResource(R.string.editor_select_frames)
        Row(
            modifier = Modifier.fillMaxHeight().padding(horizontal = FramesSidePadding),
            horizontalArrangement = Arrangement.spacedBy(FrameGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier
                    .width(thumbWidth * shown + FrameGap * (shown - 1))
                    .fillMaxHeight()
                    .testTag(EditorTestTags.FRAMES)
                    .frameRangeGesture(listState, actions.onFrameLongPress, actions.onFrameRangeSelect),
                state = listState,
                horizontalArrangement = Arrangement.spacedBy(FrameGap),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                items(count = project.frames.size, key = { project.frames[it].id.value }) { index ->
                    val isCurrent = index == current
                    val frameId = project.frames[index].id
                    val checked = selection != null && frameId in selection.ids
                    val description = stringResource(R.string.editor_frame, index + 1)
                    Box(
                        Modifier
                            .size(thumbWidth, thumbHeight)
                            .testTag(EditorTestTags.frame(index))
                            .clip(thumbShape)
                            .background(paper)
                            .drawBehind { thumbnails.of(frameId)?.let { drawThumbnail(it) } }
                            .then(
                                when {
                                    checked -> Modifier.border(CurrentFrameBorder, colors.secondary, thumbShape)
                                    isCurrent -> Modifier.border(CurrentFrameBorder, colors.primary, thumbShape)
                                    else -> Modifier
                                },
                            )
                            .selectable(
                                selected = if (selection != null) checked else isCurrent,
                                // A selected tab takes no click from a screen reader, so it could not be unchecked.
                                role = if (selection != null) Role.Checkbox else Role.Tab,
                                onClick = {
                                    if (selection != null) actions.onFrameToggle(index) else onFrameClick(index)
                                },
                            )
                            .semantics {
                                contentDescription = description
                                // For screen readers only: the finger's long press is frameRangeGesture's.
                                if (selection == null) {
                                    onLongClick(label = selectFrames) {
                                        actions.onFrameLongPress(index)
                                        true
                                    }
                                }
                            },
                    ) {
                        if (checked) FrameCheck(index, Modifier.align(Alignment.TopEnd))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(AddFrameWidth, FramesHeight)
                    .testTag(EditorTestTags.ADD_FRAME)
                    .clip(thumbShape)
                    .dashedBorder(colors.outline, Spacing.sm)
                    .clickable(role = Role.Button, onClick = actions.onAddFrame),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_editor_add),
                    contentDescription = stringResource(R.string.editor_add_frame),
                    modifier = Modifier.size(AddFrameIconSize),
                    tint = colors.onSurfaceVariant,
                )
            }
        }
    }
}

/** The image of a frame over the whole thumbnail: both have the shape of the canvas. */
private fun DrawScope.drawThumbnail(image: Bitmap) {
    drawImage(image.asImageBitmap(), dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()))
}

/** A dashed outline with rounded corners, drawn inside the bounds. */
private fun Modifier.dashedBorder(color: Color, corner: Dp): Modifier = drawBehind {
    val width = DashedBorderWidth.toPx()
    val dash = DashLength.toPx()
    drawRoundRect(
        color = color,
        topLeft = Offset(width / 2, width / 2),
        size = Size(size.width - width, size.height - width),
        cornerRadius = CornerRadius(corner.toPx() - width / 2),
        style = Stroke(width = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))),
    )
}
