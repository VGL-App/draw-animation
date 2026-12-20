package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId

/*
 * The changes of the list of frames of the timeline (spec editor, KB-9): pure functions, no Android, so the view model
 * only decides when they apply.
 */

/** [frames] with a new frame [newId] right after frame [currentIndex]. */
fun insertBlank(frames: List<Frame>, currentIndex: Int, newId: FrameId): List<Frame> = frames

/** [frames] with [copies] right after frame [afterIndex], in their order. */
fun insertCopies(frames: List<Frame>, afterIndex: Int, copies: List<Frame>): List<Frame> = frames

/** [frames] without the frames of [ids]; the same list when that would leave no frame. */
fun removeFrames(frames: List<Frame>, ids: Set<FrameId>): List<Frame> = frames

/** A copy of [frame] under [newId]: its hold and its camera key kept. */
fun copyOf(frame: Frame, newId: FrameId): Frame = frame

/** The frames from [anchor] to [index], whichever comes first. */
fun rangeBetween(anchor: Int, index: Int): IntRange = anchor..anchor

/** What the title says of the frames at [indexes] (from 0): a range when they follow each other, a count otherwise. */
fun selectionLabel(indexes: Set<Int>): FrameSelectionLabel = FrameSelectionLabel.Count(0)

/**
 * The index of the current frame once [removed] left [frames]: the frame [oldCurrentId] where it is now when it stays;
 * else the frame left right before the first frame removed, or the first frame when none is before.
 */
fun indexAfterRemove(frames: List<Frame>, removed: Set<FrameId>, oldCurrentId: FrameId): Int = 0

/** The line under the project name while frames are selected (spec editor, KB-9). [first] and [last] from 1. */
sealed interface FrameSelectionLabel {
    data class Range(val first: Int, val last: Int) : FrameSelectionLabel

    data class Count(val count: Int) : FrameSelectionLabel
}
