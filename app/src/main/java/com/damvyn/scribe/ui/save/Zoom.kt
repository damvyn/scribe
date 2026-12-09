package com.damvyn.scribe.ui.save

import kotlin.math.roundToInt

/**
 * Zoom of the document preview, where pages are stacked top to bottom. [scale] 1 means a page is
 * as wide as the view. Up and down is ordinary scrolling (of the zoomed pages); [x] is the
 * sideways shift of the zoomed pages, in pixels, 0 = centered. Plain Kotlin for unit tests.
 */
data class Zoom(val scale: Float = 1f, val x: Float = 0f) {
    val zoomed: Boolean get() = scale > 1.01f

    /**
     * A pinch: zooms by [factor], keeping the point under the fingers ([cx]) in place sideways,
     * and moves sideways by [panX]. [w] is the view width.
     */
    fun pinch(factor: Float, cx: Float, panX: Float, w: Float): Zoom {
        val s = (scale * factor).coerceIn(1f, MAX_SCALE)
        val k = s / scale
        val dx = cx - w / 2
        return Zoom(s, dx - (dx - x) * k + panX).clamped(w)
    }

    /** One finger dragging sideways while zoomed in. */
    fun pan(dx: Float, w: Float): Zoom = copy(x = x + dx).clamped(w)

    /** Double-tap: zoom in on the tapped point, or back out to page width. */
    fun toggle(tapX: Float, w: Float): Zoom = if (zoomed) Zoom() else Zoom().pinch(DOUBLE_TAP_SCALE, tapX, 0f, w)

    /** Keeps the zoomed pages covering the view sideways: no empty space can be dragged in. */
    fun clamped(w: Float): Zoom {
        val max = w * (scale - 1) / 2
        return copy(x = x.coerceIn(-max, max))
    }

    companion object {
        const val MAX_SCALE = 5f
        const val DOUBLE_TAP_SCALE = 2.5f
    }
}

/**
 * Where the list should be scrolled after zooming by [factor] (new scale ÷ old scale), so the
 * spot under the fingers stays there. The list keeps its position as "item, pixels into it", so
 * this works on the item under the fingers: it starts at [itemTop] on screen, the fingers are at
 * [y] and moved down by [panY]. Returns the new scroll offset into that item (negative means the
 * item starts below the top of the view).
 */
fun scrollOffsetAfterZoom(factor: Float, y: Float, itemTop: Float, panY: Float = 0f): Int =
    ((y - itemTop) * factor - y - panY).roundToInt()

/**
 * Which page the page buttons act on: the one taking up the most of the view. [items] are
 * (index, top, height) of the visible pages; the view runs from [viewStart] to [viewEnd].
 */
fun mostVisible(items: List<Triple<Int, Int, Int>>, viewStart: Int, viewEnd: Int): Int? =
    items.maxByOrNull { (_, top, height) -> minOf(viewEnd, top + height) - maxOf(viewStart, top) }?.first
