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

    /** A [w]×[h] grey image filled with [bg], with a filled rectangle of [fill] and/or a rectangle outline. */
    private fun image(w: Int, h: Int, bg: Int, rect: IntArray? = null, fill: Int = 0, box: IntArray? = null): ByteArray {
        val img = ByteArray(w * h) { bg.toByte() }
        rect?.let { (x0, y0, x1, y1) -> for (y in y0 until y1) for (x in x0 until x1) img[y * w + x] = fill.toByte() }
        box?.let { (x0, y0, x1, y1) ->
            for (x in x0..x1) for (t in 0..2) { img[(y0 + t) * w + x] = 0; img[(y1 - t) * w + x] = 0 }
            for (y in y0..y1) for (t in 0..2) { img[y * w + x0 + t] = 0; img[y * w + x1 - t] = 0 }
        }
        return img
    }
    private fun quad(w: Int, h: Int, x0: Int, y0: Int, x1: Int, y1: Int) =
        Quad(Pt(x0f(x0, w), x0f(y0, h)), Pt(x0f(x1, w), x0f(y0, h)), Pt(x0f(x1, w), x0f(y1, h)), Pt(x0f(x0, w), x0f(y1, h)))
    private fun x0f(v: Int, size: Int) = v.toFloat() / size

    @Test
    fun paperOnDarkTableIsAccepted() {
        val img = image(400, 500, bg = 70, rect = intArrayOf(60, 50, 340, 450), fill = 220)
        val c = edgeContrasts(img, 400, 500, quad(400, 500, 60, 50, 340, 450), band = 8f)
        assertTrue(c.all { it != null && it > 100 })
        assertTrue(looksLikePaperEdges(c))
    }

    @Test
    fun boxInsideAPageFillingThePhotoIsRejected() {
        // White paper fills the photo, darker shadow in one corner region, a table box inside.
        val img = image(400, 500, bg = 230, rect = intArrayOf(0, 380, 120, 500), fill = 120, box = intArrayOf(40, 120, 360, 400))
        val c = edgeContrasts(img, 400, 500, quad(400, 500, 40, 120, 360, 400), band = 8f)
        assertFalse(looksLikePaperEdges(c))
    }

    @Test
    fun edgesBeyondThePhotoGiveNoEvidence() {
        val img = image(400, 500, bg = 220)
        val c = edgeContrasts(img, 400, 500, quad(400, 500, 0, 0, 399, 499), band = 8f)
        assertTrue(c.all { it == null })
        assertFalse(looksLikePaperEdges(c))
    }
}
