package com.vgl.draw.animation.feature.lessons

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.feature.lessons.data.LessonsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class LessonsViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: LessonsRepository,
    private val logger: AppLogger,
) : ViewModel() {
    val uiState: StateFlow<LessonsUiState> = MutableStateFlow(LessonsUiState.Starting)

    val thumbnails: StateFlow<Map<String, ImageBitmap>> = MutableStateFlow(emptyMap())

    fun onSelectGroup(groupId: String?) = Unit

    fun onRetry() = Unit

    fun onThumbnailNeeded(card: LessonCardUi) = Unit
}
