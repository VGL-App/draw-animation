package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.PointF
import android.graphics.Rect
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId

// Empty frame of plan T-062, step 3: every function gives a default value.

/** The three ways a drag of the selection changes it, chosen on the selection bar (spec editor, KB-5). */
enum class SelectionMode { MOVE, RESIZE, ROTATE }

/** Where a finger lands on a selection: inside its box, or on one of its four corners. */
enum class SelectionGrip { INSIDE, CORNER }

/**
 * Where the pixels of a selection are drawn, from where they were lifted: moved by ([dx], [dy]) pixels of the canvas,
 * [scale]d and turned by [degrees] around their middle, and mirrored left to right when [flipped].
 */
data class SelectionTransform(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scale: Float = 1f,
    val degrees: Float = 0f,
    val flipped: Boolean = false,
)

/** The pixels lifted from the cell of [layerId] on frame [frameId], inside the lasso (plan T-062, section 3.1). */
class FloatingSelection internal constructor(
    val frameId: FrameId,
    val layerId: LayerId,
    val source: Rect,
    @Suppress("unused") private val pixels: Bitmap,
    @Suppress("unused") private var under: Bitmap?,
    underRect: Rect,
) {
    var transform: SelectionTransform = SelectionTransform()
        private set

    /** The pixels of the cell [under] stands for. */
    var underRect: Rect = underRect
        private set

    /** Maps the pixels as lifted onto the canvas at [t]. */
    fun matrix(@Suppress("UNUSED_PARAMETER") t: SelectionTransform = transform): Matrix = Matrix()

    /** The middle of the pixels on the canvas at [t]. */
    fun center(@Suppress("UNUSED_PARAMETER") t: SelectionTransform = transform): PointF = PointF()

    /** The four corners of the box at [t]. */
    fun corners(@Suppress("UNUSED_PARAMETER") t: SelectionTransform = transform): FloatArray = FloatArray(CORNERS * 2)

    /** The pixels of a canvas [width] x [height] the pixels cover at [t]. */
    @Suppress("UNUSED_PARAMETER")
    fun covered(t: SelectionTransform, width: Int, height: Int): Rect = Rect()

    /** What a finger at ([x], [y]) of the canvas touches. */
    @Suppress("UNUSED_PARAMETER")
    fun hit(x: Float, y: Float, slop: Float): SelectionGrip? = null

    /** Draws the pixels at [t] into [canvas]. */
    @Suppress("UNUSED_PARAMETER")
    fun drawPixels(canvas: Canvas, t: SelectionTransform = transform) {}

    /** Draws what the cell would show with the pixels at [t]. */
    @Suppress("UNUSED_PARAMETER")
    fun drawPreview(canvas: Canvas, t: SelectionTransform) {}

    internal companion object {
        private const val CORNERS = 4
    }
}

/** Lifts what the cell of [layerId] shows inside [lasso]. */
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
fun FrameContent.liftSelection(layerId: LayerId, lasso: List<PointF>): FloatingSelection? = null

/** What a change of a selection did to its cell. */
sealed interface SelectionChange {
    /** Pixels changed: [step] takes them back. */
    data class Changed(val step: PatchStep) : SelectionChange

    /** Nothing changed: memory was too short. */
    data object NoMemory : SelectionChange

    /** Nothing to change. */
    data object Unchanged : SelectionChange
}

/** Draws [selection] at [to] in its cell, in one step named [label]. */
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
fun FrameContent.moveSelection(selection: FloatingSelection, to: SelectionTransform, label: String): SelectionChange =
    SelectionChange.Unchanged

/** Leaves the pixels where they are and lifts a copy of them [COPY_OFFSET_PX] lower right, in one step. */
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
fun FrameContent.copySelection(selection: FloatingSelection, label: String): SelectionChange = SelectionChange.Unchanged

/** Takes the pixels away, in one step. */
@Suppress("UNUSED_PARAMETER", "UnusedReceiverParameter")
fun FrameContent.deleteSelection(selection: FloatingSelection, label: String): SelectionChange =
    SelectionChange.Unchanged

/** The transform of a drag from [from] to [to] that started on a selection at [start]. */
@Suppress("UNUSED_PARAMETER")
fun dragTransform(
    start: SelectionTransform,
    center: PointF,
    mode: SelectionMode,
    from: PointF,
    to: PointF,
): SelectionTransform = start

/** How far right and down "Duplicate" puts the copy, in pixels of the canvas. */
const val COPY_OFFSET_PX = 16f
