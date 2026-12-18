package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.model.Project

/**
 * A layer added (spec editor, KB-6, KB-11): [layer] went in at [index] of the project's layers, bottom to top, while
 * [previousActive] was the layer chosen. A step of the whole project: it changes the project, not pixels, so it
 * applies whatever frame is open, even none. The cells of the layer stay with the frames ([FrameContent.arrange]).
 */
class AddLayerStep(val layer: Layer, val index: Int, val previousActive: LayerId) : EditorStep {
    override val frameId: FrameId? = null
    override val label: String = "layer_add"

    override fun undo(frame: FrameContent?): Boolean = true

    override fun redo(frame: FrameContent?): Boolean = true

    override fun projectAfter(project: Project, undo: Boolean): Project {
        val without = project.layers.filterNot { it.id == layer.id }
        if (undo) return project.copy(layers = without)
        val at = index.coerceIn(0, without.size)
        return project.copy(layers = without.take(at) + layer + without.drop(at))
    }
}
