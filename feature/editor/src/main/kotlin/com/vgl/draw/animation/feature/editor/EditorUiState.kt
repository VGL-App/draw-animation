package com.vgl.draw.animation.feature.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import com.vgl.draw.animation.core.project.model.Project

/** Every state of the drawing screen (spec editor, KB-1, KB-22). */
sealed interface EditorUiState {
    /** The project is being read. */
    data object Loading : EditorUiState

    /** The editor flag was off when the screen opened: the shell goes back and shows "Coming soon" (KB-22). */
    data object Disabled : EditorUiState

    /** The project cannot be opened; the screen offers "Try again". */
    data object Failed : EditorUiState

    /**
     * [project] is open at frame [frameIndex] (from 0). [frameImage] is that frame drawn, null while it is being
     * drawn and when drawing failed: the canvas then shows the background only. [exportEnabled] follows the Export
     * flag. Nothing can be undone yet (T-021).
     */
    data class Ready(
        val project: Project,
        val frameIndex: Int,
        val tool: EditorTool,
        val frameImage: ImageBitmap?,
        val exportEnabled: Boolean,
        val canUndo: Boolean = false,
        val canRedo: Boolean = false,
    ) : EditorUiState
}

/** The tools of the toolbar, top to bottom. [CAMERA] is the virtual camera of the project, not the device's camera. */
enum class EditorTool(@DrawableRes val icon: Int, @StringRes val label: Int) {
    BRUSH(R.drawable.ic_editor_brush, R.string.editor_tool_brush),
    ERASER(R.drawable.ic_editor_ink_eraser, R.string.editor_tool_eraser),
    FILL(R.drawable.ic_editor_format_color_fill, R.string.editor_tool_fill),
    SELECT(R.drawable.ic_editor_lasso_select, R.string.editor_tool_select),
    SHAPE(R.drawable.ic_editor_shapes, R.string.editor_tool_shape),
    TEXT(R.drawable.ic_editor_title, R.string.editor_tool_text),
    CAMERA(R.drawable.ic_editor_videocam, R.string.editor_tool_camera),
}

/** One-time events of the drawing screen. */
sealed interface EditorEffect {
    /** The frame just chosen could not be drawn. */
    data object FrameFailed : EditorEffect
}
