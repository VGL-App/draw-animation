package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.ReferenceLayer

/**
 * The reference layer of a project: a photo, or the images of a video, to trace over (spec editor, KB-12; plan T-036).
 * Its images are files of the project; it is never in an export or a thumbnail.
 */
interface ReferenceStore {
    /**
     * Copies the photo or video at [uri] into project [id], a video as one image a beat of [fps], at most
     * [MAX_VIDEO_SECONDS] seconds of it. [onProgress] is told the images written and how many there will be.
     * `project.json` gets the layer last, so an import cancelled or failed leaves the project as it was, its files
     * deleted. Two calls for one project run one after the other. Throws only when cancelled.
     */
    suspend fun importReference(
        id: ProjectId,
        uri: String,
        fps: Int,
        onProgress: (done: Int, total: Int) -> Unit,
    ): ReferenceImport

    /** Takes the reference layer out of `project.json`, then deletes its images. Never throws. */
    suspend fun removeReference(id: ProjectId): SaveOutcome

    /** Writes the opacity and the switch of [reference]; nothing when the project has no such layer. Never throws. */
    suspend fun saveReference(id: ProjectId, reference: ReferenceLayer): SaveOutcome

    /**
     * Image [index] of [reference]; null when its file is missing or no image. Throws [java.io.IOException] when it
     * cannot be read, and [OutOfMemoryError] when it does not fit in memory.
     */
    suspend fun referenceImage(id: ProjectId, reference: ReferenceLayer, index: Int): Bitmap?

    companion object {
        const val MAX_VIDEO_SECONDS = 10
    }
}

/** How [ReferenceStore.importReference] ended. */
sealed interface ReferenceImport {
    data class Added(val reference: ReferenceLayer) : ReferenceImport

    data class Failed(val reason: ReferenceFailure) : ReferenceImport
}

/** Why a photo or video was not imported (plan T-036). */
enum class ReferenceFailure {
    /** The file could not be read, or is no photo or video the device can decode. */
    NOT_USABLE,

    /** The device has no space left. */
    NO_SPACE,

    /** Any other write error, or the project is gone. */
    SAVE_FAILED,
}
