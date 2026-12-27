package com.vgl.draw.animation.feature.export

import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.AspectRatio
import com.vgl.draw.animation.core.project.model.Background
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.Resolution
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.BackgroundPalette
import com.vgl.draw.animation.feature.export.encode.ExportTimeline
import com.vgl.draw.animation.feature.export.encode.WatermarkPainter
import com.vgl.draw.animation.feature.export.model.ExportFormat
import kotlin.math.roundToInt

// Numbers of design/context/ExportScreen_options_*.md that have no Spacing token.
private val CardCorner = 14.dp
private val CardPadding = 12.dp
private val TextGap = 2.dp
private val PreviewEdge = 96.dp
private val PreviewCorner = 8.dp
private val FormatMinHeight = 64.dp
private val SelectedBorder = 2.dp
private val Border = 1.dp
private val BadgeEndPadding = 10.dp
private val BadgeIconSize = 16.dp
private val ChipMinHeight = 28.dp
private val ChipCorner = 8.dp
private val ChipVerticalPadding = 6.dp
private val WatermarkMinHeight = 58.dp
private val WatermarkVerticalPadding = 10.dp

/** Above and under the 48 dp touch boxes of the chips, whose 28 dp shapes are then 16 dp from their neighbours. */
private val ChipRowGap = Spacing.md - (TouchTarget - ChipMinHeight) / 2

/**
 * The scrolling part of the options (spec export, KB-1, KB-2): the card of the project, the ad, the formats, the
 * quality and the watermark. A plain column, not a lazy one: the ad stays composed while it is scrolled away, so it
 * is never built again by scrolling. The marks of the locked options show while [adRequired] and the extras are not
 * unlocked.
 */
@Composable
internal fun ExportOptionsContent(
    state: ExportUiState.Options,
    adRequired: Boolean,
    onFormatClick: (ExportFormat) -> Unit,
    onResolutionClick: (Resolution) -> Unit,
    onWatermarkChange: (Boolean) -> Unit,
    mrec: @Composable (Modifier) -> Unit,
    scrollState: ScrollState,
    modifier: Modifier = Modifier,
) {
    val locked = adRequired && !state.extrasUnlocked
    val held = remember { HeldHeight() }
    Column(
        modifier = modifier
            .fillMaxSize()
            .testTag(ExportTestTags.CONTENT)
            .verticalScroll(scrollState)
            .padding(start = Spacing.md, top = Spacing.xs, end = Spacing.md, bottom = Spacing.md),
    ) {
        ProjectSummary(state.project, state.preview, state.options.watermark)
        // Not fillMaxWidth() on the slot itself: its 300 dp frame would then sit at the start.
        Box(
            modifier = Modifier.fillMaxWidth().heldSpace(held, Spacing.md).testTag(ExportTestTags.MREC),
            contentAlignment = Alignment.TopCenter,
        ) {
            mrec(Modifier)
        }
        Spacer(Modifier.height(Spacing.md))
        SectionTitle(stringResource(R.string.export_format))
        Spacer(Modifier.height(Spacing.md))
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            ExportFormat.entries.forEach { format ->
                FormatOption(
                    format = format,
                    selected = state.options.format == format,
                    showAdBadge = locked && ExportExtra.of(format) != null,
                    onClick = { onFormatClick(format) },
                )
            }
        }
        Spacer(Modifier.height(Spacing.md))
        SectionTitle(stringResource(R.string.export_quality))
        Spacer(Modifier.height(ChipRowGap))
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            // Never above the project's own resolution: nothing is scaled up (spec export, question 13).
            Resolution.entries.filter { it <= state.project.resolution }.forEach { resolution ->
                QualityChip(
                    resolution = resolution,
                    selected = state.options.resolution == resolution,
                    onClick = { onResolutionClick(resolution) },
                )
            }
        }
        Spacer(Modifier.height(ChipRowGap))
        WatermarkRow(enabled = state.options.watermark, locked = locked, onChange = onWatermarkChange)
    }
}

/** The tallest height a slot ever had. Not a state: it changes only while the slot is measured. */
internal class HeldHeight {
    var value = 0
}

/**
 * Keeps the tallest height the content ever had, plus [gap] above it, so what follows does not jump when an ad that
 * showed fails to load again (`AdSlot` then takes no space). Content that never had a height takes none, and no gap.
 */
internal fun Modifier.heldSpace(held: HeldHeight, gap: Dp): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    held.value = maxOf(held.value, placeable.height)
    val top = if (held.value > 0) gap.roundToPx() else 0
    layout(placeable.width, top + held.value) { placeable.place(0, top) }
}

/**
 * The first frame, the name, "48 frames · 12 fps · 4.0 s" and "9:16 · 1080 × 1920" (spec export, KB-1). The picture
 * fits a square of [PreviewEdge] at the project's aspect ratio, over the project's own background color, with the
 * watermark as an export would draw it while [watermark].
 */
@Composable
private fun ProjectSummary(project: Project, preview: ImageBitmap?, watermark: Boolean) {
    val canvas = canvasSize(project.aspectRatio, project.resolution)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CardCorner))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(CardPadding),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val long = maxOf(canvas.width, canvas.height)
        Box(Modifier.height(PreviewEdge), contentAlignment = Alignment.Center) {
            ProjectPreview(
                project = project,
                preview = preview,
                watermark = watermark,
                modifier = Modifier.size(PreviewEdge * canvas.width / long, PreviewEdge * canvas.height / long),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TextGap)) {
            Text(
                text = project.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val seconds = ExportTimeline(project.frames.map { it.hold.coerceIn(1, 4) }, project.frameRate.fps)
                .durationMicros / MICROS_PER_SECOND
            Text(
                text = pluralStringResource(
                    R.plurals.export_summary,
                    project.frames.size,
                    project.frames.size,
                    project.frameRate.fps,
                    seconds,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                text = stringResource(
                    R.string.export_canvas,
                    stringResource(ratioLabel(project.aspectRatio)),
                    canvas.width,
                    canvas.height,
                ),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** A frame of [project] over its background color, with the watermark as an export draws it while [watermark]. */
@Composable
internal fun ProjectPreview(project: Project, preview: ImageBitmap?, watermark: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val painter = remember(context) { WatermarkPainter.create(context) }
    Box(
        modifier = modifier
            .testTag(ExportTestTags.PREVIEW)
            .clip(RoundedCornerShape(PreviewCorner))
            .background(project.backgroundColor())
            .drawWithContent {
                drawContent()
                if (watermark) {
                    drawIntoCanvas { painter.draw(it.nativeCanvas, size.width.roundToInt(), size.height.roundToInt()) }
                }
            },
    ) {
        if (preview != null) {
            Image(
                bitmap = preview,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.FillBounds,
            )
        }
    }
}

/**
 * The color under the drawings of a project, as on the drawing screen: its background color, the same in the light
 * and dark theme because it is part of the exported file; white under a photo, which the frame image then covers.
 */
private fun Project.backgroundColor(): Color = when (val background = background) {
    is Background.Solid -> Color(BackgroundPalette.Default.colorOf(background.color))
    is Background.Photo -> Color(ProjectBackgroundColors.WHITE)
}

@Composable
private fun SectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall)
}

/** One format, chosen like a radio button; [showAdBadge] marks a format still locked behind the rewarded ad. */
@Composable
private fun FormatOption(format: ExportFormat, selected: Boolean, showAdBadge: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(CardCorner)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = FormatMinHeight)
            .clip(shape)
            .background(colors.surfaceContainer)
            .border(
                width = if (selected) SelectedBorder else Border,
                color = if (selected) colors.primary else colors.outlineVariant,
                shape = shape,
            )
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(ExportTestTags.format(format))
            .padding(horizontal = Spacing.md, vertical = CardPadding),
        horizontalArrangement = Arrangement.spacedBy(CardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = null,
            colors = RadioButtonDefaults.colors(
                selectedColor = colors.primary,
                unselectedColor = colors.onSurfaceVariant,
            ),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TextGap)) {
            Text(text = stringResource(formatTitle(format)), style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(formatDescription(format)),
                color = colors.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        if (showAdBadge) AdBadge()
    }
}

/** "Ad" with the icon of a video: choosing this option asks to watch one ad. */
@Composable
private fun AdBadge() {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .testTag(ExportTestTags.AD_BADGE)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .padding(start = Spacing.sm, top = Spacing.xs, end = BadgeEndPadding, bottom = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_export_smart_display),
            contentDescription = null,
            modifier = Modifier.size(BadgeIconSize),
            tint = colors.onSurface,
        )
        Text(
            text = stringResource(R.string.export_ad_badge),
            color = colors.onSurface,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

/** A chip of 28 dp inside a touch box of 48 dp (spec export, KB-9). */
@Composable
private fun QualityChip(resolution: Resolution, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .heightIn(min = TouchTarget)
            .widthIn(min = TouchTarget)
            .clip(RoundedCornerShape(ChipCorner))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .testTag(ExportTestTags.quality(resolution)),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .heightIn(min = ChipMinHeight)
                .clip(RoundedCornerShape(ChipCorner))
                .background(if (selected) colors.primaryContainer else colors.surfaceContainerHigh)
                .padding(horizontal = CardPadding, vertical = ChipVerticalPadding),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(qualityLabel(resolution)),
                color = if (selected) colors.onPrimaryContainer else colors.onSurface,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

/** The whole row is the switch. While [locked], the line under the title says how to turn the watermark off. */
@Composable
private fun WatermarkRow(enabled: Boolean, locked: Boolean, onChange: (Boolean) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = WatermarkMinHeight)
            .clip(RoundedCornerShape(CardCorner))
            .background(colors.surfaceContainer)
            .toggleable(value = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(ExportTestTags.WATERMARK)
            .padding(
                start = Spacing.md,
                top = WatermarkVerticalPadding,
                end = CardPadding,
                bottom = WatermarkVerticalPadding,
            ),
        horizontalArrangement = Arrangement.spacedBy(CardPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(TextGap)) {
            Text(text = stringResource(R.string.export_watermark), style = MaterialTheme.typography.titleSmall)
            if (locked) {
                Text(
                    text = stringResource(R.string.export_watermark_locked),
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
}

private fun formatTitle(format: ExportFormat): Int = when (format) {
    ExportFormat.MP4 -> R.string.export_format_mp4
    ExportFormat.GIF -> R.string.export_format_gif
    ExportFormat.PNG_SEQUENCE -> R.string.export_format_png_sequence
    ExportFormat.TRANSPARENT_GIF -> R.string.export_format_transparent_gif
}

private fun formatDescription(format: ExportFormat): Int = when (format) {
    ExportFormat.MP4 -> R.string.export_format_mp4_description
    ExportFormat.GIF -> R.string.export_format_gif_description
    ExportFormat.PNG_SEQUENCE -> R.string.export_format_png_sequence_description
    ExportFormat.TRANSPARENT_GIF -> R.string.export_format_transparent_gif_description
}

private fun qualityLabel(resolution: Resolution): Int = when (resolution) {
    Resolution.P720 -> R.string.export_quality_720p
    Resolution.P1080 -> R.string.export_quality_1080p
}

private fun ratioLabel(aspectRatio: AspectRatio): Int = when (aspectRatio) {
    AspectRatio.PORTRAIT_9_16 -> R.string.export_ratio_9_16
    AspectRatio.LANDSCAPE_16_9 -> R.string.export_ratio_16_9
    AspectRatio.SQUARE_1_1 -> R.string.export_ratio_1_1
}

private const val MICROS_PER_SECOND = 1_000_000f
