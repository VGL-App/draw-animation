package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/** Stateful entry point used by navigation. [onLessonClick] receives the id of the lesson whose card was tapped. */
@Composable
fun LessonsRoute(
    onLessonClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LessonsViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val thumbnails by viewModel.thumbnails.collectAsStateWithLifecycle()
    LessonsScreen(
        uiState = uiState,
        thumbnails = thumbnails,
        onSelectGroup = viewModel::onSelectGroup,
        onLessonClick = onLessonClick,
        onRetry = viewModel::onRetry,
        onThumbnailNeeded = viewModel::onThumbnailNeeded,
        modifier = modifier,
    )
}

/** Stateless screen: everything it shows comes from [uiState] and [thumbnails] (by [LessonCardUi.thumbnailKey]). */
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
) {
    Box(modifier.testTag(LessonsTestTags.SCREEN))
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

    fun filter(groupId: String): String = "lessons_filter_group_$groupId"

    fun card(lessonId: String): String = "lesson_card_$lessonId"

    fun progress(lessonId: String): String = "lesson_progress_$lessonId"
}
