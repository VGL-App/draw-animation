package com.vgl.draw.animation.feature.editor

import android.database.MatrixCursor
import android.provider.OpenableColumns
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.vgl.draw.animation.feature.editor.data.OpenableInfo
import com.vgl.draw.animation.feature.editor.data.openableInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The name and the size of a picked file read from the cursor of its provider (plan T-032, review): by the names of
 * the columns, never by their place, since a provider may give them in another order or leave one out.
 */
@RunWith(AndroidJUnit4::class)
class OpenableInfoTest {
    @Test
    fun columnsInTheOrderAsked() {
        val cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        cursor.addRow(arrayOf<Any?>("Lofi beat.mp3", 4_096L))
        assertEquals(OpenableInfo("Lofi beat.mp3", 4_096L), openableInfo(cursor))
    }

    @Test
    fun columnsInAnotherOrder() {
        val cursor = MatrixCursor(arrayOf(OpenableColumns.SIZE, OpenableColumns.DISPLAY_NAME))
        cursor.addRow(arrayOf<Any?>(4_096L, "Lofi beat.mp3"))
        assertEquals(OpenableInfo("Lofi beat.mp3", 4_096L), openableInfo(cursor))
    }

    @Test
    fun sizeColumnMissing() {
        val cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME))
        cursor.addRow(arrayOf<Any?>("Lofi beat.mp3"))
        assertEquals(OpenableInfo("Lofi beat.mp3", null), openableInfo(cursor))
    }

    @Test
    fun nameColumnMissing_otherColumnFirst() {
        val cursor = MatrixCursor(arrayOf("_id", OpenableColumns.SIZE))
        cursor.addRow(arrayOf<Any?>(7L, 4_096L))
        assertEquals(OpenableInfo(null, 4_096L), openableInfo(cursor))
    }

    @Test
    fun nullValues_andNoRow() {
        val cursor = MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))
        cursor.addRow(arrayOf<Any?>(null, null))
        assertEquals(OpenableInfo(null, null), openableInfo(cursor))
        assertEquals(
            OpenableInfo(null, null),
            openableInfo(MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE))),
        )
    }
}
