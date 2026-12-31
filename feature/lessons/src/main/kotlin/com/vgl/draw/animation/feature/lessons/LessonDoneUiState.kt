package com.vgl.draw.animation.feature.lessons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap

/** Every state of the "Lesson complete" screen (spec lessons, KB-5, KB-6). */
sealed interface LessonDoneUiState {
    /** The lesson list and the project are being read: only the close button shows, so no button moves later. */
    data object Loading : LessonDoneUiState

    /**
     * [number] is the position in the whole library and [name] the lesson's title; without the lesson in the list,
     * [number] is null and [name] the project's name, null too when that cannot be read. [animation] is null when the
     * project cannot be read. [next] is the title of the next lesson, null after the last one and without a list.
     * [allDone] is true once every lesson of the list is done. [notSaved]: the lesson could not be marked done.
     */
    data class Ready(
        val number: Int?,
        val name: String?,
        val animation: AnimationUi?,
        val next: String?,
        val allDone: Boolean,
        val canExport: Boolean,
        val notSaved: Boolean,
    ) : LessonDoneUiState
}

/**
 * The animation the user made. [preview] is its first frame, null until it is drawn or when it cannot be; [seconds]
 * is its length with the holds of the frames, [aspectRatio] width over height, and [background] the color of the
 * project under the drawings.
 */
data class AnimationUi(
    val preview: ImageBitmap?,
    val frameCount: Int,
    val seconds: Double,
    val aspectRatio: Float,
    val background: Color,
)
