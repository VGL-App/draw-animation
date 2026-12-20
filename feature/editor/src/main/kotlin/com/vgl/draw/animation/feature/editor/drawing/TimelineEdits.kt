package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId

/*
 * The changes of the list of frames of the timeline (spec editor, KB-9): pure functions, no Android, so the view model
 * only decides when they apply.
 */

/** [frames] with a new frame [newId] right after frame [currentIndex]. */
fun insertBlank(frames: List<Frame>, currentIndex: Int, newId: FrameId): List<Frame> =
    insertCopies(frames, currentIndex, listOf(Frame(newId)))

/** [frames] with [copies] right after frame [afterIndex], in their order. */
fun insertCopies(frames: List<Frame>, afterIndex: Int, copies: List<Frame>): List<Frame> {
    val at = (afterIndex + 1).coerceIn(0, frames.size)
    return frames.take(at) + copies + frames.drop(at)
}

/** [frames] without the frames of [ids]; the same list when that would leave no frame. */
fun removeFrames(frames: List<Frame>, ids: Set<FrameId>): List<Frame> {
    val left = frames.filterNot { it.id in ids }
    return left.ifEmpty { frames }
}

/** A copy of [frame] under [newId]: its hold and its camera key kept. */
fun copyOf(frame: Frame, newId: FrameId): Frame = frame.copy(id = newId)

/** The frames from [anchor] to [index], whichever comes first. */
fun rangeBetween(anchor: Int, index: Int): IntRange = minOf(anchor, index)..maxOf(anchor, index)

/**
 * What the title says of the frames at [indexes] (from 0): a range when two or more follow each other, a count
 * otherwise; one frame is a count of one, never "Frames 3 to 3".
 */
fun selectionLabel(indexes: Set<Int>): FrameSelectionLabel {
    val first = indexes.minOrNull() ?: return FrameSelectionLabel.Count(0)
    val last = indexes.max()
    return if (indexes.size >= 2 && last - first + 1 == indexes.size) {
        FrameSelectionLabel.Range(first + 1, last + 1)
    } else {
        FrameSelectionLabel.Count(indexes.size)
    }
}

/**
 * The index of the current frame once [removed] left [frames]: the frame [oldCurrentId] where it is now when it stays;
 * else the frame left right before the first frame removed, or the first frame when none is before.
 */
fun indexAfterRemove(frames: List<Frame>, removed: Set<FrameId>, oldCurrentId: FrameId): Int {
    val left = frames.filterNot { it.id in removed }
    val kept = left.indexOfFirst { it.id == oldCurrentId }
    if (kept >= 0) return kept
    val firstRemoved = frames.indexOfFirst { it.id in removed }
    val before = frames.take(firstRemoved.coerceAtLeast(0)).lastOrNull { it.id !in removed } ?: return 0
    return left.indexOf(before).coerceAtLeast(0)
}

/** The line under the project name while frames are selected (spec editor, KB-9). [first] and [last] from 1. */
sealed interface FrameSelectionLabel {
    data class Range(val first: Int, val last: Int) : FrameSelectionLabel

    data class Count(val count: Int) : FrameSelectionLabel
}
