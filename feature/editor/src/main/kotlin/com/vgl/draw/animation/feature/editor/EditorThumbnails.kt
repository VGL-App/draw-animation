package com.vgl.draw.animation.feature.editor

import android.graphics.Bitmap
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.FrameId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The images of the thumbnails on the timeline (plan T-059). Nothing is drawn yet. */
@Suppress("UnusedPrivateProperty")
internal class EditorThumbnails(
    private val scope: CoroutineScope,
    private val logger: AppLogger,
    private val draw: suspend (FrameId) -> Bitmap?,
) {
    private val mutableImages = MutableStateFlow<Map<FrameId, Bitmap>>(emptyMap())
    val images: StateFlow<Map<FrameId, Bitmap>> = mutableImages.asStateFlow()

    fun show(ids: List<FrameId>) = Unit

    fun changed(id: FrameId) = Unit

    fun changedAll() = Unit

    fun pause(on: Boolean) = Unit

    fun clear() = Unit

    companion object {
        const val SETTLE_MILLIS = 300L
        const val MAX_KEPT = 40
    }
}
