package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vgl.draw.animation.core.ads.AdPlacement
import com.vgl.draw.animation.core.ads.NativeAdSlot
import com.vgl.draw.animation.core.ads.rememberShowFullScreenAd
import com.vgl.draw.animation.core.project.model.ProjectId

/** The ad under the result, the only one inside the screen (spec lessons, section 5). */
internal val LESSON_DONE_AD = AdPlacement.LESSONS_GRID

/** The ad of "Next lesson". */
internal val LESSON_NEXT_AD = AdPlacement.LESSON_START_INTER

/** One fixed list: a new one would count as a new screen. */
internal val LessonDoneInContentAds: List<AdPlacement> = emptyList()

@Suppress("UNUSED_PARAMETER")
@Composable
fun LessonDoneRoute(
    onClose: () -> Unit,
    onOpenLesson: (ProjectId) -> Boolean,
    onExport: (ProjectId) -> Unit,
    onComingSoon: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LessonDoneViewModel = hiltViewModel(),
    nextAd: @Composable (onFinished: () -> Unit) -> () -> Unit = { rememberShowFullScreenAd(LESSON_NEXT_AD, it) },
    doneNative: @Composable (Modifier) -> Unit = { NativeAdSlot(LESSON_DONE_AD, it, keepSpaceWhenEmpty = true) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val opening by viewModel.opening.collectAsState()
    LessonDoneScreen(
        uiState = uiState,
        onClose = {},
        onNext = {},
        onExport = {},
        onSaveRetry = {},
        modifier = modifier,
        opening = opening,
        doneNative = doneNative,
    )
}

@Suppress("UNUSED_PARAMETER")
@Composable
fun LessonDoneScreen(
    uiState: LessonDoneUiState,
    onClose: () -> Unit,
    onNext: () -> Unit,
    onExport: () -> Unit,
    onSaveRetry: () -> Unit,
    modifier: Modifier = Modifier,
    opening: LessonOpeningUi? = null,
    onOpenCancel: () -> Unit = {},
    onOpenRetry: () -> Unit = {},
    doneNative: @Composable (Modifier) -> Unit = { NativeAdSlot(LESSON_DONE_AD, it, keepSpaceWhenEmpty = true) },
    scrollState: ScrollState = rememberScrollState(),
) {
    Box(modifier.fillMaxSize().testTag(LessonDoneTestTags.SCREEN))
}

/** Tags for UI tests and scenario files. */
object LessonDoneTestTags {
    const val SCREEN = "lesson_done_screen"
    const val CLOSE = "lesson_done_close"
    const val TITLE = "lesson_done_title"

    /** The scrolling part between the top bar and the pinned buttons. */
    const val CONTENT = "lesson_done_content"
    const val PREVIEW = "lesson_done_preview"
    const val SUMMARY = "lesson_done_summary"

    /** The place of `lesson_done_native`, with the space it keeps. */
    const val AD = "lesson_done_ad"
    const val NOT_SAVED = "lesson_done_not_saved"
    const val SAVE_RETRY = "lesson_done_save_retry"
    const val NEXT = "lesson_done_next"
    const val EXPORT = "lesson_done_export"
}
