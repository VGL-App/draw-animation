package com.vgl.draw.animation.feature.editor.drawing

import com.vgl.draw.animation.core.project.model.CameraKey
import com.vgl.draw.animation.core.project.model.Frame
import com.vgl.draw.animation.core.project.model.FrameId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** The pure changes of the list of frames (plan T-030, section 4; spec editor, KB-9). */
class TimelineEditsTest {
    private fun id(n: Int) = FrameId("00000000-0000-0000-0001-%012d".format(n))

    private fun frames(count: Int) = (1..count).map { Frame(id(it)) }

    private fun List<Frame>.ids() = map { it.id }

    private val newId = FrameId("00000000-0000-0000-0009-000000000001")

    @Test
    fun insertBlank_putsNewFrameAfterCurrent() {
        val (a, b, c) = frames(3)
        val result = insertBlank(listOf(a, b, c), currentIndex = 1, newId = newId)
        assertEquals(listOf(a.id, b.id, newId, c.id), result.ids())
        assertEquals(Frame(newId), result[2])
    }

    @Test
    fun insertBlank_atLastFrame_appends() {
        val list = frames(3)
        assertEquals(list.ids() + newId, insertBlank(list, currentIndex = 2, newId = newId).ids())
    }

    @Test
    fun insertCopies_afterIndex_keepsOrder() {
        val list = frames(4)
        val copies = listOf(Frame(id(91)), Frame(id(92)))
        assertEquals(
            listOf(id(1), id(2), id(91), id(92), id(3), id(4)),
            insertCopies(list, afterIndex = 1, copies = copies).ids(),
        )
        assertEquals(list.ids() + copies.ids(), insertCopies(list, afterIndex = 3, copies = copies).ids())
    }

    @Test
    fun removeFrames_removesThem() {
        val list = frames(6)
        assertEquals(listOf(id(1), id(2), id(5), id(6)), removeFrames(list, setOf(id(3), id(4))).ids())
    }

    @Test
    fun removeFrames_all_keepsList() {
        val list = frames(3)
        assertEquals(list, removeFrames(list, list.ids().toSet()))
        // Control: one less than all of them goes.
        assertEquals(listOf(id(3)), removeFrames(list, setOf(id(1), id(2))).ids())
    }

    @Test
    fun copyOf_keepsHoldAndCamera_newId() {
        val key = CameraKey(panX = 0.1f, panY = 0.2f, zoom = 1.5f, rotationDegrees = 30f)
        val source = Frame(id(1), hold = 3, cameraKey = key)
        val copy = copyOf(source, newId)
        assertEquals(Frame(newId, hold = 3, cameraKey = key), copy)
        assertNotEquals(source.id, copy.id)
    }

    @Test
    fun rangeBetween_eitherWay() {
        assertEquals(2..5, rangeBetween(2, 5))
        assertEquals(2..5, rangeBetween(5, 2))
        assertEquals(4..4, rangeBetween(4, 4))
    }

    @Test
    fun selectionLabel_contiguous_isRange() {
        assertEquals(FrameSelectionLabel.Range(3, 6), selectionLabel(setOf(2, 3, 4, 5)))
        assertEquals(FrameSelectionLabel.Range(1, 2), selectionLabel(setOf(0, 1)))
    }

    /** One frame is no range: "1 frame selected", never "Frames 3 to 3 selected". */
    @Test
    fun selectionLabel_oneFrame_isCount() {
        assertEquals(FrameSelectionLabel.Count(1), selectionLabel(setOf(2)))
    }

    @Test
    fun selectionLabel_gaps_isCount() {
        assertEquals(FrameSelectionLabel.Count(2), selectionLabel(setOf(1, 3)))
        assertEquals(FrameSelectionLabel.Count(4), selectionLabel(setOf(0, 1, 2, 7)))
    }

    @Test
    fun indexAfterRemove_currentKept_movesIndex() {
        // Frame 6 (index 5) open, frames 3 and 4 removed: it is index 3 now.
        assertEquals(3, indexAfterRemove(frames(6), setOf(id(3), id(4)), oldCurrentId = id(6)))
        // Control: a frame before the ones removed keeps its index.
        assertEquals(1, indexAfterRemove(frames(6), setOf(id(3), id(4)), oldCurrentId = id(2)))
    }

    @Test
    fun indexAfterRemove_currentRemoved_takesFrameBefore() {
        // Frame 3 (index 2) open and removed with frame 4: frame 2 (index 1), right before them, is current.
        assertEquals(1, indexAfterRemove(frames(6), setOf(id(3), id(4)), oldCurrentId = id(3)))
    }

    @Test
    fun indexAfterRemove_firstRemoved_takesFirst() {
        assertEquals(0, indexAfterRemove(frames(6), setOf(id(1), id(2)), oldCurrentId = id(2)))
    }
}
