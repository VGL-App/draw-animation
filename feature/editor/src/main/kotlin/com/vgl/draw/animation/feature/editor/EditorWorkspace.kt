package com.vgl.draw.animation.feature.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.feature.editor.drawing.Stroke

// Numbers of design/context/EditorScreen_drawing-no-ad_*.md that have no Spacing token.
private val ToolbarWidth = 52.dp
private val ToolbarStartMargin = 6.dp
private val BarCorner = 14.dp
private val ToolShapeSize = 44.dp
private val OptionsWidth = 48.dp
private val SwatchRingSize = 36.dp
private val SwatchColorSize = 28.dp
private val SwatchRingWidth = 2.dp
private val SwatchOutlineWidth = 1.dp
private val BrushDotSize = 10.dp
private val OptionIconSize = 22.dp

/** The menu of "more" is this far right of the toolbar and below its top (design/context/EditorScreen_more-menu_*). */
private val MenuGap = 6.dp

// The chips under the canvas (design/context/EditorScreen_ruler_light.md): padding 6/12 dp, 6 dp between icon and
// text, an icon of 18 dp.
private val ChipHorizontalPadding = 12.dp
private val ChipVerticalPadding = 6.dp
private val ChipGap = 6.dp
private val ChipIconSize = 18.dp

/** Width the two bars and their gaps take beside the canvas: 288 dp are left for it on the design's 411 dp. */
private val CanvasSideSpace = 123.dp

/** The selection bar of design/context/EditorScreen_tool-select_light.md: six 48 dp buttons and 4 dp each side. */
private val SelectionBarWidth = TouchTarget * SelectionAction.entries.size + Spacing.xs * 2

/** Space kept above and below the canvas together. */
private val CanvasVerticalSpace = 16.dp

// Where the two bars sit along the height of the work area on the design (toolbar at 102 of 275 free dp, options
// column at 142 of 467).
private const val TOOLBAR_VERTICAL_BIAS = -0.258f
private const val OPTIONS_VERTICAL_BIAS = -0.39f

/** Width over height. */
internal val AspectRatio.ratio: Float
    get() = when (this) {
        AspectRatio.PORTRAIT_9_16 -> 9f / 16f
        AspectRatio.LANDSCAPE_16_9 -> 16f / 9f
        AspectRatio.SQUARE_1_1 -> 1f
    }

/**
 * The color under the drawings of a project: its background color, the same in the light and dark theme because it
 * is part of the exported file; white under a photo, which the frame image then covers.
 */
internal fun Project.backgroundColor(): Color = when (val background = background) {
    is Background.Solid -> when (background.color) {
        BackgroundColor.WHITE -> Color(ProjectBackgroundColors.WHITE)
        BackgroundColor.DARK -> Color(ProjectBackgroundColors.DARK)
        BackgroundColor.BLUE -> Color(ProjectBackgroundColors.BLUE)
    }
    is Background.Photo -> Color(ProjectBackgroundColors.WHITE)
}

/**
 * The work area: the canvas in the middle, as large as the space between the two bars allows at the project's aspect
 * ratio, the toolbar at the start and the options column at the end. Both bars scroll when the area is lower than
 * they are. [onStroke] gets every stroke drawn, with the frame it was drawn on; [onToolAgain] a tap on the tool
 * already chosen; [actions] the cells of the options column, "more", its menu and the eyedropper.
 *
 * The menu of "more" opens beside the toolbar, 6 dp below its top. While it is open, a touch on the rest of the work
 * area (canvas, options column) only closes it; the toolbar still works. While the animation plays only the canvas
 * shows (plan T-035).
 *
 * The card of a lesson lies at the bottom, over the canvas; [onLessonCardHeight] is told how high it is. The bars, the
 * chips and the menu keep to the part above the lowest [lessonSpace], so it covers no tool (plan T-039, question 3).
 */
@Composable
internal fun EditorWorkspace(
    state: EditorUiState.Ready,
    onToolClick: (EditorTool) -> Unit,
    onStroke: (FrameId, Stroke) -> Unit,
    modifier: Modifier = Modifier,
    onToolAgain: (EditorTool) -> Unit = {},
    actions: EditorSheetActions = EditorSheetActions(),
    lessonSpace: Dp = 0.dp,
    onLessonCardHeight: (Dp) -> Unit = {},
) {
    BoxWithConstraints(modifier) {
        val ratio = state.project.aspectRatio.ratio
        val canvasWidth = min(maxWidth - CanvasSideSpace, (maxHeight - CanvasVerticalSpace) * ratio).coerceAtLeast(0.dp)
        // Before the two bars: they lie over the gesture area and get their own touches.
        EditorCanvas(
            state = state,
            canvasSize = DpSize(canvasWidth, canvasWidth / ratio),
            onStroke = onStroke,
            modifier = Modifier.fillMaxSize(),
            onColorPick = actions.onColorPick,
            onFill = actions.onFill,
            onShape = actions.onShape,
            onTextMove = actions.onTextMove,
            onRulerChange = actions.onRulerChange,
            onLasso = actions.onLasso,
            onSelectionDrag = actions.onSelectionDrag,
            onSelectionEnd = actions.onSelectionEnd,
            onCameraEdit = actions.onCameraEdit,
            onCameraEnd = actions.onCameraEditEnd,
            onCameraCancel = actions.onCameraEditCancel,
            onTouch = actions.onCanvasTouch,
        )
        // While the animation plays the canvas shows alone, where it was: the toolbar, the options column, the chips
        // and the bars hide (spec editor, KB-10; plan T-035).
        if (state.playback != null) return@BoxWithConstraints
        val lesson = state.lesson
        if (lesson != null && state.lessonCardShown) {
            EditorLessonCard(
                lesson = lesson,
                actions = actions,
                onHeight = onLessonCardHeight,
                modifier = Modifier.align(Alignment.BottomCenter).heightIn(max = maxHeight / 2),
            )
        }
        OptionsColumn(
            state = state,
            actions = actions,
            modifier = Modifier
                .align(BiasAlignment(1f, OPTIONS_VERTICAL_BIAS))
                .padding(end = Spacing.xs, bottom = lessonSpace)
                .tourTarget(TourTarget.OPTIONS),
        )
        // Under the layer of the menu: while the menu is open, a tap on a chip only closes it. A sheet at the bottom
        // lies where the chips are, so they wait for it to close.
        if (state.sheet?.atBottom != true) {
            GuideChips(
                state = state,
                actions = actions,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = lessonSpace + Spacing.xs),
            )
        }
        // Over the bottom of the canvas, as the design (plan T-062): it takes its own touches. In the middle, but never
        // under the toolbar: on a 360 dp screen it starts where the toolbar ends. After the chips of the ruler and
        // symmetry, so with both on it lies over them (plan T-062, section 6).
        state.selection?.let { selection ->
            val barStart = maxOf((maxWidth - SelectionBarWidth) / 2, ToolbarStartMargin + ToolbarWidth)
            EditorSelectionBar(
                selection = selection,
                actions = actions,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = barStart, bottom = lessonSpace + Spacing.md),
            )
        }
        val menuOpen = state.sheet == EditorSheet.MORE
        // The latest actions: the block of pointerInput(Unit) lives as long as the layer under the menu.
        val currentActions by rememberUpdatedState(actions)
        if (menuOpen) {
            // Takes every touch under the menu and the toolbar: a tap closes the menu, nothing draws.
            Box(
                Modifier
                    .fillMaxSize()
                    .testTag(EditorTestTags.MORE_SCRIM)
                    .pointerInput(Unit) { detectTapGestures { currentActions.onDismiss() } },
            )
        }
        // The menu ends where the toolbar ends: a higher row would move the toolbar, as the row is placed by its height.
        val density = LocalDensity.current
        var toolbarHeight by remember { mutableStateOf(0.dp) }
        Row(
            modifier = Modifier
                .align(BiasAlignment(-1f, TOOLBAR_VERTICAL_BIAS))
                .padding(start = ToolbarStartMargin, bottom = lessonSpace),
            horizontalArrangement = Arrangement.spacedBy(MenuGap),
        ) {
            Toolbar(
                modifier = Modifier
                    .tourTarget(TourTarget.TOOLBAR)
                    .onSizeChanged { toolbarHeight = with(density) { it.height.toDp() } },
                selected = state.tool,
                moreSelected = menuOpen || state.eyedropper,
                onToolClick = onToolClick,
                onToolAgain = onToolAgain,
                onMoreClick = {
                    when {
                        menuOpen -> actions.onDismiss()
                        state.eyedropper -> actions.onEyedropperCancel()
                        else -> actions.onSheetOpen(EditorSheet.MORE)
                    }
                },
            )
            if (menuOpen) {
                MoreMenu(
                    state = state,
                    actions = actions,
                    modifier = Modifier
                        .padding(top = MenuGap)
                        .heightIn(max = (toolbarHeight - MenuGap).coerceAtLeast(0.dp)),
                )
            }
        }
    }
}

/**
 * The chips under the canvas while the ruler or symmetry is on (design/context/EditorScreen_ruler_light.md,
 * EditorScreen_symmetry_light.md), the ruler's above: a tap turns its own off.
 */
@Composable
private fun GuideChips(state: EditorUiState.Ready, actions: EditorSheetActions, modifier: Modifier = Modifier) {
    if (state.ruler == null && !state.symmetry) return
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (state.ruler != null) {
            GuideChip(
                icon = R.drawable.ic_editor_straighten,
                text = stringResource(R.string.editor_ruler_chip),
                tag = EditorTestTags.RULER_CHIP,
                onClick = { actions.onRulerToggle(false) },
            )
        }
        if (state.symmetry) {
            GuideChip(
                icon = R.drawable.ic_editor_flip,
                text = stringResource(R.string.editor_symmetry_chip),
                tag = EditorTestTags.SYMMETRY_CHIP,
                onClick = { actions.onSymmetryToggle(false) },
            )
        }
    }
}

/**
 * One chip, 30 dp high as on the design. Not made 48 dp high: Compose already takes touches 48 dp around a small
 * clickable, without moving it.
 */
@Composable
private fun GuideChip(icon: Int, text: String, tag: String, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .testTag(tag)
            .clip(RoundedCornerShape(Spacing.sm))
            .background(colors.primaryContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = ChipHorizontalPadding, vertical = ChipVerticalPadding),
        horizontalArrangement = Arrangement.spacedBy(ChipGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            modifier = Modifier.size(ChipIconSize),
            tint = colors.onPrimaryContainer,
        )
        Text(
            text = text,
            color = colors.onPrimaryContainer,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

/**
 * Seven tools and "more". A tap on another tool chooses it; a tap on the chosen one asks for its sheet. "More" shows
 * as chosen while its menu is open or the eyedropper is on.
 */
@Composable
private fun Toolbar(
    selected: EditorTool,
    moreSelected: Boolean,
    onToolClick: (EditorTool) -> Unit,
    onToolAgain: (EditorTool) -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .width(ToolbarWidth)
            .clip(RoundedCornerShape(BarCorner))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .testTag(EditorTestTags.TOOLBAR)
            .verticalScroll(rememberScrollState())
            .padding(vertical = Spacing.xs)
            .selectableGroup(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        EditorTool.entries.forEach { tool ->
            val isSelected = tool == selected
            Box(
                modifier = Modifier
                    .size(TouchTarget)
                    .testTag(EditorTestTags.tool(tool))
                    .selectable(
                        selected = isSelected,
                        role = Role.RadioButton,
                        onClick = { if (isSelected) onToolAgain(tool) else onToolClick(tool) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                ToolShape(tool.icon, stringResource(tool.label), isSelected)
            }
        }
        Box(
            modifier = Modifier
                .tourTarget(TourTarget.MORE)
                .size(TouchTarget)
                .testTag(EditorTestTags.MORE)
                .clickable(role = Role.Button, onClick = onMoreClick),
            contentAlignment = Alignment.Center,
        ) {
            ToolShape(R.drawable.ic_editor_more_horiz, stringResource(R.string.editor_more_tools), moreSelected)
        }
    }
}

/** The 44 dp shape of the design inside the 48 dp touch target. */
@Composable
private fun ToolShape(icon: Int, description: String, selected: Boolean) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(ToolShapeSize)
            .clip(RoundedCornerShape(Spacing.sm))
            .background(if (selected) colors.primary else Color.Transparent),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = description,
            tint = if (selected) colors.onPrimary else colors.onSurface,
        )
    }
}

/**
 * Color, size, opacity and layers. The swatch shows the color of the brush, the `secondary` of the theme until the
 * user chooses one; the size is the one of the tool chosen. The swatch and the opacity open the "Color" sheet, the
 * size the sheet of the eraser when it is chosen, of the brush otherwise; the layers open the "Layers" sheet, and close
 * it when it is open (it has no close button, plan T-027).
 */
@Composable
private fun OptionsColumn(state: EditorUiState.Ready, actions: EditorSheetActions, modifier: Modifier = Modifier) {
    val layersOpen = state.sheet == EditorSheet.LAYERS
    val toggleLayers = { if (layersOpen) actions.onDismiss() else actions.onSheetOpen(EditorSheet.LAYERS) }
    val colors = MaterialTheme.colorScheme
    val erasing = state.tool == EditorTool.ERASER
    val sizePx = if (erasing) state.eraser.sizePx else state.brush.sizePx
    val swatch = state.brush.argb?.let { Color(it) } ?: colors.secondary
    val openColor = { actions.onSheetOpen(EditorSheet.COLOR) }
    val openSize = { actions.onSheetOpen(if (erasing) EditorSheet.ERASER else EditorSheet.BRUSH) }
    Column(
        modifier = modifier
            .width(OptionsWidth)
            .clip(RoundedCornerShape(BarCorner))
            .background(colors.surfaceContainerHigh)
            .testTag(EditorTestTags.OPTIONS)
            .verticalScroll(rememberScrollState())
            .padding(vertical = Spacing.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OptionCell(EditorTestTags.COLOR, stringResource(R.string.editor_color), openColor) {
            Box(
                modifier = Modifier.size(SwatchRingSize).border(SwatchRingWidth, colors.onSurface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(SwatchColorSize)
                        .clip(CircleShape)
                        .background(swatch)
                        .border(SwatchOutlineWidth, colors.outlineVariant, CircleShape),
                )
            }
        }
        OptionCell(EditorTestTags.SIZE, stringResource(R.string.editor_brush_size), openSize) {
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(BrushDotSize).clip(CircleShape).background(colors.onSurface))
                Text(
                    text = stringResource(R.string.editor_brush_size_value, sizePx),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
        OptionCell(EditorTestTags.OPACITY, stringResource(R.string.editor_opacity), openColor) {
            OptionIcon(R.drawable.ic_editor_opacity)
        }
        OptionCell(
            tag = EditorTestTags.LAYERS,
            description = stringResource(R.string.editor_layers),
            onClick = toggleLayers,
            modifier = Modifier.tourTarget(TourTarget.LAYERS),
        ) {
            OptionIcon(R.drawable.ic_editor_layers)
        }
    }
}

@Composable
private fun OptionCell(
    tag: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(TouchTarget)
            .testTag(tag)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        content()
    }
}

@Composable
private fun OptionIcon(icon: Int, size: Dp = OptionIconSize) {
    Icon(
        painter = painterResource(icon),
        contentDescription = null,
        modifier = Modifier.size(size),
        tint = MaterialTheme.colorScheme.onSurface,
    )
}
