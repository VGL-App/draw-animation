package com.vgl.draw.animation.feature.editor.drawing

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PointF
import android.graphics.Rect
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.core.designsystem.theme.ProjectBackgroundColors
import com.vgl.draw.animation.core.project.render.FrameBackground
import com.vgl.draw.animation.feature.editor.sampleFrameId
import com.vgl.draw.animation.feature.editor.sampleLayerId
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.GraphicsMode

/**
 * Lifting a selection and changing it, on real bitmaps (plan T-062, section 4; spec editor, KB-5): a frame of 200 x 200
 * with one layer. Square A (red, 40..60) is the one lifted; square B (blue, 140..160) is beside it and must never
 * change unless the selection goes over it.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SelectionTest {
    private var copyFails = false
    private val layer = sampleLayerId(1)
    private val frame = FrameContent(
        frameId = sampleFrameId(1),
        width = SIDE,
        height = SIDE,
        background = FrameBackground.Solid(ProjectBackgroundColors.WHITE),
        layers = listOf(LayerCell(layer, visible = true, bitmap = null)),
        copyArea = { image, rect ->
            if (copyFails) throw OutOfMemoryError("no memory in this test")
            CellPatch.copyForUndo(image, rect)
        },
    )
    private val cell get() = frame.layers.single()

    private fun paint(rect: Rect, color: Int) {
        val image = cell.bitmap ?: Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888).also { cell.bitmap = it }
        Canvas(image).drawRect(rect, Paint().apply { this.color = color })
    }

    private fun pixels(): IntArray {
        val image = checkNotNull(cell.bitmap)
        return IntArray(SIDE * SIDE).also { image.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
    }

    private fun pixel(x: Int, y: Int): Int = checkNotNull(cell.bitmap).getPixel(x, y)

    /** The box of the red pixels, as left, top, right, bottom (inclusive). */
    private fun redBox(): IntArray {
        var left = SIDE
        var top = SIDE
        var right = -1
        var bottom = -1
        for (y in 0 until SIDE) {
            for (x in 0 until SIDE) {
                val p = pixel(x, y)
                if (Color.alpha(p) > HALF && Color.red(p) > HALF) {
                    left = minOf(left, x)
                    top = minOf(top, y)
                    right = maxOf(right, x)
                    bottom = maxOf(bottom, y)
                }
            }
        }
        return intArrayOf(left, top, right, bottom)
    }

    private fun square(left: Float, top: Float, right: Float, bottom: Float) =
        listOf(PointF(left, top), PointF(right, top), PointF(right, bottom), PointF(left, bottom))

    /** Lifts [lasso]; the test stops here, with an assertion, when nothing was lifted. */
    private fun lift(lasso: List<PointF>): FloatingSelection {
        val selection = frame.liftSelection(layer, lasso)
        assertNotNull("lifted", selection)
        return selection!!
    }

    /** The step of a change that changed pixels; the test stops with an assertion otherwise. */
    private fun changed(change: SelectionChange): PatchStep {
        assertTrue("expected a change of pixels, was $change", change is SelectionChange.Changed)
        return (change as SelectionChange.Changed).step
    }

    private fun drawAB() {
        paint(Rect(40, 40, 60, 60), RED)
        paint(Rect(140, 140, 160, 160), BLUE)
    }

    @Test
    fun lift_keepsCell_takesOnlyPixelsInsideLasso() {
        drawAB()
        val before = pixels()
        // A triangle around A that leaves B outside.
        val selection = lift(listOf(PointF(30f, 30f), PointF(100f, 30f), PointF(30f, 100f)))
        assertEquals(Rect(30, 30, 100, 100), selection.source)
        assertArrayEquals("lifting changes no pixel of the cell", before, pixels())
        val lifted = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        selection.drawPixels(Canvas(lifted))
        val ink = IntArray(SIDE * SIDE).also { lifted.getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }
        assertEquals("only the 400 pixels of A", 400, ink.count { Color.alpha(it) != 0 })
        assertEquals(RED, lifted.getPixel(50, 50))
    }

    @Test
    fun lift_emptyArea_returnsNull_control() {
        drawAB()
        assertNull("nothing drawn inside", frame.liftSelection(layer, square(70f, 70f, 120f, 120f)))
        assertNull("fewer than 3 points", frame.liftSelection(layer, listOf(PointF(30f, 30f), PointF(70f, 70f))))
        assertNotNull("control: the same size around A", frame.liftSelection(layer, square(30f, 30f, 80f, 80f)))
    }

    @Test
    fun move_onlySelectionMoves_undoRedoExact() {
        drawAB()
        val original = pixels()
        val selection = lift(square(30f, 30f, 70f, 70f))
        val step = changed(frame.moveSelection(selection, SelectionTransform(dx = 60f), "select_move"))
        assertEquals(RED, pixel(110, 50))
        assertEquals("the old place is empty", 0, Color.alpha(pixel(50, 50)))
        assertEquals("B stays", BLUE, pixel(150, 150))
        val moved = pixels()
        assertTrue(cell.edited)
        assertTrue(step.undo(frame))
        assertArrayEquals("undo gives back every pixel", original, pixels())
        assertTrue(step.redo(frame))
        assertArrayEquals("redo gives back every pixel", moved, pixels())
    }

    /** A drag ends between pixels: a move alone stays on whole pixels, so the edges stay hard (review of the plan). */
    @Test
    fun fractionalDrag_move_edgesStayHard() {
        drawAB()
        val selection = lift(square(30f, 30f, 70f, 70f))
        val to = dragTransform(
            selection.transform,
            selection.center(),
            SelectionMode.MOVE,
            PointF(50f, 50f),
            PointF(110.4f, 50.3f),
        )
        changed(frame.moveSelection(selection, to, "select_move"))
        assertEquals("the left edge, whole", RED, pixel(100, 40))
        assertEquals("the right edge, whole", RED, pixel(119, 59))
        assertEquals("nothing half beside it", 0, Color.alpha(pixel(120, 50)))
        assertEquals(0, Color.alpha(pixel(99, 50)))
    }

    @Test
    fun moveOverOtherDrawing_thenAway_otherDrawingStays() {
        drawAB()
        val selection = lift(square(30f, 30f, 70f, 70f))
        changed(frame.moveSelection(selection, SelectionTransform(dx = 100f, dy = 100f), "select_move"))
        assertEquals("A lies over B", RED, pixel(150, 150))
        changed(frame.moveSelection(selection, SelectionTransform(dx = 100f, dy = 0f), "select_move"))
        assertEquals("B is back once A left", BLUE, pixel(150, 150))
        assertEquals(RED, pixel(150, 50))
    }

    @Test
    fun resize2_boxDoubles_middleKept() {
        drawAB()
        val selection = lift(square(40f, 40f, 60f, 60f))
        changed(frame.moveSelection(selection, SelectionTransform(scale = 2f), "select_resize"))
        val box = redBox()
        assertTrue("box ${box.toList()}", box.zip(intArrayOf(30, 30, 69, 69)).all { (a, b) -> abs(a - b) <= 1 })
    }

    /** The pixels are drawn from what was lifted each time: back where they were, they are exact again. */
    @Test
    fun resizeThenBack_pixelsExact() {
        drawAB()
        val original = pixels()
        val selection = lift(square(30f, 30f, 70f, 70f))
        changed(frame.moveSelection(selection, SelectionTransform(scale = 0.5f), "select_resize"))
        assertFalse("half the size changed pixels", original.contentEquals(pixels()))
        changed(frame.moveSelection(selection, SelectionTransform(), "select_resize"))
        assertArrayEquals("every pixel as before", original, pixels())
    }

    @Test
    fun rotate90_wideBecomesTall() {
        paint(Rect(60, 95, 100, 105), RED)
        val selection = lift(square(60f, 95f, 100f, 105f))
        changed(frame.moveSelection(selection, SelectionTransform(degrees = 90f), "select_rotate"))
        val box = redBox()
        val width = box[2] - box[0] + 1
        val height = box[3] - box[1] + 1
        assertTrue("10 x 40, was $width x $height", abs(width - 10) <= 1 && abs(height - 40) <= 1)
    }

    @Test
    fun flip_mirrorsLeftToRight() {
        paint(Rect(40, 40, 50, 60), RED)
        paint(Rect(50, 40, 60, 60), GREEN)
        val selection = lift(square(40f, 40f, 60f, 60f))
        changed(frame.moveSelection(selection, SelectionTransform(flipped = true), "select_flip"))
        assertEquals(GREEN, pixel(45, 50))
        assertEquals(RED, pixel(55, 50))
    }

    @Test
    fun copy_keepsOriginal_copyMovesAlone() {
        drawAB()
        val selection = lift(square(40f, 40f, 60f, 60f))
        changed(frame.copySelection(selection, "select_copy"))
        assertEquals("the original stays", RED, pixel(45, 45))
        assertEquals("the copy, 16 px lower right", RED, pixel(70, 70))
        assertEquals(16f, selection.transform.dx)
        changed(frame.moveSelection(selection, SelectionTransform(dx = 16f, dy = 96f), "select_move"))
        assertEquals("the original still stays", RED, pixel(45, 45))
        assertEquals("the copy left", 0, Color.alpha(pixel(70, 70)))
        assertEquals(RED, pixel(60, 150))
    }

    @Test
    fun delete_removesOnlySelection() {
        drawAB()
        val selection = lift(square(30f, 30f, 70f, 70f))
        changed(frame.deleteSelection(selection, "select_delete"))
        assertEquals(0, Color.alpha(pixel(50, 50)))
        assertEquals(BLUE, pixel(150, 150))
        assertTrue(selection.underRect.isEmpty)
    }

    /** Wholly beside the canvas, a change has no pixel to change: no step, and no "no memory" either. */
    @Test
    fun besideCanvas_nothingToChange_unchanged() {
        drawAB()
        val selection = lift(square(30f, 30f, 70f, 70f))
        changed(frame.moveSelection(selection, SelectionTransform(dx = 500f), "select_move"))
        assertEquals("A left the canvas", 0, Color.alpha(pixel(50, 50)))
        val away = SelectionTransform(dx = 600f)
        assertEquals(SelectionChange.Unchanged, frame.moveSelection(selection, away, "select_move"))
        assertEquals("the selection still follows", away, selection.transform)
        assertEquals(SelectionChange.Unchanged, frame.deleteSelection(selection, "select_delete"))
    }

    @Test
    fun noMemory_changesNothing() {
        drawAB()
        val selection = lift(square(30f, 30f, 70f, 70f))
        val before = pixels()
        copyFails = true
        assertEquals(
            SelectionChange.NoMemory,
            frame.moveSelection(selection, SelectionTransform(dx = 60f), "select_move"),
        )
        assertArrayEquals(before, pixels())
        assertEquals(SelectionTransform(), selection.transform)
        var thrown = false
        try {
            frame.liftSelection(layer, square(130f, 130f, 170f, 170f))
        } catch (e: OutOfMemoryError) {
            thrown = true
        }
        assertTrue("no memory to lift: the caller is told", thrown)
    }

    @Test
    fun dragTransform_moveResizeRotate() {
        val center = PointF(100f, 100f)
        val start = SelectionTransform()
        val moved = dragTransform(start, center, SelectionMode.MOVE, PointF(110f, 100f), PointF(140f, 120f))
        assertEquals(SelectionTransform(dx = 30f, dy = 20f), moved)
        val resized = dragTransform(start, center, SelectionMode.RESIZE, PointF(110f, 100f), PointF(120f, 100f))
        assertEquals(2f, resized.scale, 0.001f)
        val turned = dragTransform(start, center, SelectionMode.ROTATE, PointF(110f, 100f), PointF(100f, 110f))
        assertEquals(90f, turned.degrees, 0.01f)
        // Resized, a move keeps its fraction: there is no whole pixel to keep.
        val scaled = SelectionTransform(scale = 2f)
        val fine = dragTransform(scaled, center, SelectionMode.MOVE, PointF(0f, 0f), PointF(10.4f, 0f))
        assertEquals(10.4f, fine.dx, 0.001f)
    }

    @Test
    fun hit_insideCornerOutside() {
        drawAB()
        val selection = lift(square(30f, 30f, 70f, 70f))
        assertEquals(SelectionGrip.INSIDE, selection.hit(50f, 50f, slop = 4f))
        assertEquals(SelectionGrip.CORNER, selection.hit(32f, 31f, slop = 4f))
        assertNull(selection.hit(150f, 150f, slop = 4f))
        assertFalse(selection.hit(50f, 50f, slop = 4f) == SelectionGrip.CORNER)
    }

    private companion object {
        const val SIDE = 200
        const val HALF = 128
        val RED = Color.RED
        val BLUE = Color.BLUE
        val GREEN = Color.GREEN
    }
}
