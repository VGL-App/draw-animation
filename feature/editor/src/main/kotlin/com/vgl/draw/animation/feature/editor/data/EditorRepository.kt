package com.vgl.draw.animation.feature.editor.data

import android.graphics.Bitmap
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import com.vgl.draw.animation.feature.editor.drawing.PatchCodec

/**
 * What the drawing screen reads of a saved project and writes into it, and the "first stroke" mark of the device (spec
 * editor, KB-1, KB-2, KB-16). The screen writes only the cells drawn on, and only through
 * `ProjectRepository.saveCells`, which checks that the project is still there.
 *
 * It also packs the pixels the steps of the history keep ([PatchCodec]; spec editor, KB-11): in memory only, never
 * into a project.
 */
interface EditorRepository : PatchCodec {
    /** The project, or null when it cannot be opened: missing, unreadable, or saved by a newer version of the app. */
    suspend fun open(id: ProjectId): Project?

    /**
     * Frame [frameIndex] of [project] in memory, at the size of the project's canvas, with its background. The cell of
     * a layer is the PNG in [edited] when there is one, the saved cell otherwise; a cell that is no image is an empty
     * cell. Throws [java.io.IOException] when the project files cannot be read.
     */
    suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent

    /**
     * The PNG of every layer of [frame] drawn on since it was read. The marks of [frame] stay as they are. Throws
     * [java.io.IOException] when a PNG cannot be made.
     */
    suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray>

    /**
     * The PNG of [images], the copies [FrameContent.takeEdited] made of the open frame. Every image is recycled, also
     * when packing fails. Throws [java.io.IOException] when a PNG cannot be made.
     */
    suspend fun pack(images: Map<LayerId, Bitmap>): Map<LayerId, ByteArray>

    /**
     * Writes the PNG [cells], by frame and layer, into project [id]. Never throws. When the outcome is not
     * [SaveOutcome.SAVED] the caller keeps its cells and calls again with all of them.
     */
    suspend fun saveCells(id: ProjectId, cells: Map<FrameId, Map<LayerId, ByteArray>>): SaveOutcome

    /** Draws the thumbnail of project [id] again from its saved cells. Never throws. */
    suspend fun updateThumbnail(id: ProjectId)

    /** Whether a first stroke was already drawn on this device. */
    suspend fun firstStrokeDrawn(): Boolean

    /** Remembers that a stroke was drawn on this device; false when that could not be written. */
    suspend fun markFirstStrokeDrawn(): Boolean
}

/** How [EditorRepository.saveCells] ended. */
enum class SaveOutcome {
    SAVED,

    /** The device has no space left. */
    NO_SPACE,

    /** Any other write error. */
    FAILED,

    /** The project was deleted or can no longer be read: nothing was written, and nothing will be. */
    GONE,
}
