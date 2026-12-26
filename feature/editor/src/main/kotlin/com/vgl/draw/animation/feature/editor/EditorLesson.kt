package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive

/**
 * The step of the lesson being done (spec editor, KB-18; plan T-039): [step] of [stepCount], from 0. Until the steps
 * are loaded ([loaded]) the texts are empty; [failed] when they could not be, and "Try again" shows,
 * which waits while they load again ([retrying]).
 *
 * [guide] is the red guide of the step, drawn over the frame at [frameIndex] of the timeline. [hasDemo] is whether the
 * step has a "Show me"; while it plays [demoRunning] is true and [demo] is the image to show, null until the first.
 *
 * [stepsTaken] counts the "Next step" since the screen opened: the canvas drops the stroke under way when it changes.
 */
data class LessonUi(
    val step: Int,
    val stepCount: Int,
    val title: String = "",
    val instruction: String = "",
    val frameIndex: Int = 0,
    val loaded: Boolean = false,
    val failed: Boolean = false,
    val retrying: Boolean = false,
    val hasDemo: Boolean = false,
    val guide: Bitmap? = null,
    val demoRunning: Boolean = false,
    val demo: Bitmap? = null,
    val stepsTaken: Int = 0,
) {
    /** The button of the card says "Finish" there. */
    val isLastStep: Boolean get() = step == stepCount - 1
}

/**
 * Plays the [count] images of an example once, [frameRate] a second by [clock], the first as soon as it is read: true
 * when at least one showed. The next image is read while one shows, so reading takes nothing from its beat. When
 * reading is slower than the beat, images whose time is over are left out, never the last; one read late shows at once.
 *
 * [read] is given the number of the image and a bitmap to decode into, null while there is none to use again: at most
 * three are in memory, whatever [count] is. The one shown and the one before it are never given, as the screen may
 * still be drawing them. A null answer is an image that cannot be shown.
 */
internal suspend fun playLessonDemo(
    count: Int,
    frameRate: Int,
    clock: () -> Long,
    read: suspend (index: Int, reuse: Bitmap?) -> Bitmap?,
    show: (Bitmap) -> Unit,
): Boolean {
    fun beat(index: Int): Long = index * MILLIS_PER_SECOND / frameRate
    val onScreen = ArrayDeque<Bitmap>()
    var spare: Bitmap? = null
    var begin: Long? = null
    var shownAt = 0L
    var index = 0
    while (index < count) {
        val reuse = spare
        spare = null
        val image = read(index, reuse)
        // Stopped while it was read: nothing of this example shows any more.
        currentCoroutineContext().ensureActive()
        if (image == null) {
            spare = reuse
            index++
            continue
        }
        val start = begin ?: (clock() - beat(index)).also { begin = it }
        // Never two within one draw of the screen: it may still be drawing the bitmap decoded into next.
        val soonest = if (onScreen.isEmpty()) start else shownAt + MIN_SHOWN_MILLIS
        delay(maxOf(start + beat(index), soonest) - clock())
        show(image)
        shownAt = clock()
        onScreen.addLast(image)
        if (onScreen.size > KEPT_ON_SCREEN) spare = onScreen.removeFirst()
        // The image whose time it is now; the one after [index] unless reading is late.
        val due = ((clock() - start) * frameRate / MILLIS_PER_SECOND).toInt()
        index = maxOf(index + 1, minOf(due, count - 1))
    }
    val start = begin ?: return false
    // The last image stays for its beat, also when it came late.
    delay(maxOf(start + beat(count), shownAt + beat(1)) - clock())
    return true
}

/**
 * The card of the step over the bottom of the work area (design/context/EditorScreen_lesson-step_light.md): its title,
 * "3 / 6", the instruction, "Show me" when the step has an example, and "Next step"; "Try again" when the steps could
 * not be loaded. When it is too low for the text, the text scrolls and the buttons stay. [onHeight] is told its height
 * with the space under it. It takes every touch on it.
 */
@Composable
internal fun EditorLessonCard(
    lesson: LessonUi,
    actions: EditorSheetActions,
    onHeight: (Dp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    Column(
        modifier = modifier
            .onSizeChanged { onHeight(with(density) { it.height.toDp() }) }
            .padding(start = CardSide, end = CardSide, bottom = Spacing.sm)
            .widthIn(max = CardMaxWidth)
            .fillMaxWidth()
            .testTag(EditorTestTags.LESSON_CARD)
            .clip(RoundedCornerShape(CardCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .pointerInput(Unit) { detectTapGestures {} }
            .padding(start = Spacing.md, top = CardTop, end = Spacing.md, bottom = CardBottom),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        if (lesson.failed) {
            CardText(Modifier.weight(1f, fill = false)) {
                Instruction(stringResource(R.string.editor_lesson_failed))
            }
            CardButtons {
                CardButton(
                    label = stringResource(R.string.editor_retry),
                    tag = EditorTestTags.LESSON_RETRY,
                    onClick = actions.onLessonRetry,
                    enabled = !lesson.retrying,
                )
            }
        } else {
            CardText(Modifier.weight(1f, fill = false), step = lesson.step) {
                StepHeader(lesson)
                Instruction(lesson.instruction)
            }
            CardButtons {
                if (lesson.hasDemo) {
                    val label =
                        if (lesson.demoRunning) R.string.editor_lesson_demo_stop else R.string.editor_lesson_demo
                    CardButton(
                        label = stringResource(label),
                        tag = EditorTestTags.LESSON_DEMO,
                        onClick = actions.onLessonDemo,
                        icon = if (lesson.demoRunning) R.drawable.ic_editor_close else R.drawable.ic_editor_play_circle,
                        filled = false,
                    )
                }
                val label = if (lesson.isLastStep) R.string.editor_lesson_finish else R.string.editor_lesson_next
                CardButton(stringResource(label), EditorTestTags.LESSON_NEXT, actions.onLessonNext)
            }
        }
    }
}

/** Read out when the step changes; scrolls when the card is too low for it, from the top again for each [step]. */
@Composable
private fun CardText(modifier: Modifier, step: Int? = null, content: @Composable () -> Unit) {
    val scroll = key(step) { rememberScrollState() }
    Column(
        modifier = modifier
            .verticalScroll(scroll)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        content()
    }
}

@Composable
private fun StepHeader(lesson: LessonUi) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_editor_school),
            contentDescription = null,
            modifier = Modifier.size(CardIconSize),
            tint = colors.primary,
        )
        Text(
            text = lesson.title,
            modifier = Modifier.weight(1f).semantics { heading() },
            color = colors.onSurface,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = stringResource(R.string.editor_frame_counter, lesson.step + 1, lesson.stepCount),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

@Composable
private fun Instruction(text: String) {
    Text(
        text = text,
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun CardButtons(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
        content = content,
    )
}

/** A button of the card, at least as high as a touch target; [filled] is the main one. */
@Composable
private fun RowScope.CardButton(
    label: String,
    tag: String,
    onClick: () -> Unit,
    icon: Int? = null,
    filled: Boolean = true,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    val content = if (filled) colors.onPrimary else colors.primary
    Row(
        modifier = Modifier
            .weight(1f, fill = false)
            .heightIn(min = TouchTarget)
            .testTag(tag)
            .alpha(if (enabled) 1f else DISABLED_ALPHA)
            .clip(RoundedCornerShape(CardCorner))
            .background(if (filled) colors.primary else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(start = ButtonStart, end = Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(painterResource(icon), contentDescription = null, Modifier.size(CardIconSize), tint = content)
        }
        Text(
            text = label,
            color = content,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private const val MILLIS_PER_SECOND = 1_000L

/** How Material shows what cannot be tapped now. */
private const val DISABLED_ALPHA = 0.38f

/** The image shown and the one before it: the screen may still draw them. */
private const val KEPT_ON_SCREEN = 2

/** An image late shows at once, but the one before it at least this long: two draws of a 60 Hz screen. */
private const val MIN_SHOWN_MILLIS = 32L

// Numbers of design/context/EditorScreen_lesson-step_*.md that have no Spacing token.
private val CardSide = 12.dp
private val CardMaxWidth = 387.dp
private val CardCorner = 14.dp
private val CardTop = 14.dp
private val CardBottom = 12.dp
private val CardGap = 12.dp
private val CardIconSize = 20.dp
private val ButtonStart = 20.dp
