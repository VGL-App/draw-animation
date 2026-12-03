package com.vgl.draw.animation.feature.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import com.vgl.draw.animation.core.analytics.Analytics
import com.vgl.draw.animation.core.config.FeatureFlags
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.feature.editor.data.EditorRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

/** Skeleton for the tests written first (T-018): stays on [EditorUiState.Loading] and does nothing. */
@Suppress("UnusedPrivateProperty")
@HiltViewModel
class EditorViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repository: EditorRepository,
    private val featureFlags: FeatureFlags,
    private val analytics: Analytics,
    private val logger: AppLogger,
) : ViewModel() {
    val uiState: StateFlow<EditorUiState> = MutableStateFlow(EditorUiState.Loading)

    val effects: Flow<EditorEffect> = emptyFlow()

    fun open() = Unit

    fun onFrameClick(index: Int) = Unit

    fun onToolClick(tool: EditorTool) = Unit

    internal companion object {
        const val LOG_TAG = "Editor"

        /** The analytics event written when the drawing screen opens a project (spec editor, section 6). */
        const val EVENT_PROJECT_OPEN = "project_open"
        const val PARAM_FRAME_COUNT = "frame_count"
        const val PARAM_LAYER_COUNT = "layer_count"
    }
}
