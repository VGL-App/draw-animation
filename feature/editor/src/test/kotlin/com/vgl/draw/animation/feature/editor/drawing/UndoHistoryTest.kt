package com.vgl.draw.animation.feature.editor.drawing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The order of the steps that can be undone and redone (plan T-021, section 4; spec editor, KB-11). */
class UndoHistoryTest {
    @Test
    fun pushUndoRedo_movesStepBetweenSides() {
        val history = UndoHistory<String>(limit = 50)
        history.push("a")
        history.push("b")
        assertEquals("b", history.peekUndo())

        history.undone()
        assertEquals("a", history.peekUndo())
        assertEquals("b", history.peekRedo())

        history.redone()
        assertEquals("b", history.peekUndo())
        assertNull(history.peekRedo())
    }

    @Test
    fun pushAfterUndo_dropsRedo() {
        val history = UndoHistory<String>(limit = 50)
        history.push("a")
        history.push("b")
        history.undone()
        // Control: the step taken back can be redone.
        assertTrue(history.canRedo)

        history.push("c")
        assertFalse(history.canRedo)
        assertEquals("c", history.peekUndo())
        history.undone()
        assertEquals("a", history.peekUndo())
    }

    @Test
    fun limit_dropsOldest() {
        val history = UndoHistory<Int>(limit = 50)
        (1..51).forEach { history.push(it) }

        val undone = mutableListOf<Int>()
        while (history.canUndo) {
            undone += checkNotNull(history.peekUndo())
            history.undone()
        }
        // Step 1, the oldest, is gone.
        assertEquals((51 downTo 2).toList(), undone)
        assertFalse(history.canUndo)
    }

    @Test
    fun empty_nothingToUndoOrRedo() {
        val history = UndoHistory<String>(limit = 50)
        assertNull(history.peekUndo())
        assertNull(history.peekRedo())
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        // Nothing of this throws on an empty history.
        history.undone()
        history.redone()
        history.dropUndo()
        history.dropRedo()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)

        // Control: one step, and there is something to undo.
        history.push("a")
        assertTrue(history.canUndo)
    }

    @Test
    fun drop_removesTopOfOneSideOnly() {
        val history = UndoHistory<String>(limit = 50)
        history.push("a")
        history.push("b")
        history.push("c")
        history.undone()
        // Control: one step on the redo side, two on the undo side.
        assertEquals("c", history.peekRedo())
        assertEquals("b", history.peekUndo())

        history.dropUndo()
        assertEquals("a", history.peekUndo())
        assertEquals("c", history.peekRedo())

        history.dropRedo()
        assertFalse(history.canRedo)
        assertEquals("a", history.peekUndo())
    }

    @Test
    fun clear_emptiesBothSides() {
        val history = UndoHistory<String>(limit = 50)
        history.push("a")
        history.push("b")
        history.undone()
        // Control: both sides hold a step.
        assertTrue(history.canUndo)
        assertTrue(history.canRedo)

        history.clear()
        assertFalse(history.canUndo)
        assertFalse(history.canRedo)
    }
}
