package com.vgl.draw.animation.feature.editor

/**
 * What the timeline reports besides choosing a frame (spec editor, KB-9): add, duplicate and paste of the row of
 * buttons, and the selection of many frames with its bar. Indexes from 0.
 */
data class EditorTimelineActions(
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
