package com.damvyn.scribe.ui.save

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZoomTest {
    private val w = 1000f

    /** Where a point of the unzoomed view ends up on screen, sideways. */
    private fun Zoom.screenX(px: Float) = w / 2 + (px - w / 2) * scale + x

    @Test
    fun pinchKeepsThePointUnderTheFingers() {
        val z = Zoom().pinch(2f, cx = 300f, panX = 0f, w = w)
        assertEquals(2f, z.scale, 1e-4f)
        assertEquals(300f, z.screenX(300f), 1e-3f)
    }

    @Test
    fun scaleStaysBetweenPageWidthAndMax() {
        assertEquals(1f, Zoom().pinch(0.3f, 500f, 0f, w).scale, 1e-6f)
        assertEquals(Zoom.MAX_SCALE, Zoom().pinch(20f, 500f, 0f, w).scale, 1e-6f)
    }

    @Test
    fun cannotDragEmptySpaceIntoView() {
        assertEquals(w / 2, Zoom(2f).pan(5000f, w).x, 1e-3f)
        assertEquals(-w / 2, Zoom(2f).pan(-5000f, w).x, 1e-3f)
        // At page width there is nothing to drag sideways.
        assertEquals(Zoom(), Zoom().pan(300f, w))
    }

    @Test
    fun doubleTapZoomsInOnThePointAndBackOut() {
        val zin = Zoom().toggle(250f, w)
        assertTrue(zin.zoomed)
        assertEquals(250f, zin.screenX(250f), 1e-3f)
        assertFalse(zin.toggle(250f, w).zoomed)
    }

    @Test
    fun zoomKeepsTheSpotOnTheSamePage() {
        // Page 2 starts 200 px above the view's top; fingers at 300 px (500 px into the page).
        // Zoom out 2.5× → 1×: that spot is now 200 px into page 2, so page 2 starts at y = 100.
        assertEquals(-100, scrollOffsetAfterZoom(1f / 2.5f, y = 300f, itemTop = -200f))
        // Zoom in 2×: the spot is 1000 px into the page; the view is 700 px into page 2.
        assertEquals(700, scrollOffsetAfterZoom(2f, y = 300f, itemTop = -200f))
        // Fingers moving down 50 px drag the page down with them.
        assertEquals(650, scrollOffsetAfterZoom(2f, y = 300f, itemTop = -200f, panY = 50f))
    }

    @Test
    fun buttonsActOnThePageTakingMostOfTheView() {
        // View 0..1000: page 1 shows 0..300, page 2 shows 300..1000.
        assertEquals(2, mostVisible(listOf(Triple(1, -900, 1200), Triple(2, 300, 1200)), 0, 1000))
        assertEquals(1, mostVisible(listOf(Triple(1, -300, 1200), Triple(2, 900, 1200)), 0, 1000))
        assertEquals(null, mostVisible(emptyList(), 0, 1000))
    }
}
