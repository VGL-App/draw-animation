package com.vgl.draw.animation.feature.editor.data

/** Reads the photo or video the system photo picker gave. Never logs its address (ADR-0019). */
interface ReferenceReader {
    /**
     * Gives the images of [uri] to [onImage] as JPEG, one after the other, from 0: one for a photo; for a video one
     * a beat of [fps]. One image is in memory at a time. Answers what was read, null when it cannot be used (some
     * images may have been given). Whatever [onImage] throws is rethrown; checks for cancellation before each image.
     */
    suspend fun read(
        uri: String,
        fps: Int,
        onImage: suspend (index: Int, total: Int, jpeg: ByteArray) -> Unit,
    ): ReferenceMedia?
}

/** [video] or a photo, given as [imageCount] images. */
data class ReferenceMedia(val video: Boolean, val imageCount: Int)
