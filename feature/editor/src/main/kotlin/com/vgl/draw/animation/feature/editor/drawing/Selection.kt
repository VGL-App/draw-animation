package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import com.vgl.draw.animation.core.project.model.FrameId
import com.vgl.draw.animation.core.project.model.LayerId
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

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

/**
 * The pixels lifted from the cell of [layerId] on frame [frameId], inside the lasso, from the rectangle [source] of the
 * canvas (plan T-062, section 3.1). The cell always shows what the user sees: the pixels are drawn into it at
 * [transform], over what was under them ([under], the cell without the pixels, inside [underRect]). Each change
 * ([moveSelection], [copySelection], [deleteSelection]) puts [under] back, draws the pixels at the new place and gives
 * one step of the history with the pixels before and after, as a shape's. The selection itself is never in the history
 * and never saved: ending it changes no pixel.
 *
 * The pixels are always drawn from [pixels], as lifted: turning or resizing many times does not blur them more.
 * [pixels] and [under] are never recycled: Compose may still draw a frame of the old ones once, as with the images
 * of [FrameContent]; the garbage collector takes them once nothing holds them.
 */
class FloatingSelection internal constructor(
    val frameId: FrameId,
    val layerId: LayerId,
    val source: Rect,
    private val pixels: Bitmap,
    private var under: Bitmap?,
    underRect: Rect,
) {
    var transform: SelectionTransform = SelectionTransform()
        private set

    /** The pixels of the cell [under] stands for: where the pixels are drawn now, cut to the canvas. */
    var underRect: Rect = underRect
        private set

    /** Maps the pixels as lifted (0, 0 at the top left of [source]) onto the canvas at [t]. */
    fun matrix(t: SelectionTransform = transform): Matrix = Matrix().apply {
        setTranslate(-source.width() / 2f, -source.height() / 2f)
        postScale(if (t.flipped) -t.scale else t.scale, t.scale)
        postRotate(t.degrees)
        postTranslate(source.exactCenterX() + t.dx, source.exactCenterY() + t.dy)
    }

    /** The middle of the pixels on the canvas at [t]. */
    fun center(t: SelectionTransform = transform): PointF =
        PointF(source.exactCenterX() + t.dx, source.exactCenterY() + t.dy)

    /** The four corners of the box at [t], x then y: top left, top right, bottom right, bottom left. */
    fun corners(t: SelectionTransform = transform): FloatArray {
        val w = source.width().toFloat()
        val h = source.height().toFloat()
        val points = floatArrayOf(0f, 0f, w, 0f, w, h, 0f, h)
        matrix(t).mapPoints(points)
        return points
    }

    /** The pixels of a canvas [width] x [height] the pixels cover at [t]: their box, rounded out by one pixel. */
    fun covered(t: SelectionTransform, width: Int, height: Int): Rect {
        val box = RectF(0f, 0f, source.width().toFloat(), source.height().toFloat())
        matrix(t).mapRect(box)
        val rect = Rect(
            floor(box.left).toInt() - 1,
            floor(box.top).toInt() - 1,
            ceil(box.right).toInt() + 1,
            ceil(box.bottom).toInt() + 1,
        )
        if (!rect.intersect(0, 0, width, height)) rect.setEmpty()
        return rect
    }

    /**
     * What a finger at ([x], [y]) of the canvas touches: a corner when within [slop] pixels of one, the box when inside
     * it or within [slop] of it, null otherwise.
     */
    fun hit(x: Float, y: Float, slop: Float): SelectionGrip? {
        val c = corners()
        for (i in 0 until CORNERS) {
            if (hypot(c[2 * i] - x, c[2 * i + 1] - y) <= slop) return SelectionGrip.CORNER
        }
        val inverse = Matrix()
        if (!matrix().invert(inverse)) return null
        val local = floatArrayOf(x, y)
        inverse.mapPoints(local)
        // The slop is in pixels of the canvas; inside the pixels as lifted it is divided by the scale.
        val inside = slop / transform.scale
        val inBox = local[0] in -inside..source.width() + inside && local[1] in -inside..source.height() + inside
        return if (inBox) SelectionGrip.INSIDE else null
    }

    /** Draws the pixels at [t] into [canvas], a canvas of the whole frame. */
    fun drawPixels(canvas: Canvas, t: SelectionTransform = transform) {
        canvas.drawBitmap(pixels, matrix(t), FILTER)
    }

    /**
     * Draws, into a layer of the canvas that holds the cell, what the cell would show with the pixels at [t]: the
     * cell under the pixels put back, then the pixels at [t]. Only on the screen, while a finger drags the selection.
     */
    fun drawPreview(canvas: Canvas, t: SelectionTransform) {
        val back = under
        if (back != null) canvas.drawBitmap(back, underRect.left.toFloat(), underRect.top.toFloat(), REPLACE)
        drawPixels(canvas, t)
    }

    /**
     * Puts the pixels at [to] into [cell] of a frame [width] x [height], or takes them away when [to] is null. With
     * [keepOld] the pixels drawn now stay in the cell (a copy). [copyArea] copies what is under the new place, the
     * patches use it too. False, and the cell is as before, when memory is too short.
     */
    internal fun place(
        cell: LayerCell,
        image: Bitmap,
        to: SelectionTransform?,
        keepOld: Boolean,
        width: Int,
        height: Int,
        copyArea: (Bitmap, Rect) -> Bitmap,
    ): Boolean {
        val canvas = Canvas(image)
        val oldUnder = under
        if (!keepOld && oldUnder != null) {
            canvas.drawBitmap(oldUnder, underRect.left.toFloat(), underRect.top.toFloat(), REPLACE)
        }
        val newRect = if (to == null) Rect() else covered(to, width, height)
        val newUnder = if (newRect.isEmpty) {
            null
        } else {
            try {
                copyArea(image, newRect)
            } catch (e: OutOfMemoryError) {
                // The pixels go back where they were: the cell is as it was before.
                if (!keepOld) drawPixels(canvas)
                return false
            }
        }
        if (to != null) drawPixels(canvas, to)
        cell.edited = true
        under = newUnder
        underRect = newRect
        if (to != null) transform = to
        return true
    }

    /** The selection is at [to] with no pixel drawn: it lies wholly beside the canvas there. */
    internal fun follow(to: SelectionTransform) {
        transform = to
    }

    internal companion object {
        private const val CORNERS = 4
        private val FILTER = Paint(Paint.FILTER_BITMAP_FLAG)
        private val REPLACE = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) }
    }
}

/**
 * Lifts what the cell of [layerId] shows inside [lasso], points of the canvas, closed from its last point to its
 * first: a selection whose pixels are drawn where they were, so the cell does not change. Null, and nothing changes,
 * when the lasso has fewer than 3 points or encloses less than 2 x 2 pixels of the canvas, or when the cell has nothing
 * inside it. Throws [OutOfMemoryError], and nothing changes, when memory is too short to copy it.
 */
fun FrameContent.liftSelection(layerId: LayerId, lasso: List<PointF>): FloatingSelection? {
    if (lasso.size < MIN_LASSO_POINTS) return null
    val cell = layers.firstOrNull { it.layerId == layerId } ?: return null
    val image = cell.bitmap ?: return null
    val path = Path()
    path.moveTo(lasso.first().x, lasso.first().y)
    lasso.drop(1).forEach { path.lineTo(it.x, it.y) }
    path.close()
    val bounds = RectF()
    path.computeBounds(bounds, true)
    val source = Rect(
        floor(bounds.left).toInt(),
        floor(bounds.top).toInt(),
        ceil(bounds.right).toInt(),
        ceil(bounds.bottom).toInt(),
    )
    if (!source.intersect(0, 0, width, height) || source.width() < 2 || source.height() < 2) return null
    // The lasso as a hard mask, the same pixels in and out for both images: together they are the cell exactly.
    path.offset(-source.left.toFloat(), -source.top.toFloat())
    // Without memory these throw OutOfMemoryError to the caller, who says so: not the same as nothing to lift.
    val region = copyArea(image, source)
    val pixels = Bitmap.createBitmap(source.width(), source.height(), Bitmap.Config.ARGB_8888)
    val under = region.copy(Bitmap.Config.ARGB_8888, true) ?: throw OutOfMemoryError("no copy of the selection")
    Canvas(pixels).apply {
        drawPath(path, Paint().apply { style = Paint.Style.FILL })
        drawBitmap(region, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN) })
    }
    if (region !== image) region.recycle()
    if (!pixels.hasInk()) return null
    Canvas(under).drawPath(
        path,
        Paint().apply {
            style = Paint.Style.FILL
            xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
        },
    )
    return FloatingSelection(frameId, layerId, Rect(source), pixels, under, Rect(source))
}

/** What a change of a selection did to its cell. */
sealed interface SelectionChange {
    /** Pixels changed: [step] takes them back. */
    data class Changed(val step: PatchStep) : SelectionChange

    /** Nothing changed: memory was too short. */
    data object NoMemory : SelectionChange

    /** Nothing to change: the selection is wholly beside the canvas, before and after, or its cell is gone. */
    data object Unchanged : SelectionChange
}

/** Draws [selection] at [to] in its cell, in one step named [label]: moved, resized, turned or flipped. */
fun FrameContent.moveSelection(selection: FloatingSelection, to: SelectionTransform, label: String): SelectionChange =
    changeSelection(selection, to, keepOld = false, label)

/** Leaves the pixels where they are and lifts a copy of them [COPY_OFFSET_PX] lower right, in one step. */
fun FrameContent.copySelection(selection: FloatingSelection, label: String): SelectionChange {
    val t = selection.transform
    return changeSelection(selection, t.copy(dx = t.dx + COPY_OFFSET_PX, dy = t.dy + COPY_OFFSET_PX), true, label)
}

/** Takes the pixels away: the cell shows what was under them, in one step. The selection is over. */
fun FrameContent.deleteSelection(selection: FloatingSelection, label: String): SelectionChange =
    changeSelection(selection, null, keepOld = false, label)

private fun FrameContent.changeSelection(
    selection: FloatingSelection,
    to: SelectionTransform?,
    keepOld: Boolean,
    label: String,
): SelectionChange {
    if (selection.frameId != frameId) return SelectionChange.Unchanged
    val cell = layers.firstOrNull { it.layerId == selection.layerId } ?: return SelectionChange.Unchanged
    val image = cell.bitmap ?: return SelectionChange.Unchanged
    val area = Rect()
    if (!keepOld) area.union(selection.underRect)
    if (to != null) area.union(selection.covered(to, width, height))
    if (area.isEmpty) {
        // Wholly beside the canvas, before and after: no pixel to change, but the selection follows the finger.
        if (to != null) selection.follow(to)
        return SelectionChange.Unchanged
    }
    val before = CellPatch.capture(cell, area, copyArea)
    if (!selection.place(cell, image, to, keepOld, width, height, copyArea)) return SelectionChange.NoMemory
    val after = CellPatch.capture(cell, area, copyArea)
    return SelectionChange.Changed(PatchStep(frameId, selection.layerId, label, before, after))
}

/**
 * The transform of a drag from [from] to [to], points of the canvas, that started on a selection at [start] whose
 * middle is [center]: moved by the drag, resized by how much farther from the middle the finger went, or turned by the
 * angle the finger went around the middle.
 */
fun dragTransform(
    start: SelectionTransform,
    center: PointF,
    mode: SelectionMode,
    from: PointF,
    to: PointF,
): SelectionTransform = when (mode) {
    SelectionMode.MOVE -> {
        val dx = start.dx + to.x - from.x
        val dy = start.dy + to.y - from.y
        // Neither resized nor turned, the pixels stay on whole pixels: a hard line keeps its hard edge.
        val whole = start.scale == 1f && start.degrees == 0f
        start.copy(dx = if (whole) dx.roundToInt().toFloat() else dx, dy = if (whole) dy.roundToInt().toFloat() else dy)
    }
    SelectionMode.RESIZE -> {
        val away = hypot(from.x - center.x, from.y - center.y)
        val factor = if (away < 1f) 1f else hypot(to.x - center.x, to.y - center.y) / away
        start.copy(scale = (start.scale * factor).coerceIn(MIN_SCALE, MAX_SCALE))
    }
    SelectionMode.ROTATE -> {
        val turn = atan2(to.y - center.y, to.x - center.x) - atan2(from.y - center.y, from.x - center.x)
        start.copy(degrees = (start.degrees + Math.toDegrees(turn.toDouble()).toFloat()) % FULL_TURN)
    }
}

private fun Bitmap.hasInk(): Boolean {
    val row = IntArray(width)
    for (y in 0 until height) {
        getPixels(row, 0, width, 0, y, width, 1)
        if (row.any { it ushr ALPHA_SHIFT != 0 }) return true
    }
    return false
}

/** How far right and down "Duplicate" puts the copy, in pixels of the canvas. */
const val COPY_OFFSET_PX = 16f
private const val MIN_LASSO_POINTS = 3
private const val MIN_SCALE = 0.05f
private const val MAX_SCALE = 20f
private const val FULL_TURN = 360f
private const val ALPHA_SHIFT = 24
