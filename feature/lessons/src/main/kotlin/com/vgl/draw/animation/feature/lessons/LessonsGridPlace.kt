package com.vgl.draw.animation.feature.lessons

import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.filterNotNull

/**
 * Where the user left the lesson grid: the key of the first item and how far it is scrolled off. It changes only when
 * the grid moves without being laid out anew, as in a scroll: a screen built again has no ad cells and no space for the
 * bottom bar in its first frames, so its cards form other rows and its end is higher (plan T-051).
 */
internal class LessonsGridPlace(
    var group: String? = null,
    var key: String? = null,
    var offset: Int = 0,
    /** The first item that is no ad, for a grid without the ad cell of [key]. */
    var contentKey: String? = null,
) {
    fun record(entries: List<LessonsGridEntry>, position: GridPosition) {
        key = entries[position.index].key
        offset = position.offset
        contentKey = entries.drop(position.index).firstOrNull { it !is LessonsGridEntry.Ad }?.key
    }

    /** Takes [state] back to this place among [entries]; to the top when another group is shown. */
    fun restore(state: LazyGridState, entries: List<LessonsGridEntry>, group: String?) {
        if (this.group != group) {
            this.group = group
            if (key != null) state.requestScrollToItem(0)
            key = null
            contentKey = null
            offset = 0
            return
        }
        // Under the user's finger the grid follows its first item by itself.
        if (key == null || state.isScrollInProgress) return
        val exact = entries.indexOfFirst { it.key == key }
        val index = if (exact >= 0) exact else entries.indexOfFirst { it.key == contentKey }
        if (index >= 0) state.requestScrollToItem(index, if (exact >= 0) offset else 0)
    }

    companion object {
        val Saver: Saver<LessonsGridPlace, Any> = listSaver(
            save = { listOf(it.group, it.key, it.offset, it.contentKey) },
            restore = { LessonsGridPlace(it[0] as String?, it[1] as String?, it[2] as Int, it[3] as String?) },
        )
    }
}

/** [height] is the height of the grid itself. */
internal data class GridPosition(val index: Int, val offset: Int, val height: Int)

/** The position of the grid once it is laid out with [entries], [columns] and [endPx] after them; null before. */
private fun LazyGridState.positionIn(entries: List<LessonsGridEntry>, columns: Int, endPx: Int): GridPosition? {
    val index = firstVisibleItemIndex
    val info = layoutInfo
    val first = info.visibleItemsInfo.firstOrNull { it.index == index } ?: return null
    if (info.totalItemsCount != entries.size || info.maxSpan != columns) return null
    if (info.afterContentPadding != endPx) return null
    if (first.key != entries.getOrNull(index)?.key) return null
    return GridPosition(index, firstVisibleItemScrollOffset, info.viewportSize.height)
}

/**
 * Keeps [state] at [place] each time the items, the columns or the padding [end] after the items change, and records in
 * [place] where the user scrolls.
 */
@Composable
internal fun KeepLessonsGridPlace(
    state: LazyGridState,
    entries: List<LessonsGridEntry>,
    columns: Int,
    end: Dp,
    group: String?,
    place: LessonsGridPlace,
) {
    val endPx = with(LocalDensity.current) { end.roundToPx() }
    // In composition: the grid is measured at the place in this same frame.
    remember(state, entries, columns, endPx, group) {
        place.restore(state, entries, group)
        place
    }
    LaunchedEffect(state, entries, columns, endPx, group) {
        var start: GridPosition? = null
        var moved = false
        snapshotFlow { state.positionIn(entries, columns, endPx) }.filterNotNull().collect { now ->
            // Another height of the grid, as when the app's navigation bar goes, moves its end: no scroll either.
            if (start == null || (now.height != start?.height && !state.isScrollInProgress)) {
                start = now
                moved = false
            }
            // The first position is the layout's own answer to the place asked for, not a scroll.
            if (now != start || state.isScrollInProgress) moved = true
            if (moved || place.key == null) place.record(entries, now)
        }
    }
}
