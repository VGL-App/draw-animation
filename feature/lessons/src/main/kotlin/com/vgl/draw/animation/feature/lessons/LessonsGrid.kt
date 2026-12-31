package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.vgl.draw.animation.core.designsystem.component.ProgressBar
import com.vgl.draw.animation.core.designsystem.theme.AppTheme
import com.vgl.draw.animation.core.designsystem.theme.Spacing

// Numbers of design/context/LessonsScreen_list_light.md and LessonsScreen_loading_light.md; the ones the spacing
// scale has are taken from Spacing.
private val GridTop = 6.dp
private val GridGap = 12.dp
private val HeaderMinHeight = 28.dp
private val CardCorner = 14.dp
private val CardPaddingBottom = 12.dp
private val CardGap = 6.dp
private val ThumbnailCorner = 8.dp
private const val THUMBNAIL_RATIO = 168f / 94f
private val BadgePaddingStart = 6.dp
private val BadgePaddingVertical = 2.dp
private val BadgeGap = 2.dp
private val BadgeIcon = 14.dp
private val ProgressHeight = 4.dp
private val SkeletonTitleWidth = 120.dp
private val SkeletonTitleHeight = 24.dp
private val SkeletonTitleCorner = 6.dp
private val SkeletonCorner = 4.dp

private val GridPadding = PaddingValues(start = Spacing.md, top = GridTop, end = Spacing.md, bottom = Spacing.md)

/**
 * The lessons by group: a header on a whole row, then the cards of the group on [columns] columns, with the cells of
 * [ads] between them. Every item has a key, so [state] is kept when the list is replaced by a newer one; [place] keeps
 * it when the ad cells come or go. [bottomPadding] is the space of the bottom ad bar over the grid.
 */
@Composable
internal fun LessonsGrid(
    sections: List<LessonSectionUi>,
    selectedGroup: String?,
    thumbnails: Map<String, ImageBitmap>,
    columns: Int,
    state: LazyGridState,
    place: LessonsGridPlace,
    ads: LessonsGridAds,
    onLessonClick: (String) -> Unit,
    onThumbnailNeeded: (LessonCardUi) -> Unit,
    modifier: Modifier = Modifier,
    bottomPadding: Dp = 0.dp,
) {
    val adPositions = ads.positions(sections.sumOf { it.cards.size })
    val entries = remember(sections, adPositions) { lessonsGridEntries(sections, adPositions) }
    val end = Spacing.md + bottomPadding
    KeepLessonsGridPlace(state, entries, columns, end, selectedGroup, place)
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxWidth().testTag(LessonsTestTags.GRID),
        state = state,
        contentPadding = PaddingValues(
            start = Spacing.md,
            top = GridTop,
            end = Spacing.md,
            bottom = end,
        ),
        verticalArrangement = Arrangement.spacedBy(GridGap),
        horizontalArrangement = Arrangement.spacedBy(GridGap),
    ) {
        items(
            items = entries,
            key = { it.key },
            span = { GridItemSpan(if (it is LessonsGridEntry.Header) maxLineSpan else 1) },
            contentType = { it::class },
        ) { entry ->
            when (entry) {
                is LessonsGridEntry.Header -> SectionHeader(entry.section)
                is LessonsGridEntry.Card -> LessonCard(
                    card = entry.card,
                    thumbnail = thumbnails[entry.card.thumbnailKey],
                    onClick = { onLessonClick(entry.card.lessonId) },
                    onThumbnailNeeded = onThumbnailNeeded,
                )
                is LessonsGridEntry.Ad -> ads.Cell(Modifier.testTag(LessonsTestTags.gridAd(entry.slot)))
            }
        }
    }
}

@Composable
private fun SectionHeader(section: LessonSectionUi) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = HeaderMinHeight),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = section.title,
            modifier = Modifier.weight(1f).semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = stringResource(R.string.lessons_group_count, section.doneCount, section.lessonCount),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * One lesson. The image is asked for each time the card shows without one, so an image that failed to load is tried
 * again. The title has at most two lines; the other lines wrap as far as they need.
 */
@Composable
private fun LessonCard(
    card: LessonCardUi,
    thumbnail: ImageBitmap?,
    onClick: () -> Unit,
    onThumbnailNeeded: (LessonCardUi) -> Unit,
) {
    if (thumbnail == null) {
        LaunchedEffect(card.thumbnailKey) { onThumbnailNeeded(card) }
    }
    Column(
        modifier = Modifier
            .testTag(LessonsTestTags.card(card.lessonId))
            .clip(RoundedCornerShape(CardCorner))
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm, bottom = CardPaddingBottom),
        verticalArrangement = Arrangement.spacedBy(CardGap),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(THUMBNAIL_RATIO)
                .clip(RoundedCornerShape(ThumbnailCorner))
                // Paper of the drawing canvas, also while the image loads or when it cannot be loaded.
                .background(AppTheme.colors.canvas),
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            }
            if (card.done) DoneBadge(Modifier.padding(Spacing.sm))
        }
        Text(
            text = stringResource(R.string.lessons_card_level, card.groupTitle, card.number),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = card.title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = pluralStringResource(R.plurals.lessons_card_meta, card.frameCount, card.frameCount, card.minutes),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val progress = card.progress
        if (progress != null) {
            // The tag is on the frame: the indicator widens its own semantics bounds.
            Box(Modifier.fillMaxWidth().height(ProgressHeight).testTag(LessonsTestTags.progress(card.lessonId))) {
                ProgressBar(
                    progress = { progress },
                    modifier = Modifier.height(ProgressHeight),
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                )
            }
        }
    }
}

@Composable
private fun DoneBadge(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(MaterialTheme.colorScheme.primary, CircleShape)
            .padding(
                start = BadgePaddingStart,
                top = BadgePaddingVertical,
                end = Spacing.sm,
                bottom = BadgePaddingVertical,
            ),
        horizontalArrangement = Arrangement.spacedBy(BadgeGap),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.Check,
            contentDescription = null,
            modifier = Modifier.size(BadgeIcon),
            tint = MaterialTheme.colorScheme.onPrimary,
        )
        Text(
            text = stringResource(R.string.lessons_done),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
        )
    }
}

/**
 * The loading state: two groups of two cards, standing still. Nothing in it can be tapped. On three columns the cards
 * keep the width of a column.
 */
@Composable
internal fun LessonsSkeleton(columns: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag(LessonsTestTags.SKELETON)
            .verticalScroll(rememberScrollState())
            .padding(GridPadding),
        verticalArrangement = Arrangement.spacedBy(GridGap),
    ) {
        repeat(2) {
            SkeletonBar(SkeletonTitleWidth, SkeletonTitleHeight, SkeletonTitleCorner)
            Row(horizontalArrangement = Arrangement.spacedBy(GridGap)) {
                repeat(columns) { column ->
                    if (column < 2) SkeletonCard(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SkeletonCard(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(CardCorner))
            .padding(start = Spacing.sm, top = Spacing.sm, end = Spacing.sm, bottom = CardPaddingBottom),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(THUMBNAIL_RATIO)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(SkeletonCorner)),
        )
        SkeletonBar(60.dp, 10.dp, SkeletonCorner)
        SkeletonBar(120.dp, 14.dp, SkeletonCorner)
        SkeletonBar(90.dp, 10.dp, SkeletonCorner)
    }
}

@Composable
private fun SkeletonBar(width: Dp, height: Dp, corner: Dp) {
    Box(
        Modifier.size(
            width,
            height,
        ).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(corner)),
    )
}
