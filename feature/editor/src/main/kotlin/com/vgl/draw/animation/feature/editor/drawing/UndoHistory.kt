package com.vgl.draw.animation.feature.editor.drawing

/**
 * The steps that can be undone and redone, at most [limit] of them (spec editor, KB-11). It only keeps the order: whoever
 * applies a step tells the history afterwards, with [undone] or [redone], so a step that could not be applied stays
 * where it was.
 */
class UndoHistory<T : Any>(private val limit: Int) {
    val canUndo: Boolean get() = false
    val canRedo: Boolean get() = false

    /** A new step: nothing can be redone any more. */
    fun push(step: T) = Unit

    fun peekUndo(): T? = null

    fun peekRedo(): T? = null

    /** The step on top of the undo side was undone: it goes on top of the redo side. */
    fun undone() = Unit

    /** The step on top of the redo side was redone: it goes back on top of the undo side. */
    fun redone() = Unit

    fun dropUndo() = Unit

    fun dropRedo() = Unit

    fun clear() = Unit
}
