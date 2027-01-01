package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.feature.editor.drawing.FrameSelectionLabel
import com.vgl.draw.animation.feature.editor.drawing.selectionLabel

// Numbers of design/context/EditorScreen_timeline-multiselect_*.md that have no Spacing token.
private val CheckSize = 16.dp
private val CheckIconSize = 12.dp
private val CheckInset = 3.dp

/** Narrower than this, the bar leaves the count to the line under the project name, so its buttons fit (360 dp). */
private val BarCountMinWidth = 400.dp

/** How near an edge of the strip the finger makes it scroll by itself, and how far it scrolls each frame. */
private val AutoScrollEdge = 24.dp
private val AutoScrollStep = 12.dp

/**
 * What the timeline reports besides choosing a frame (spec editor, KB-9): add, duplicate and paste of the row of
 * buttons, and the selection of many frames with its bar. Indexes from 0. [onFpsClick] (the frame rate chip) and
 * [onHoldClick] (the hold button of the bar) open their sheet (plan T-031). [onPlay] is the play button, which stops
 * the animation while it plays, and [onLoopToggle] the "Loop" chip shown then (plan T-035).
 */
data class EditorTimelineActions(
    val onPlay: () -> Unit = {},
    val onLoopToggle: () -> Unit = {},
    val onFpsClick: () -> Unit = {},
    val onHoldClick: () -> Unit = {},
    val onAddFrame: () -> Unit = {},
    val onDuplicateFrame: () -> Unit = {},
    val onFramesPaste: () -> Unit = {},
    val onFrameLongPress: (Int) -> Unit = {},
    val onFrameRangeSelect: (anchor: Int, index: Int) -> Unit = { _, _ -> },
    val onFrameToggle: (Int) -> Unit = {},
    val onFrameSelectionClose: () -> Unit = {},
    val onFramesCopy: () -> Unit = {},
    val onFramesDuplicate: () -> Unit = {},
    val onFramesDelete: () -> Unit = {},
)

/**
 * The drawings in the thumbnails of the timeline (plan T-059): [of] gives the image of a frame, null while there is none
 * (the thumbnail then shows the paper only); it is read while the thumbnail is drawn, so a new image draws the
 * thumbnails in view again and composes nothing. [onShown] gets the frames the strip shows, in its order, each time
 * they change. Apart from [EditorTimelineActions], which the tour replaces by one that does nothing: the drawings stay
 * under the tour.
 */
class TimelineThumbnails(val of: (FrameId) -> Bitmap? = { null }, val onShown: (List<FrameId>) -> Unit = {})

/** The line under the project name while frames are selected: "Frames 3 to 6 selected", or "4 frames selected". */
@Composable
internal fun frameSelectionTitle(state: EditorUiState.Ready): String? {
    val selection = state.frameSelection ?: return null
    val indexes = state.project.frames.withIndex().filter { it.value.id in selection.ids }.mapTo(HashSet()) { it.index }
    return when (val label = selectionLabel(indexes)) {
        is FrameSelectionLabel.Range -> stringResource(R.string.editor_frames_range_selected, label.first, label.last)
        is FrameSelectionLabel.Count ->
            pluralStringResource(R.plurals.editor_frames_selected, label.count, label.count)
    }
}

/**
 * The bar that takes the place of the row of buttons while frames are selected (design `timeline-multiselect`): close,
 * the count, then copy, duplicate, hold frame (opens the "Hold frame" sheet, plan T-031) and delete. Delete is
 * dimmed while every frame is selected: a project keeps one frame at least. The row scrolls sideways when it does not
 * fit (a large font).
 */
@Composable
internal fun TimelineSelectionBar(
    state: EditorUiState.Ready,
    actions: EditorTimelineActions,
    modifier: Modifier = Modifier,
) {
    val selection = state.frameSelection ?: return
    val count = selection.ids.size
    val every = state.project.frames.all { it.id in selection.ids }
    BoxWithConstraints(modifier.height(ControlsHeight).testTag(EditorTestTags.FRAME_SELECTION_BAR)) {
        val withCount = maxWidth >= BarCountMinWidth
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
                BarButton(
                    EditorTestTags.FRAMES_CLOSE,
                    R.drawable.ic_editor_close,
                    R.string.editor_frames_close,
                    actions.onFrameSelectionClose,
                )
                if (withCount) {
                    Text(
                        text = pluralStringResource(R.plurals.editor_frames_selected, count, count),
                        modifier = Modifier.testTag(EditorTestTags.FRAMES_COUNT),
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarButton(
                    EditorTestTags.FRAMES_COPY,
                    R.drawable.ic_editor_content_copy,
                    R.string.editor_frames_copy,
                    actions.onFramesCopy,
                )
                BarButton(
                    EditorTestTags.FRAMES_DUPLICATE,
                    R.drawable.ic_editor_library_add,
                    R.string.editor_frames_duplicate,
                    actions.onFramesDuplicate,
                )
                BarButton(
                    EditorTestTags.FRAMES_HOLD,
                    R.drawable.ic_editor_timer,
                    R.string.editor_frames_hold,
                    actions.onHoldClick,
                )
                BarButton(
                    EditorTestTags.FRAMES_DELETE,
                    R.drawable.ic_editor_delete,
                    R.string.editor_frames_delete,
                    actions.onFramesDelete,
                    enabled = !every,
                )
            }
        }
    }
}

@Composable
private fun BarButton(tag: String, icon: Int, description: Int, onClick: () -> Unit, enabled: Boolean = true) {
    IconButton(onClick = onClick, modifier = Modifier.size(TouchTarget).testTag(tag), enabled = enabled) {
        Icon(painterResource(icon), stringResource(description))
    }
}

/**
 * The check in the top right corner of a selected thumbnail: a round in `secondary` with a tick. Read by nobody: the
 * thumbnail says it is selected.
 */
@Composable
internal fun FrameCheck(index: Int, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(top = CheckInset, end = CheckInset)
            .size(CheckSize)
            .testTag(EditorTestTags.frameCheck(index))
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.secondary),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_editor_check),
            contentDescription = null,
            modifier = Modifier.size(CheckIconSize),
            tint = MaterialTheme.colorScheme.onSecondary,
        )
    }
}

/**
 * A long press on the strip of [listState], then a drag without lifting the finger (spec editor, KB-9): [onLongPress]
 * gets the frame under the finger once the press is long, [onRange] the frame the press began on and the one under
 * the finger each time that one changes. Held near an edge, the finger makes the strip scroll by itself, every frame.
 * A tap or a swipe before the press is long reaches the strip and the thumbnails as before: nothing of them is taken.
 * After the press is long, every event is taken first, so the strip does not follow the finger and no thumbnail gets a
 * tap. On the strip itself, not on a thumbnail: the one pressed may scroll out of the strip during the gesture.
 */
@Composable
internal fun Modifier.frameRangeGesture(
    listState: LazyListState,
    onLongPress: (Int) -> Unit,
    onRange: (anchor: Int, index: Int) -> Unit,
): Modifier {
    val currentLongPress by rememberUpdatedState(onLongPress)
    val currentRange by rememberUpdatedState(onRange)
    var fingerX by remember { mutableStateOf<Float?>(null) }
    var anchor by remember { mutableIntStateOf(-1) }
    var lastIndex by remember { mutableIntStateOf(-1) }
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val gap = with(density) { FrameGap.toPx() }
    val edge = with(density) { AutoScrollEdge.toPx() }
    val step = with(density) { AutoScrollStep.toPx() }

    /** The thumbnail under [x], in pixels of the strip: each one owns the gap after it; past the ends, the end one. */
    fun indexAt(x: Float): Int? {
        val items = listState.layoutInfo.visibleItemsInfo
        val first = items.firstOrNull() ?: return null
        if (x < first.offset) return first.index
        return items.firstOrNull { x >= it.offset && x < it.offset + it.size + gap }?.index ?: items.last().index
    }

    fun report(x: Float) {
        val index = indexAt(x) ?: return
        if (anchor < 0 || index == lastIndex) return
        lastIndex = index
        currentRange(anchor, index)
    }
    LaunchedEffect(fingerX != null) {
        while (fingerX != null) {
            withFrameNanos { }
            val x = fingerX ?: break
            val delta = when {
                x > widthPx - edge -> step
                x < edge -> -step
                else -> 0f
            }
            if (delta != 0f) {
                listState.scrollBy(delta)
                report(x)
            }
        }
    }
    return onSizeChanged { widthPx = it.width }.pointerInput(listState) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val slop = viewConfiguration.touchSlop
            // Null once the press is long: the finger stayed down and near where it went down until then.
            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: return@withTimeoutOrNull true
                    if (!change.pressed) return@withTimeoutOrNull true
                    if ((change.position - down.position).getDistance() > slop) return@withTimeoutOrNull true
                }
                @Suppress("UNREACHABLE_CODE")
                true
            }
            // A tap or a swipe: left to the strip and the thumbnail.
            if (ended != null) return@awaitEachGesture
            val start = indexAt(down.position.x) ?: return@awaitEachGesture
            anchor = start
            lastIndex = start
            currentLongPress(start)
            fingerX = down.position.x
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    change.consume()
                    if (!change.pressed) break
                    fingerX = change.position.x
                    report(change.position.x)
                }
            } finally {
                fingerX = null
                anchor = -1
            }
        }
    }
}
