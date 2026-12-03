package com.vgl.draw.animation.feature.projects

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.ProjectId

// Numbers of design/context/ProjectsScreen_list_*.md that have no Spacing token.
private val GridGap = 12.dp
private val SectionGap = 20.dp
private val CardCorner = 14.dp
private val CardBottomPadding = 12.dp
private val ThumbnailCorner = 8.dp
private const val THUMBNAIL_ASPECT = 168f / 94f

// design/context/ProjectsScreen_list_*_unfolded.md: a 152 x 94 thumbnail.
private const val WIDE_THUMBNAIL_ASPECT = 152f / 94f

/** Columns of the grid, also given to the grid's ads. */
internal const val PROJECT_GRID_COLUMNS = 2

/** Columns of the grid on a wide window ([isWideWindow]), also given to the grid's ads. */
internal const val PROJECT_GRID_WIDE_COLUMNS = 3

/**
 * The list state: "New animation" first, the "Your projects" header, then two columns of cards, with the ads of
 * [gridAds] between them. The button and the header span the whole row, so they scroll with the cards; the top bar
 * stays outside the grid. [bottomPadding] is the bottom bar's space, so the last card scrolls above the bar.
 * When [wide], three columns, the header without "Recent", and no button (it is in the top bar).
 */
@Composable
internal fun ProjectGrid(
    cards: List<ProjectCardUi>,
    thumbnails: Map<ProjectId, ImageBitmap?>,
    gridState: LazyGridState,
    onNewProject: () -> Unit,
    onProjectClick: (ProjectCardUi) -> Unit,
    onProjectLongClick: (ProjectCardUi) -> Unit,
    onThumbnailNeeded: (ProjectCardUi, Int) -> Unit,
    gridAds: ProjectsGridAds,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    wide: Boolean = false,
) {
    val columns = if (wide) PROJECT_GRID_WIDE_COLUMNS else PROJECT_GRID_COLUMNS
    val sidePadding = if (wide) Spacing.lg else Spacing.md
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = modifier.fillMaxSize().testTag(ProjectsTestTags.GRID),
        contentPadding = PaddingValues(
            start = sidePadding,
            end = sidePadding,
            top = Spacing.sm,
            bottom = Spacing.md + bottomPadding,
        ),
        horizontalArrangement = Arrangement.spacedBy(GridGap),
        verticalArrangement = Arrangement.spacedBy(GridGap),
    ) {
        if (wide) {
            // An empty cell beside the header keeps every project at the same index in both layouts, so the saved
            // scroll position stays on the same project when the phone folds.
            item(key = "header", span = { GridItemSpan(maxLineSpan - 1) }) {
                SectionHeader(showRecent = false, modifier = Modifier.padding(bottom = Spacing.xs))
            }
            item(key = "new") {}
        } else {
            item(key = "new", span = { GridItemSpan(maxLineSpan) }) {
                NewAnimationButton(onClick = onNewProject, modifier = Modifier.fillMaxWidth())
            }
            item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                SectionHeader(showRecent = true, modifier = Modifier.padding(vertical = SectionGap - GridGap))
            }
        }
        gridAds.cards(this, cards, columns) { card ->
            ProjectCard(
                card = card,
                thumbnail = if (card.readable) thumbnails[card.id] else null,
                onClick = { onProjectClick(card) },
                onLongClick = { onProjectLongClick(card) },
                onThumbnailNeeded = { width -> onThumbnailNeeded(card, width) },
                thumbnailAspect = if (wide) WIDE_THUMBNAIL_ASPECT else THUMBNAIL_ASPECT,
            )
        }
    }
}

@Composable
private fun SectionHeader(showRecent: Boolean, modifier: Modifier = Modifier) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.projects_your_projects),
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (showRecent) {
            Spacer(Modifier.weight(1f))
            Text(
                text = stringResource(R.string.projects_recent),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * One project: thumbnail (whole picture, letterboxed on paper), name on one line cut with "…", frames and fps.
 * An unreadable card has no thumbnail and no frames line, but keeps the same height. A long press opens the menu.
 * [thumbnailAspect] is the thumbnail's width over its height.
 */
@Composable
internal fun ProjectCard(
    card: ProjectCardUi,
    thumbnail: ImageBitmap?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onThumbnailNeeded: (Int) -> Unit,
    modifier: Modifier = Modifier,
    thumbnailAspect: Float = THUMBNAIL_ASPECT,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(CardCorner))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.projects_card_long_click_label),
                onLongClick = onLongClick,
                onClick = onClick,
            )
            .testTag(ProjectsTestTags.card(card.id))
            .padding(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm, bottom = CardBottomPadding),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Thumbnail(card = card, image = thumbnail, aspect = thumbnailAspect, onNeeded = onThumbnailNeeded)
        Text(
            text = card.name ?: stringResource(R.string.projects_card_unnamed),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = if (card.readable) {
                pluralStringResource(R.plurals.projects_card_frames, card.frameCount, card.frameCount, card.fps)
            } else {
                ""
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun Thumbnail(card: ProjectCardUi, image: ImageBitmap?, aspect: Float, onNeeded: (Int) -> Unit) {
    val currentOnNeeded by rememberUpdatedState(onNeeded)
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .clip(RoundedCornerShape(ThumbnailCorner))
            .background(AppTheme.colors.canvas),
        contentAlignment = Alignment.Center,
    ) {
        val widthPx = constraints.maxWidth
        // Asks again when the project changes (new updatedAtMillis), so an edited project shows its new picture.
        LaunchedEffect(card.id, card.updatedAtMillis, widthPx) { currentOnNeeded(widthPx) }
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = null,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().testTag(ProjectsTestTags.thumbnail(card.id)),
            )
        }
    }
}
