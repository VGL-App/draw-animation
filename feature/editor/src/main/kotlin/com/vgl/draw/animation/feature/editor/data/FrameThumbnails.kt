package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.feature.editor.drawing.FrameContent

/**
 * The small images of the frames of a project for the strip of the timeline (spec editor, KB-1; plan T-059): the
 * background and the visible layers bottom to top, without the camera and the onion skin, as the canvas shows the
 * frame. Made by [EditorRepository.openThumbnails], which reads the background once.
 */
interface FrameThumbnails {
    /**
     * A new image of frame [frameId], its long side [LONG_SIDE]: the [layers] that are visible, from [inMemory] only
     * when it is given (a layer without an image there is an empty cell), otherwise from the PNG in [edited], then from
     * the saved cell. A cell that is no image is left out. The images of [inMemory] are listed before this suspends,
     * then read off the main thread, and never recycled; a stroke drawn meanwhile may show in part. Stops at the next
     * cell once cancelled. Throws [java.io.IOException] when the project files cannot be read, and [OutOfMemoryError]
     * when an image cannot be made.
     */
    suspend fun draw(
        frameId: FrameId,
        layers: List<Layer>,
        edited: Map<LayerId, ByteArray>,
        inMemory: FrameContent?,
    ): Bitmap

    companion object {
        /** The long side of an image, in pixels: a thumbnail of 64 dp at 4 px a dp. */
        const val LONG_SIDE = 256
    }
}
