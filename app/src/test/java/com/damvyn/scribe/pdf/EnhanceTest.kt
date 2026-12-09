package com.damvyn.scribe.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceTest {
    /** [count] pixels of one RGB colour, interleaved. */
    private fun fill(count: Int, r: Int, g: Int, b: Int) =
        ByteArray(count * 3) { i -> (when (i % 3) { 0 -> r; 1 -> g; else -> b }).toByte() }

    private fun ByteArray.px(i: Int) = Triple(this[i * 3].toInt() and 0xFF, this[i * 3 + 1].toInt() and 0xFF, this[i * 3 + 2].toInt() and 0xFF)

    private fun ByteArray.set(i: Int, c: Triple<Int, Int, Int>) {
        this[i * 3] = c.first.toByte(); this[i * 3 + 1] = c.second.toByte(); this[i * 3 + 2] = c.third.toByte()
    }

    /** A page: the first [inkCount] pixels in an ink colour, the rest paper, everything lit by [paper]. */
    private fun page(paper: Triple<Int, Int, Int>, ink: Triple<Int, Int, Int>, inkCount: Int, total: Int = 1000): Pair<ByteArray, ByteArray> {
        val rgb = fill(total, paper.first, paper.second, paper.third)
        for (i in 0 until inkCount) rgb.set(i, ink)
        return rgb to fill(total, paper.first, paper.second, paper.third)
    }

    /** The whole filter without sharpening. */
    private fun enhance(rgb: ByteArray, paper: ByteArray, strength: Float = ENHANCE_DEFAULT_STRENGTH): ByteArray {
        val t = toneAgainstPaper(rgb, paper, strength)
        return withLuma(t.rgb, t.luma)
    }

    @Test
    fun yellowishShadowedPaperBecomesWhite() {
        val (rgb, paper) = page(paper = Triple(170, 160, 120), ink = Triple(40, 40, 40), inkCount = 100)
        assertEquals(Triple(255, 255, 255), enhance(rgb, paper).px(500))
    }

    @Test
    fun darkInkBecomesBlack() {
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(60, 60, 60), inkCount = 100)
        assertEquals(Triple(0, 0, 0), enhance(rgb, paper).px(0))
    }

    @Test
    fun colouredInkKeepsItsHue() {
        val (rgb, paper) = page(paper = Triple(220, 220, 220), ink = Triple(40, 40, 40), inkCount = 50)
        for (i in 50 until 150) rgb.set(i, Triple(200, 60, 60))
        val (r, g, b) = enhance(rgb, paper).px(100)
        assertTrue("still clearly red: $r $g $b", r > 2 * g && r > 2 * b && r > 100)
    }

    @Test
    fun showThroughFromTheBackOfThePageTurnsWhite() {
        // Text from the other side of thin paper: 92% of the paper's brightness. Real text sets the black point.
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(40, 40, 40), inkCount = 50)
        for (i in 50 until 250) rgb.set(i, Triple(184, 184, 184))
        assertEquals(Triple(255, 255, 255), enhance(rgb, paper).px(100))
    }

    @Test
    fun nearlyBlankPageIsNotStretchedIntoDirt() {
        // Paper grain only (97% of the paper's brightness), no ink: must stay white, not grey.
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(194, 194, 194), inkCount = 500)
        assertEquals(Triple(255, 255, 255), enhance(rgb, paper).px(0))
    }

    @Test
    fun midGreyGetsDarkerButStaysGrey() {
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(40, 40, 40), inkCount = 30)
        for (i in 30 until 130) rgb.set(i, Triple(120, 120, 120))
        val (v, _, _) = enhance(rgb, paper).px(50)
        assertTrue("grey stays grey: $v", v in 30..150)
    }

    @Test
    fun strongerMeansMoreWhiteAndDarkerStrokes() {
        assertTrue(enhanceWhite(1f) < enhanceWhite(0f))
        assertTrue(enhanceGamma(1f) > enhanceGamma(0f))
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(40, 40, 40), inkCount = 30)
        for (i in 30 until 130) rgb.set(i, Triple(120, 120, 120))
        val gentle = enhance(rgb, paper, 0f).px(50).first
        val strong = enhance(rgb, paper, 1f).px(50).first
        assertTrue("$strong < $gentle", strong < gentle)
    }

    @Test
    fun sharpeningBoostsEdgesButLeavesGrainAlone() {
        val luma = byteArrayOf(100, 200.toByte(), 150.toByte())
        val blurred = byteArrayOf(120, 190.toByte(), 150.toByte())
        val out = sharpenEdges(luma, blurred, 1f)
        assertTrue("edge darker: ${out[0]}", (out[0].toInt() and 0xFF) < 100)
        assertEquals(212, out[1].toInt() and 0xFF)
        assertEquals(150, out[2].toInt() and 0xFF)
        assertArrayEquals(luma, sharpenEdges(luma, blurred, 0f))
        // A small difference (paper grain, show-through) is left as it is.
        val grain = sharpenEdges(byteArrayOf(200.toByte()), byteArrayOf(195.toByte()), 1f)
        assertEquals(200, grain[0].toInt() and 0xFF)
    }

    @Test
    fun withLumaKeepsTheColourRatio() {
        val (r, g, b) = withLuma(byteArrayOf(200.toByte(), 100, 50), byteArrayOf(60)).px(0)
        assertEquals(2.0, r.toDouble() / g, 0.1)
        assertEquals(2.0, g.toDouble() / b, 0.2)
        assertEquals(Triple(90, 90, 90), withLuma(byteArrayOf(0, 0, 0), byteArrayOf(90)).px(0))
    }

    @Test
    fun emptyInputGivesEmptyOutput() {
        assertEquals(0, toneAgainstPaper(ByteArray(0), ByteArray(0)).rgb.size)
    }
}
