package com.vgl.draw.animation.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.DpSize
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.feature.editor.drawing.Stroke

/**
 * The canvas in the middle of the work area, [canvasSize] large before the user zooms. The gestures belong to the whole
 * work area, so two fingers may land beside the canvas; a zoomed canvas is cut at the edge of the area.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun EditorCanvas(
    state: EditorUiState.Ready,
    canvasSize: DpSize,
    onStroke: (FrameId, Stroke) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Written after the tests (plan T-019, section 3.1): only the background, as before.
    Box(modifier.testTag(EditorTestTags.CANVAS_AREA), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(canvasSize)
                .background(state.project.backgroundColor())
                .testTag(EditorTestTags.CANVAS),
        )
    }
}
