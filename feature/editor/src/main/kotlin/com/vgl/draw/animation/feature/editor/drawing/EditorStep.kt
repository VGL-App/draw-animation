package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Project

/**
 * One thing the user did on the drawing screen that can be undone and redone (spec editor, KB-11). Every tool that
 * changes the drawing registers its own kind of step in the history.
 *
 * A step only changes sides in the history after it was applied. What has to wait ([prepare], [pack]) is apart from
 * what applies ([undo], [redo]), so applying runs on the main thread without a suspension, after the open frame was
 * checked once more.
 */
interface EditorStep {
    /** The frame that has to be open for the step to apply; null for a step of the whole project. */
    val frameId: FrameId?

    /** A short name for the logs, such as `stroke`; never ids, names or what was drawn. */
    val label: String

    /** Gets ready to [undo]: unpacks what was packed. False when that cannot be read any more. */
    suspend fun prepare(codec: PatchCodec): Boolean = true

    /**
     * Gets ready to [redo]: unpacks what redo puts back, for a step that cannot draw itself again. False when that
     * cannot be read any more. Nothing to do for a step that redraws.
     */
    suspend fun prepareRedo(codec: PatchCodec): Boolean = true

    /** Takes the step back on [frame], the open one. False, and nothing changes, when [frame] has nothing of it. */
    fun undo(frame: FrameContent?): Boolean

    /** Does the step again on [frame], the open one, after [undo]. False, and nothing changes, as for [undo]. */
    fun redo(frame: FrameContent?): Boolean

    /** Packs what the step keeps in memory, off the main thread; again after each [prepare]. */
    suspend fun pack(codec: PatchCodec) {}

    /**
     * The project once the step was undone ([undo] true) or redone on [project]: the same project for a step that
     * only changes pixels. A step of the whole project ([frameId] null) changes it here.
     */
    fun projectAfter(project: Project, undo: Boolean): Project = project
}

/** Packs the pixels a step keeps, so many steps fit in memory. Nothing of it is ever written into a project. */
interface PatchCodec {
    /** The pixels of [image], packed without loss. [image] is left as it is. */
    suspend fun packPatch(image: Bitmap): ByteArray

    /** The image [packPatch] was given, or null when [bytes] cannot be read. */
    suspend fun unpackPatch(bytes: ByteArray): Bitmap?
}
