package com.damvyn.scribe.ui.pages

import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.lazy.grid.LazyGridItemInfo
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset

/**
 * Long-press-and-drag reordering for a lazy grid (vertical or horizontal). Only the [movableCount]
 * items starting at index [firstMovable] can be dragged or swapped with, so items before or after
 * them (like "Add page" tiles) stay put. Indexes here are the grid's own item indexes.
 *
 * All positions are in the grid's layout-info space (the same space as LazyGridItemInfo.offset).
 */
@Stable
class GridReorderState internal constructor(
    val gridState: LazyGridState,
    private val movableCount: State<Int>,
    private val firstMovable: Int,
    private val onMove: State<(Int, Int) -> Unit>,
    private val edgePx: Float,
) {
    var draggingIndex by mutableStateOf<Int?>(null)
        private set
    private var pointer by mutableStateOf(Offset.Zero)
    private var grab = Offset.Zero

    /** How far the dragged item is drawn from its slot, so it follows the finger. */
    fun displacement(index: Int): Offset {
        if (index != draggingIndex) return Offset.Zero
        val info = itemInfo(index) ?: return Offset.Zero
        return pointer - grab - info.offset.toOffset()
    }

    /** [local] is the touch position inside the item. */
    internal fun start(index: Int, local: Offset): Boolean {
        val info = itemInfo(index) ?: return false
        if (!movable(index)) return false
        draggingIndex = index
        grab = local
        pointer = info.offset.toOffset() + local
        return true
    }

    internal fun drag(delta: Offset) {
        val from = draggingIndex ?: return
        pointer += delta
        autoScroll()
        val target = itemAt(pointer) ?: return
        if (target.index != from && movable(target.index)) {
            // Keep the grid from jumping when the first visible item moves.
            gridState.requestScrollToItem(gridState.firstVisibleItemIndex, gridState.firstVisibleItemScrollOffset)
            onMove.value(from, target.index)
            draggingIndex = target.index
        }
    }

    private fun movable(index: Int) = index >= firstMovable && index < firstMovable + movableCount.value

    internal fun end() {
        draggingIndex = null
    }

    /** Scrolls when the finger is near either end: up/down for a vertical grid, sideways for a horizontal one. */
    private fun autoScroll() {
        val info = gridState.layoutInfo
        val step = edgePx / 4
        val horizontal = info.orientation == Orientation.Horizontal
        val along = if (horizontal) pointer.x else pointer.y
        val moved = when {
            along < info.viewportStartOffset + edgePx -> gridState.dispatchRawDelta(-step)
            along > info.viewportEndOffset - edgePx -> gridState.dispatchRawDelta(step)
            else -> return
        }
        pointer += if (horizontal) Offset(moved, 0f) else Offset(0f, moved)
    }

    private fun itemInfo(index: Int): LazyGridItemInfo? =
        gridState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }

    private fun itemAt(p: Offset): LazyGridItemInfo? =
        gridState.layoutInfo.visibleItemsInfo.firstOrNull {
            p.x >= it.offset.x && p.x < it.offset.x + it.size.width &&
                p.y >= it.offset.y && p.y < it.offset.y + it.size.height
        }
}

@Composable
fun rememberGridReorderState(
    gridState: LazyGridState,
    movableCount: Int,
    firstMovable: Int = 0,
    onMove: (from: Int, to: Int) -> Unit,
): GridReorderState {
    val count = rememberUpdatedState(movableCount)
    val move = rememberUpdatedState(onMove)
    val edge = with(LocalDensity.current) { 64.dp.toPx() }
    return remember(gridState, firstMovable) { GridReorderState(gridState, count, firstMovable, move, edge) }
}

/**
 * Put this on each movable grid item (not on the grid): items get touch events before the
 * grid's own scrolling, so a long-press drag isn't taken over by scrolling.
 * [key] must stay the same when the item moves (use the item's stable key).
 */
fun Modifier.reorderableItem(
    state: GridReorderState,
    key: Any,
    currentIndex: () -> Int,
    onDragStarted: () -> Unit = {},
): Modifier = pointerInput(state, key) {
    detectDragGesturesAfterLongPress(
        onDragStart = { if (state.start(currentIndex(), it)) onDragStarted() },
        onDrag = { change, delta ->
            if (state.draggingIndex != null) {
                change.consume()
                state.drag(delta)
            }
        },
        onDragEnd = state::end,
        onDragCancel = state::end,
    )
}
