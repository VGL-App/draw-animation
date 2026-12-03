package com.vgl.draw.animation.feature.editor

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.BackgroundColor
import com.vgl.draw.animation.core.project.model.Project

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

/** Width the two bars and their gaps take beside the canvas: 288 dp are left for it on the design's 411 dp. */
private val CanvasSideSpace = 123.dp

/** Space kept above and below the canvas together. */
private val CanvasVerticalSpace = 16.dp

// Where the two bars sit along the height of the work area on the design (toolbar at 102 of 275 free dp, options
// column at 142 of 467).
private const val TOOLBAR_VERTICAL_BIAS = -0.258f
private const val OPTIONS_VERTICAL_BIAS = -0.39f

/** The brush size shown until the brush has settings (T-022). */
private const val BRUSH_SIZE = 8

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
 * they are.
 */
@Composable
internal fun EditorWorkspace(
    state: EditorUiState.Ready,
    onToolClick: (EditorTool) -> Unit,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val ratio = state.project.aspectRatio.ratio
        val canvasWidth = min(maxWidth - CanvasSideSpace, (maxHeight - CanvasVerticalSpace) * ratio).coerceAtLeast(0.dp)
        Box(
            Modifier
                .align(Alignment.Center)
                .size(canvasWidth, canvasWidth / ratio)
                .background(state.project.backgroundColor())
                .testTag(EditorTestTags.CANVAS),
        ) {
            state.frameImage?.let { image ->
                Image(
                    bitmap = image,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.FillBounds,
                )
            }
        }
        Toolbar(
            selected = state.tool,
            onToolClick = onToolClick,
            onComingSoon = onComingSoon,
            modifier = Modifier
                .align(BiasAlignment(-1f, TOOLBAR_VERTICAL_BIAS))
                .padding(start = ToolbarStartMargin),
        )
        OptionsColumn(
            onComingSoon = onComingSoon,
            modifier = Modifier
                .align(BiasAlignment(1f, OPTIONS_VERTICAL_BIAS))
                .padding(end = Spacing.xs),
        )
    }
}

/** Seven tools and "more". A tap on another tool chooses it; a tap on the chosen one has nothing to open yet. */
@Composable
private fun Toolbar(
    selected: EditorTool,
    onToolClick: (EditorTool) -> Unit,
    onComingSoon: () -> Unit,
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
                        onClick = { if (isSelected) onComingSoon() else onToolClick(tool) },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                ToolShape(tool.icon, stringResource(tool.label), isSelected)
            }
        }
        Box(
            modifier = Modifier
                .size(TouchTarget)
                .testTag(EditorTestTags.MORE)
                .clickable(role = Role.Button, onClick = onComingSoon),
            contentAlignment = Alignment.Center,
        ) {
            ToolShape(R.drawable.ic_editor_more_horiz, stringResource(R.string.editor_more_tools), selected = false)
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

/** Color, brush size, opacity and layers: fixed values until their tickets (T-022, T-027). */
@Composable
private fun OptionsColumn(onComingSoon: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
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
        OptionCell(EditorTestTags.COLOR, stringResource(R.string.editor_color), onComingSoon) {
            Box(
                modifier = Modifier.size(SwatchRingSize).border(SwatchRingWidth, colors.onSurface, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(SwatchColorSize)
                        .clip(CircleShape)
                        .background(colors.secondary)
                        .border(SwatchOutlineWidth, colors.outlineVariant, CircleShape),
                )
            }
        }
        OptionCell(EditorTestTags.SIZE, stringResource(R.string.editor_brush_size), onComingSoon) {
            Column(
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.size(BrushDotSize).clip(CircleShape).background(colors.onSurface))
                Text(
                    text = stringResource(R.string.editor_brush_size_value, BRUSH_SIZE),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
        OptionCell(EditorTestTags.OPACITY, stringResource(R.string.editor_opacity), onComingSoon) {
            OptionIcon(R.drawable.ic_editor_opacity)
        }
        OptionCell(EditorTestTags.LAYERS, stringResource(R.string.editor_layers), onComingSoon) {
            OptionIcon(R.drawable.ic_editor_layers)
        }
    }
}

@Composable
private fun OptionCell(tag: String, description: String, onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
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
