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
    fun scrollKeepsThePointUnderTheFingersVertically() {
        // 600 px of document above the fingers, zoom 1× → 2×: that part is now 1200 px tall.
        assertEquals(600f, scrollToKeepPoint(1f, 2f, 600f), 1e-3f)
        assertEquals(-300f, scrollToKeepPoint(2f, 1f, 600f), 1e-3f)
        assertEquals(0f, scrollToKeepPoint(1.5f, 1.5f, 600f), 1e-6f)
    }
}
