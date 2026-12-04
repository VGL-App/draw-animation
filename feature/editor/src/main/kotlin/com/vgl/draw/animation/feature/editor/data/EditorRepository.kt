package com.vgl.draw.animation.feature.editor.data

import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.feature.editor.drawing.FrameContent

/**
 * What the drawing screen reads of a saved project, and the "first stroke" mark of the device (spec editor, KB-1,
 * KB-2). Nothing is written into the project by this version: saving comes with T-020.
 */
interface EditorRepository {
    /** The project, or null when it cannot be opened: missing, unreadable, or saved by a newer version of the app. */
    suspend fun open(id: ProjectId): Project?

    /**
     * Frame [frameIndex] of [project] in memory, at the size of the project's canvas, with its background. The cell of
     * a layer is the PNG in [edited] when there is one, the saved cell otherwise; a cell that is no image is an empty
     * cell. Throws [java.io.IOException] when the project files cannot be read.
     */
    suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent

    /** The PNG of every layer of [frame] drawn on since it was read. The marks of [frame] stay as they are. */
    suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray>

    /** Whether a first stroke was already drawn on this device. */
    suspend fun firstStrokeDrawn(): Boolean

    /** Remembers that a stroke was drawn on this device; false when that could not be written. */
    suspend fun markFirstStrokeDrawn(): Boolean
}
