package com.vgl.draw.animation.feature.editor

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.data.SaveOutcome
import com.vgl.draw.animation.feature.editor.drawing.FrameContent

/** Every state of the drawing screen (spec editor, KB-1, KB-22). */
sealed interface EditorUiState {
    /** The project is being read. */
    data object Loading : EditorUiState

    /** The editor flag was off when the screen opened: the shell goes back and shows "Coming soon" (KB-22). */
    data object Disabled : EditorUiState

    /** The project cannot be opened; the screen offers "Try again". */
    data object Failed : EditorUiState

    /**
     * [project] is open at frame [frameIndex] (from 0). [frame] is that frame in memory, null while it is being read
     * and when reading failed: the canvas then shows the background only, and nothing can be drawn. The images of
     * [frame] change in place when a stroke is drawn; [revision] then goes up, so the canvas draws again.
     * [exportEnabled] follows the Export flag. [saveStatus] says whether every stroke is in the project (spec editor,
     * KB-16). [canUndo] and [canRedo] follow the history of steps (KB-11).
     */
    data class Ready(
        val project: Project,
        val frameIndex: Int,
        val tool: EditorTool,
        val frame: FrameContent?,
        val exportEnabled: Boolean,
        val canUndo: Boolean = false,
        val canRedo: Boolean = false,
        val revision: Int = 0,
        val saveStatus: SaveStatus = SaveStatus.SAVED,
    ) : EditorUiState {
        /** The layer strokes are drawn into: the top one, until layers can be chosen (T-027). */
        val activeLayerId: LayerId get() = project.layers.last().id
    }
}

/** Whether the strokes are in the project; the status line under the project name follows it (spec editor, KB-16). */
enum class SaveStatus {
    /** Nothing is waiting to be written. */
    SAVED,

    /** Strokes were drawn since the latest write, or are being written. */
    UNSAVED,

    /** The latest write failed, or the project is gone; the strokes are still on the screen. */
    FAILED,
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

    /**
     * A write did not work: [outcome] is never [SaveOutcome.SAVED]. [leaving] when Back asked for that write: the
     * screen stays, and the next Back leaves without saving.
     */
    data class SaveFailed(val outcome: SaveOutcome, val leaving: Boolean) : EditorEffect

    /** Everything is written, or cannot be: the screen is left. */
    data object Leave : EditorEffect

    /** Everything is written: the Export screen of [projectId] opens. */
    data class Export(val projectId: ProjectId) : EditorEffect
}
