package com.vgl.draw.animation.feature.editor

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import java.util.Locale

/** Skeleton for the tests written first (T-018): draws nothing. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun EditorRoute(onBack: () -> Unit, onDisabled: () -> Unit, viewModel: EditorViewModel = hiltViewModel()) {
}

/** Skeleton for the tests written first (T-018): draws nothing. */
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun EditorScreen(
    uiState: EditorUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToolClick: (EditorTool) -> Unit,
    onFrameClick: (Int) -> Unit,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
) {
}

/** Test tags of the drawing screen, also read by the emulator scenarios. */
object EditorTestTags {
    const val SCREEN = "editor_screen"
    const val BACK = "editor_back"
    const val STATUS = "editor_status"
    const val UNDO = "editor_undo"
    const val REDO = "editor_redo"
    const val EXPORT = "editor_export"
    const val CANVAS = "editor_canvas"
    const val TOOLBAR = "editor_toolbar"
    const val MORE = "editor_more"
    const val OPTIONS = "editor_options"
    const val COLOR = "editor_color"
    const val SIZE = "editor_size"
    const val OPACITY = "editor_opacity"
    const val LAYERS = "editor_layers"
    const val TIMELINE = "editor_timeline"
    const val ONION = "editor_onion"
    const val PLAY = "editor_play"
    const val FPS = "editor_fps"
    const val DUPLICATE = "editor_duplicate"
    const val FRAMES = "editor_frames"
    const val ADD_FRAME = "editor_add_frame"
    const val RETRY = "editor_retry"

    /** `editor_tool_brush`, `editor_tool_eraser`, and so on. */
    fun tool(tool: EditorTool): String = "editor_tool_" + tool.name.lowercase(Locale.ROOT)

    /** [index] from 0. */
    fun frame(index: Int): String = "editor_frame_$index"
}
