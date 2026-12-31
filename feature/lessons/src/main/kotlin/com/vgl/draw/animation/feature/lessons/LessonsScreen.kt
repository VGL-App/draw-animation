package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.InContentAds
import com.vgl.draw.animation.core.ads.rememberShowFullScreenAd
import com.vgl.draw.animation.core.designsystem.component.PrimaryButton
import com.vgl.draw.animation.core.designsystem.theme.Spacing
import com.vgl.draw.animation.core.project.model.ProjectId

// Numbers of design/context/LessonsScreen_*.md; the ones the spacing scale has are taken from Spacing.
private val TitleStart = 20.dp
private val TitleBottom = 6.dp
private val TouchTarget = 48.dp
private val ChipCorner = 8.dp
private val ChipPaddingHorizontal = 12.dp
private val ChipPaddingVertical = 6.dp
private val ErrorIcon = 48.dp

// The design's error content is centred under a 64 dp top bar; the title block here is 54 dp.
private val ErrorTop = 10.dp

/** Below this height (a phone on its side, split screen) the title and the filters share one row. */
private val LowHeight = 360.dp

/**
 * Three columns from this width: what is left beside the 96 dp navigation rail in a 600 dp window, where the project
 * list goes to three columns (spec lessons, question 16). A phone on its side is wider too.
 */
private val ThreeColumnsMinWidth = 504.dp

/**
 * Stateful entry point used by navigation. [onOpenLesson] opens the drawing screen on a lesson project and returns
 * false when it did not (the user left meanwhile); [onComingSoon] says that lessons cannot be opened yet (drawing
 * screen off). [startAd] shows `lesson_start_inter` and calls
 * `onFinished` once it closed (at once when nothing shows); tests pass a fake.
 *
 * The ad is asked for once per opening: the id it was asked for is saved, so a recreation while the ad still covers
 * the screen opens the lesson at once; an `onFinished` of the composition left behind then opens nothing.
 */
@Composable
fun LessonsRoute(
    onOpenLesson: (ProjectId) -> Boolean,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LessonsViewModel = hiltViewModel(),
    startAd: @Composable (onFinished: () -> Unit) -> () -> Unit = {
        rememberShowFullScreenAd(AdPlacement.LESSON_START_INTER, it)
    },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val thumbnails by viewModel.thumbnails.collectAsStateWithLifecycle()
    // Not lifecycle-aware: the entry stops as soon as the drawing screen opens, and the dialog would then stay over it
    // until this screen has faded out.
    val opening by viewModel.opening.collectAsState()
    val currentOnOpenLesson by rememberUpdatedState(onOpenLesson)
    val currentOnComingSoon by rememberUpdatedState(onComingSoon)
    var adAskedFor by rememberSaveable { mutableStateOf<String?>(null) }
    // Set when this composition leaves: an onFinished it handed to the ad must not open a lesson then.
    val left = remember { Mark() }
    DisposableEffect(Unit) { onDispose { left.value = true } }
    val openReady: () -> Unit = {
        val lesson = viewModel.ready.value
        if (lesson != null && !left.value) {
            adAskedFor = null
            if (currentOnOpenLesson(lesson.projectId)) {
                viewModel.onLessonOpened()
            } else {
                viewModel.onLessonNotOpened()
            }
        }
    }
    val currentShowAd by rememberUpdatedState(startAd(openReady))
    // On its way out, to another screen or the background. Not merely "below RESUMED", which is also true for the 0.7 s
    // the screen fades in, when it must take taps. A screen left while it fades in stops without a pause.
    val leaving = remember { Mark() }
    LifecycleEventEffect(Lifecycle.Event.ON_START) { leaving.value = false }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { leaving.value = false }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { leaving.value = true }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { leaving.value = true }
    LaunchedEffect(viewModel) {
        // Plain collect: a lesson ready while the app is in the background opens then, so no ad meets the user who
        // comes back.
        viewModel.ready.collect { lesson ->
            if (lesson == null) return@collect
            val underAd = adAskedFor == lesson.projectId.value
            if (!underAd && !leaving.value) {
                adAskedFor = lesson.projectId.value
                currentShowAd()
            } else {
                openReady()
            }
        }
    }
    LaunchedEffect(viewModel) {
        viewModel.effects.collect { effect ->
            when (effect) {
                LessonsEffect.ComingSoon -> currentOnComingSoon()
            }
        }
    }
    LessonsScreen(
        uiState = uiState,
        thumbnails = thumbnails,
        onSelectGroup = viewModel::onSelectGroup,
        onLessonClick = { lessonId ->
            // The cards still take taps while the screen animates away: they open nothing over the lesson just opened.
            if (!leaving.value) viewModel.onLessonClick(lessonId)
        },
        onRetry = viewModel::onRetry,
        onThumbnailNeeded = viewModel::onThumbnailNeeded,
        modifier = modifier,
        opening = opening,
        onOpenCancel = viewModel::onOpenCancel,
        onOpenRetry = viewModel::onOpenRetry,
    )
}

/** A plain field, not state: nothing is drawn from it. */
private class Mark {
    var value = false
}

/**
 * Stateless screen: everything it shows comes from [uiState] and [thumbnails] (by [LessonCardUi.thumbnailKey]). It
 * has no navigation bar of its own: that belongs to the app shell. The ads of [adSlots] show with the list only, the
 * bottom bar not in a low window, where it would leave no room for the cards (spec lessons, question 18). [opening] is
 * the dialog of a lesson being opened, over the list.
 *
 * [gridState] and the scroll of the filter row are remembered here, outside every branch of layout and state: kept in
 * a branch, they would be lost when the phone turns or while a restored screen passes through Starting and Loading.
 */
@Composable
fun LessonsScreen(
    uiState: LessonsUiState,
    thumbnails: Map<String, ImageBitmap>,
    onSelectGroup: (String?) -> Unit,
    onLessonClick: (String) -> Unit,
    onRetry: () -> Unit,
    onThumbnailNeeded: (LessonCardUi) -> Unit,
    modifier: Modifier = Modifier,
    gridState: LazyGridState = rememberLazyGridState(),
    opening: LessonOpeningUi? = null,
    onOpenCancel: () -> Unit = {},
    onOpenRetry: () -> Unit = {},
    adSlots: LessonsAdSlots = DefaultLessonsAdSlots,
) {
    if (opening != null) LessonOpenDialog(opening, onCancel = onOpenCancel, onRetry = onOpenRetry)
    val filterScroll = rememberScrollState()
    val gridPlace = rememberSaveable(saver = LessonsGridPlace.Saver) { LessonsGridPlace() }
    val filters = filterButtons(uiState)
    // The group shown changes: the grid starts at its top, instead of following the first card on screen by its key.
    val onFilterClick: (String?) -> Unit = { groupId ->
        gridState.requestScrollToItem(0)
        onSelectGroup(groupId)
    }
    InContentAds(lessonsInContentAds()) {
        BoxWithConstraints(
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .testTag(LessonsTestTags.SCREEN),
        ) {
            val low = maxHeight < LowHeight
            val columns = if (maxWidth >= ThreeColumnsMinWidth) 3 else 2
            Column(Modifier.fillMaxSize()) {
                if (low) {
                    Row(Modifier.heightIn(min = TouchTarget), verticalAlignment = Alignment.CenterVertically) {
                        ScreenTitle(Modifier.padding(start = TitleStart))
                        if (filters != null) FilterRow(filters, filterScroll, onFilterClick, Modifier.weight(1f))
                    }
                } else {
                    ScreenTitle(Modifier.padding(start = TitleStart, top = Spacing.md, bottom = TitleBottom))
                    if (filters != null) FilterRow(filters, filterScroll, onFilterClick)
                }
                when (uiState) {
                    LessonsUiState.Starting -> Unit
                    LessonsUiState.Loading -> LessonsSkeleton(columns = columns, modifier = Modifier.weight(1f))
                    LessonsUiState.Error -> LessonsError(
                        compact = low,
                        onRetry = onRetry,
                        modifier = Modifier.weight(1f),
                    )
                    is LessonsUiState.Ready -> {
                        val gridAds = adSlots.rememberGridAds()
                        val grid: @Composable (Modifier, Dp) -> Unit = { gridModifier, bottomPadding ->
                            LessonsGrid(
                                sections = uiState.sections,
                                selectedGroup = uiState.selectedGroup,
                                thumbnails = thumbnails,
                                columns = columns,
                                state = gridState,
                                place = gridPlace,
                                ads = gridAds,
                                onLessonClick = onLessonClick,
                                onThumbnailNeeded = onThumbnailNeeded,
                                modifier = gridModifier,
                                bottomPadding = bottomPadding,
                            )
                        }
                        if (low) {
                            grid(Modifier.weight(1f), 0.dp)
                        } else {
                            adSlots.BottomBar { grid(Modifier.fillMaxSize(), it.calculateBottomPadding()) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScreenTitle(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.lessons_title),
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onBackground,
        maxLines = 1,
    )
}

/** One filter button. [groupId] null is "All"; [enabled] false while the list loads. */
private data class FilterButton(
    val tag: String,
    val label: String,
    val groupId: String?,
    val selected: Boolean,
    val enabled: Boolean,
)

/** The filter buttons of [uiState]; null for a state without the filter row. */
@Composable
private fun filterButtons(uiState: LessonsUiState): List<FilterButton>? {
    val all = stringResource(R.string.lessons_filter_all)
    return when (uiState) {
        LessonsUiState.Starting, LessonsUiState.Error -> null
        // The four groups of the design, until the names come from the server (plan T-050, question 1).
        LessonsUiState.Loading -> listOf(
            FilterButton(LessonsTestTags.FILTER_ALL, all, groupId = null, selected = true, enabled = false),
        ) + listOf(
            "basics" to R.string.lessons_loading_group_basics,
            "motion" to R.string.lessons_loading_group_motion,
            "characters" to R.string.lessons_loading_group_characters,
            "effects" to R.string.lessons_loading_group_effects,
        ).map { (id, label) ->
            FilterButton(LessonsTestTags.filter(id), stringResource(label), id, selected = false, enabled = false)
        }
        is LessonsUiState.Ready -> listOf(
            FilterButton(
                tag = LessonsTestTags.FILTER_ALL,
                label = all,
                groupId = null,
                selected = uiState.selectedGroup == null,
                enabled = true,
            ),
        ) + uiState.filters.map { filter ->
            FilterButton(
                tag = LessonsTestTags.filter(filter.id),
                label = filter.title,
                groupId = filter.id,
                selected = filter.id == uiState.selectedGroup,
                enabled = true,
            )
        }
    }
}

@Composable
private fun FilterRow(
    filters: List<FilterButton>,
    scroll: ScrollState,
    onClick: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .testTag(LessonsTestTags.FILTERS)
            .horizontalScroll(scroll)
            .padding(horizontal = Spacing.md)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        filters.forEach { filter -> FilterChip(filter, onClick = { onClick(filter.groupId) }) }
    }
}

/**
 * A 48 dp touch target around the 28 dp shape of the design. Not Material's `FilterChip`: it does not take the
 * design's height and padding.
 */
@Composable
private fun FilterChip(filter: FilterButton, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .testTag(filter.tag)
            .heightIn(min = TouchTarget)
            .selectable(
                selected = filter.selected,
                enabled = filter.enabled,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = filter.label,
            modifier = Modifier
                .background(
                    color = if (filter.selected) colors.primaryContainer else colors.surfaceContainerHigh,
                    shape = RoundedCornerShape(ChipCorner),
                )
                .padding(horizontal = ChipPaddingHorizontal, vertical = ChipPaddingVertical),
            style = MaterialTheme.typography.labelMedium,
            color = if (filter.selected) colors.onPrimaryContainer else colors.onSurface,
            maxLines = 1,
        )
    }
}

/** Centred, and scrolls when the space is lower than the content. [compact] (a low window) leaves the icon out. */
@Composable
private fun LessonsError(compact: Boolean, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = if (compact) 0.dp else ErrorTop)
            .testTag(LessonsTestTags.ERROR),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(horizontal = Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            if (!compact) {
                Icon(
                    painter = painterResource(R.drawable.ic_lessons_cloud_off),
                    contentDescription = null,
                    modifier = Modifier.size(ErrorIcon),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.lessons_error_title),
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.lessons_error_message),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            PrimaryButton(
                text = stringResource(R.string.lessons_retry),
                onClick = onRetry,
                modifier = Modifier.testTag(LessonsTestTags.RETRY),
                icon = rememberVectorPainter(Icons.Rounded.Refresh),
            )
        }
    }
}

/** Tags for UI tests and scenario files. */
object LessonsTestTags {
    const val SCREEN = "lessons_screen"
    const val FILTERS = "lessons_filters"
    const val FILTER_ALL = "lessons_filter_all"
    const val GRID = "lessons_grid"
    const val SKELETON = "lessons_skeleton"
    const val ERROR = "lessons_error"
    const val RETRY = "lessons_retry"
    const val OPEN_DIALOG = "lesson_open_dialog"
    const val OPEN_SPINNER = "lesson_open_spinner"
    const val OPEN_CANCEL = "lesson_open_cancel"
    const val OPEN_RETRY = "lesson_open_retry"

    fun filter(groupId: String): String = "lessons_filter_group_$groupId"

    fun card(lessonId: String): String = "lesson_card_$lessonId"

    fun gridAd(slot: Int): String = "lessons_grid_ad_$slot"

    fun progress(lessonId: String): String = "lesson_progress_$lessonId"
}
