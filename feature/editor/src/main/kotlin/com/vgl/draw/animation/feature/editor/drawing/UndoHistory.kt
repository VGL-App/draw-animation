package com.vgl.draw.animation.feature.editor.drawing

/**
 * The steps that can be undone and redone, at most [limit] of them (spec editor, KB-11). It only keeps the order: whoever
 * applies a step tells the history afterwards, with [undone] or [redone], so a step that could not be applied stays
 * where it was. Step [limit] + 1 pushes the oldest one out.
 */
class UndoHistory<T : Any>(private val limit: Int) {
    private val undoSide = ArrayDeque<T>()
    private val redoSide = ArrayDeque<T>()

    val canUndo: Boolean get() = undoSide.isNotEmpty()
    val canRedo: Boolean get() = redoSide.isNotEmpty()

    /** A new step: nothing can be redone any more. */
    fun push(step: T) {
        redoSide.clear()
        undoSide.addLast(step)
        if (undoSide.size > limit) undoSide.removeFirst()
    }

    fun peekUndo(): T? = undoSide.lastOrNull()

    fun peekRedo(): T? = redoSide.lastOrNull()

    /** The step on top of the undo side was undone: it goes on top of the redo side. */
    fun undone() {
        undoSide.removeLastOrNull()?.let { redoSide.addLast(it) }
    }

    /** The step on top of the redo side was redone: it goes back on top of the undo side. */
    fun redone() {
        redoSide.removeLastOrNull()?.let { undoSide.addLast(it) }
    }

    fun dropUndo() {
        undoSide.removeLastOrNull()
    }

    fun dropRedo() {
        redoSide.removeLastOrNull()
    }

    fun clear() {
        undoSide.clear()
        redoSide.clear()
    }
}
