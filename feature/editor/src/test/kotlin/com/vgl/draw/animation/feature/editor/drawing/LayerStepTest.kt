package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.Layer
import com.vgl.draw.animation.core.project.model.LayerId
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.feature.editor.layerDropIndex
import com.vgl.draw.animation.feature.editor.sampleProject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * The layers of the frame in memory and the step of a layer added (plan T-027, section 4): a frame of 200 x 400 pixels
 * over a white background. NATIVE graphics: the cells are real bitmaps.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LayerStepTest {
    private val bottom = Layer(LayerId("00000000-0000-0000-0002-000000000001"), "Bottom", visible = true)
    private val top = Layer(LayerId("00000000-0000-0000-0002-000000000002"), "Top", visible = true)

    private fun filled(color: Int): Bitmap =
        Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

    private fun frame(): FrameContent = FrameContent(
        frameId = FrameId("00000000-0000-0000-0001-000000000001"),
        width = WIDTH,
        height = HEIGHT,
        background = FrameBackground.Solid(Color.WHITE),
        layers = listOf(LayerCell(bottom.id, true, filled(Color.RED)), LayerCell(top.id, true, filled(Color.BLUE))),
    )

    private fun FrameContent.colorAt100(): Int {
        val image = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        draw(Canvas(image), top.id, live = null)
        return image.getPixel(100, 100)
    }

    @Test
    fun arrange_drawsInNewOrder() {
        val frame = frame()
        assertEquals(Color.BLUE, frame.colorAt100())

        frame.arrange(listOf(top, bottom))
        assertEquals(Color.RED, frame.colorAt100())
    }

    @Test
    fun arrange_hidden_notDrawn() {
        val frame = frame()
        frame.arrange(listOf(bottom, top.copy(visible = false)))
        assertEquals(Color.RED, frame.colorAt100())
        assertFalse(frame.layers[1].visible)

        frame.arrange(listOf(bottom.copy(visible = false), top.copy(visible = false)))
        assertEquals(Color.WHITE, frame.colorAt100())
    }

    @Test
    fun arrange_addsEmptyCell_detachesMissing_keepsSameObjects() {
        val frame = frame()
        val bottomCell = frame.layers[0]
        val bottomImage = bottomCell.bitmap
        val topCell = frame.layers[1]
        val added = Layer(LayerId("00000000-0000-0000-0002-000000000003"), "New", visible = false)

        frame.arrange(listOf(bottom, added))

        assertEquals(listOf(bottom.id, added.id), frame.layers.map { it.layerId })
        assertSame(bottomCell, frame.layers[0])
        assertSame(bottomImage, frame.layers[0].bitmap)
        assertNull(frame.layers[1].bitmap)
        assertFalse(frame.layers[1].visible)
        // The cell of "Top", not drawn on since it was read, is not drawn but kept: it comes back as it is.
        assertEquals(3, frame.cells.size)
        frame.arrange(listOf(bottom, top))
        assertSame(topCell, frame.layers[1])
    }

    @Test
    fun arrange_editedCellDetached_savedThenBack() {
        val frame = frame()
        val topCell = frame.layers[1]
        topCell.edited = true

        frame.arrange(listOf(bottom))
        assertEquals(listOf(bottom.id), frame.layers.map { it.layerId })
        // Not drawn, still saved.
        assertEquals(Color.RED, frame.colorAt100())
        assertTrue(top.id in frame.takeEdited().keys)

        frame.arrange(listOf(bottom, top))
        assertSame(topCell, frame.layers[1])
        assertEquals(Color.BLUE, frame.colorAt100())
    }

    @Test
    fun addLayerStep_projectAfter() {
        val project = sampleProject(layerCount = 2)
        val (one, two) = project.layers
        val added = Layer(LayerId("00000000-0000-0000-0002-000000000009"), "Layer 3", visible = true)
        val withAdded = project.copy(layers = listOf(one, added, two))
        val step = AddLayerStep(added, index = 1, previousActive = one.id)

        assertEquals(listOf(one, two), step.projectAfter(withAdded, undo = true).layers)
        assertEquals(listOf(one, added, two), step.projectAfter(project, undo = false).layers)
        // An index past the end goes on top.
        val late = AddLayerStep(added, index = 9, previousActive = one.id)
        assertEquals(listOf(one, two, added), late.projectAfter(project, undo = false).layers)
        assertNull(step.frameId)
        assertTrue(step.undo(null))
        assertTrue(step.redo(null))
        assertEquals("layer_add", step.label)
    }

    @Test
    fun layerDropIndex_roundsToNearestRow() {
        assertEquals(1, layerDropIndex(0, 60f, 60f, 4))
        assertEquals(0, layerDropIndex(0, 29f, 60f, 4))
        assertEquals(1, layerDropIndex(0, 31f, 60f, 4))
        assertEquals(0, layerDropIndex(3, -200f, 60f, 4))
        assertEquals(3, layerDropIndex(0, 500f, 60f, 4))
    }

    private companion object {
        const val WIDTH = 200
        const val HEIGHT = 400
    }
}
