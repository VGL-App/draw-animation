package com.vgl.draw.animation.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.drawing.Stroke
import java.util.Locale
import kotlinx.coroutines.launch

// Numbers of design/context/EditorScreen_drawing-no-ad_*.md that have no Spacing token.
private val TopBarMinHeight = 56.dp
private val TopBarEndPadding = 12.dp
private val TopBarGap = 2.dp
private val ExportCorner = 14.dp
private val ExportStartPadding = 12.dp
private val ExportEndPadding = 14.dp
private val ExportIconSize = 20.dp

/** Size of every button of the screen: the touch target the spec asks for (KB-1). */
internal val TouchTarget = 48.dp

/** Narrower than this, "Export" is an icon only (plan T-018, question 3). */
private val ExportTextMinWidth = 400.dp

/** From this width, a window lower than [OneRowTimelineMaxHeight] is a phone on its side: the timeline is one row. */
private val OneRowTimelineMinWidth = 560.dp
private val OneRowTimelineMaxHeight = 480.dp

/**
 * Stateful entry point used by navigation (spec editor, KB-1, KB-22). [onBack] leaves the screen; the system Back is
 * left to the navigation host. [onDisabled] is called once when the editor flag was off as the screen opened.
 * [onExport] is called by "Export", with the project being drawn (spec export, KB-1). Messages ("Coming soon", a frame that could not be shown) replace each other at the bottom of the work area.
 */
@Composable
internal fun EditorRoute(
    onBack: () -> Unit,
    onDisabled: () -> Unit,
    onExport: (ProjectId) -> Unit,
    viewModel: EditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val show: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }
    val comingSoon = stringResource(R.string.editor_coming_soon)
    val frameFailed by rememberUpdatedState(stringResource(R.string.editor_frame_failed))
    val currentOnDisabled by rememberUpdatedState(onDisabled)

    if (uiState is EditorUiState.Disabled) {
        // On the main thread, with no suspension before it: the shell navigates from here.
        LaunchedEffect(Unit) { currentOnDisabled() }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                EditorEffect.FrameFailed -> show(frameFailed)
                // Skeleton of plan T-020: the new effects do nothing yet.
                is EditorEffect.SaveFailed, EditorEffect.Leave, is EditorEffect.Export -> Unit
            }
        }
    }
    EditorScreen(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        onRetry = viewModel::open,
        onToolClick = viewModel::onToolClick,
        onFrameClick = viewModel::onFrameClick,
        onStroke = viewModel::onStroke,
        onComingSoon = { show(comingSoon) },
        // Only an open project has the button; its saved version is what the Export screen reads (T-020 saves first).
        onExport = { (uiState as? EditorUiState.Ready)?.let { onExport(it.project.id) } },
    )
}

/**
 * The drawing screen without state: top bar, work area (canvas, toolbar, options column) and timeline, laid out from
 * the space it is given. [onComingSoon] is called by every control whose ticket is not built yet, and by a tap on the
 * tool already chosen; [onToolClick] by a tap on another tool; [onStroke] when a stroke is done, with the frame it was
 * drawn on; [onExport] by "Export".
 *
 * The root is a [Surface]: it gives the icons and the project name their color in the dark theme.
 */
@Composable
internal fun EditorScreen(
    uiState: EditorUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    onRetry: () -> Unit,
    onToolClick: (EditorTool) -> Unit,
    onFrameClick: (Int) -> Unit,
    onStroke: (FrameId, Stroke) -> Unit,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
    onExport: () -> Unit = {},
) {
    Surface(
        modifier = modifier.fillMaxSize().testTag(EditorTestTags.SCREEN),
        color = MaterialTheme.colorScheme.surface,
    ) {
        BoxWithConstraints {
            val exportWithText = maxWidth >= ExportTextMinWidth
            val oneRowTimeline = maxWidth >= OneRowTimelineMinWidth && maxHeight < OneRowTimelineMaxHeight
            Column(Modifier.fillMaxSize()) {
                EditorTopBar(uiState, exportWithText, onBack, onComingSoon, onExport)
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    when (uiState) {
                        is EditorUiState.Ready ->
                            EditorWorkspace(uiState, onToolClick, onStroke, onComingSoon, Modifier.fillMaxSize())
                        EditorUiState.Failed -> OpenFailed(onRetry, Modifier.align(Alignment.Center))
                        EditorUiState.Loading, EditorUiState.Disabled -> Unit
                    }
                    SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
                }
                if (uiState is EditorUiState.Ready) {
                    EditorTimeline(uiState, oneRowTimeline, onFrameClick, onComingSoon)
                }
            }
        }
    }
}

/**
 * Back, then for an open project: its name over the status line, undo, redo and "Export". At least 56 dp high, so
 * the status line is not cut at a large font size.
 */
@Composable
private fun EditorTopBar(
    uiState: EditorUiState,
    exportWithText: Boolean,
    onBack: () -> Unit,
    onComingSoon: () -> Unit,
    onExport: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TopBarMinHeight)
            .padding(start = Spacing.xs, end = TopBarEndPadding),
        horizontalArrangement = Arrangement.spacedBy(TopBarGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.BACK)) {
            Icon(painterResource(R.drawable.ic_editor_arrow_back), stringResource(R.string.editor_back))
        }
        if (uiState is EditorUiState.Ready) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = uiState.project.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                // Nothing is written by this version, so the project is always saved (T-020 adds the real state).
                Text(
                    text = stringResource(
                        R.string.editor_status_saved,
                        uiState.frameIndex + 1,
                        uiState.project.frames.size,
                    ),
                    modifier = Modifier.testTag(EditorTestTags.STATUS),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // Nothing to undo yet (T-021): both stay off in this version.
            IconButton(
                onClick = onComingSoon,
                modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.UNDO),
                enabled = uiState.canUndo,
            ) {
                Icon(painterResource(R.drawable.ic_editor_undo), stringResource(R.string.editor_undo))
            }
            IconButton(
                onClick = onComingSoon,
                modifier = Modifier.size(TouchTarget).testTag(EditorTestTags.REDO),
                enabled = uiState.canRedo,
            ) {
                Icon(painterResource(R.drawable.ic_editor_redo), stringResource(R.string.editor_redo))
            }
            if (uiState.exportEnabled) ExportButton(exportWithText, onExport)
        }
    }
}

/** "Export" with its icon; the icon alone, described for screen readers, when [withText] is false. */
@Composable
private fun ExportButton(withText: Boolean, onClick: () -> Unit) {
    val label = stringResource(R.string.editor_export)
    Row(
        modifier = Modifier
            .testTag(EditorTestTags.EXPORT)
            .height(TouchTarget)
            .then(if (withText) Modifier else Modifier.size(TouchTarget))
            .clip(RoundedCornerShape(ExportCorner))
            .background(MaterialTheme.colorScheme.primary)
            .clickable(role = Role.Button, onClick = onClick)
            .then(
                if (withText) Modifier.padding(start = ExportStartPadding, end = ExportEndPadding) else Modifier,
            ),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_editor_ios_share),
            contentDescription = if (withText) null else label,
            modifier = Modifier.size(ExportIconSize),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
        if (withText) {
            Text(
                text = label,
                color = MaterialTheme.colorScheme.onPrimary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun OpenFailed(onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(Spacing.md),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(stringResource(R.string.editor_open_failed), style = MaterialTheme.typography.bodyLarge)
        TextButton(onClick = onRetry, modifier = Modifier.testTag(EditorTestTags.RETRY)) {
            Text(stringResource(R.string.editor_retry))
        }
    }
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

    /** The whole work area behind the two bars, where the fingers draw and move the canvas. */
    const val CANVAS_AREA = "editor_canvas_area"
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
