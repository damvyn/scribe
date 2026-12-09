package com.damvyn.scribe.pages

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class QuadTest {
    private fun pts(vararg v: Float) = v.toList().chunked(2).map { Pt(it[0], it[1]) }

    // A tilted page roughly in the middle of the photo.
    private val tilted = pts(0.2f, 0.15f, 0.8f, 0.2f, 0.75f, 0.85f, 0.15f, 0.8f)

    @Test
    fun ordersCornersWhateverTheInputOrder() {
        val expected = Quad(tilted[0], tilted[1], tilted[2], tilted[3])
        assertEquals(expected, orderCorners(tilted))
        assertEquals(expected, orderCorners(tilted.reversed()))
        assertEquals(expected, orderCorners(listOf(tilted[2], tilted[0], tilted[3], tilted[1])))
    }

    @Test
    fun orderCornersNeedsFourDistinctCorners() {
        assertNull(orderCorners(tilted.take(3)))
        assertNull(orderCorners(pts(0.1f, 0.1f, 0.1f, 0.1f, 0.9f, 0.9f, 0.9f, 0.9f)))
    }

    @Test
    fun areaOfFullImageAndHalf() {
        assertEquals(1f, Quad.FULL.area(), 1e-6f)
        val half = Quad(Pt(0f, 0f), Pt(1f, 0f), Pt(1f, 0.5f), Pt(0f, 0.5f))
        assertEquals(0.5f, half.area(), 1e-6f)
    }

    @Test
    fun convexity() {
        assertTrue(Quad.FULL.isConvex())
        // Bottom-right corner pulled inside: an arrow shape, not a page.
        val dented = Quad(Pt(0f, 0f), Pt(1f, 0f), Pt(0.3f, 0.3f), Pt(0f, 1f))
        assertFalse(dented.isConvex())
    }

    @Test
    fun picksLargestValidPage() {
        val small = pts(0.4f, 0.4f, 0.6f, 0.4f, 0.6f, 0.6f, 0.4f, 0.6f)  // 4% of the photo
        val big = tilted
        val best = pickBestQuad(listOf(small, big))
        assertEquals(orderCorners(big), best)
    }

    @Test
    fun ignoresTinyShapesAndThePhotoBorder() {
        val tiny = pts(0.4f, 0.4f, 0.5f, 0.4f, 0.5f, 0.5f, 0.4f, 0.5f)
        val border = pts(0f, 0f, 1f, 0f, 1f, 1f, 0f, 1f)
        assertNull(pickBestQuad(listOf(tiny, border)))
    }

    @Test
    fun ignoresNonConvexAndWrongPointCounts() {
        val arrow = pts(0f, 0f, 1f, 0f, 0.3f, 0.3f, 0f, 1f)
        val triangle = pts(0f, 0f, 1f, 0f, 0f, 1f)
        assertNull(pickBestQuad(listOf(arrow, triangle)))
    }

    @Test
    fun outputSizeUsesLongerOppositeEdges() {
        // A4-ish page covering 50% x 70% of a 2000x3000 photo, slightly narrower at the bottom.
        val q = Quad(Pt(0.25f, 0.15f), Pt(0.75f, 0.15f), Pt(0.7f, 0.85f), Pt(0.3f, 0.85f))
        val (w, h) = outputSize(q, 2000, 3000)
        assertEquals(1000, w)              // top edge: 0.5 * 2000
        // Slanted sides: hypot(0.05 * 2000, 0.7 * 3000) ≈ 2102.4
        assertEquals(2102, h)
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val q = orderCorners(tilted)!!
        assertEquals(q, Quad.decode(q.encode()))
        assertNull(Quad.decode(""))
        assertNull(Quad.decode("1,2,3"))
    }

    @Test
    fun withCornerReplacesOnlyThatCorner() {
        val moved = Quad.FULL.withCorner(2, Pt(0.9f, 0.8f))
        assertEquals(Pt(0.9f, 0.8f), moved.br)
        assertEquals(Quad.FULL.tl, moved.tl)
        assertEquals(Quad.FULL, Quad.FULL.withCorner(7, Pt(0f, 0f)))
    }

    @Test
    fun paperOnDarkTableIsAccepted() {
        assertTrue(isPaperOnBackground(area = 0.6f, insideMean = 210.0, outsideMean = 90.0))
    }

    @Test
    fun boxInsideAFlatScanIsRejected() {
        // A table or frame on white paper: white all around it.
        assertFalse(isPaperOnBackground(area = 0.7f, insideMean = 235.0, outsideMean = 240.0))
        // Slightly darker border region, still not a real background.
        assertFalse(isPaperOnBackground(area = 0.7f, insideMean = 230.0, outsideMean = 215.0))
    }

    @Test
    fun outlineAlmostTheWholeImageIsRejected() {
        assertFalse(isPaperOnBackground(area = 0.95f, insideMean = 220.0, outsideMean = 60.0))
    }
}
