package com.vgl.draw.animation.feature.editor.data

import com.vgl.draw.animation.core.data.settings.DeviceSettingsRepository
import com.vgl.draw.animation.core.logging.AppLogger
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project
import com.vgl.draw.animation.core.project.model.ProjectId
import com.vgl.draw.animation.core.project.model.canvasSize
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.core.project.storage.ProjectReadResult
import com.vgl.draw.animation.core.project.storage.ProjectStore
import com.vgl.draw.animation.feature.editor.drawing.FrameContent
import javax.inject.Inject

/**
 * Reads through [ProjectStore] and never writes into a project: saving a project that was deleted meanwhile would
 * bring it back without its drawings (plan T-018, section 6); saving comes with T-020.
 */
@Suppress("unused")
internal class DefaultEditorRepository @Inject constructor(
    private val store: ProjectStore,
    private val settings: DeviceSettingsRepository,
    private val logger: AppLogger,
) : EditorRepository {
    override suspend fun open(id: ProjectId): Project? = (store.read(id) as? ProjectReadResult.Ok)?.project

    // Written after the tests (plan T-019, section 3.1).
    override suspend fun loadFrame(project: Project, frameIndex: Int, edited: Map<LayerId, ByteArray>): FrameContent {
        val size = canvasSize(project.aspectRatio, project.resolution)
        return FrameContent(
            frameId = project.frames[frameIndex].id,
            width = size.width,
            height = size.height,
            background = FrameBackground.Solid(0),
            layers = emptyList(),
        )
    }

    override suspend fun packEdited(frame: FrameContent): Map<LayerId, ByteArray> = emptyMap()

    override suspend fun firstStrokeDrawn(): Boolean = false

    override suspend fun markFirstStrokeDrawn(): Boolean = false
}
