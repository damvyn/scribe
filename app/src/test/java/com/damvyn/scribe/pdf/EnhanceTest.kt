package com.damvyn.scribe.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnhanceTest {
    /** [count] pixels of one RGB colour, interleaved. */
    private fun fill(count: Int, r: Int, g: Int, b: Int) =
        ByteArray(count * 3) { i -> (when (i % 3) { 0 -> r; 1 -> g; else -> b }).toByte() }

    private fun ByteArray.px(i: Int) = Triple(this[i * 3].toInt() and 0xFF, this[i * 3 + 1].toInt() and 0xFF, this[i * 3 + 2].toInt() and 0xFF)

    /** A page: [ink] pixels of an ink colour, the rest paper, everything lit by [paper]. */
    private fun page(paper: Triple<Int, Int, Int>, ink: Triple<Int, Int, Int>, inkCount: Int, total: Int = 1000): Pair<ByteArray, ByteArray> {
        val rgb = fill(total, paper.first, paper.second, paper.third)
        for (i in 0 until inkCount) {
            rgb[i * 3] = ink.first.toByte(); rgb[i * 3 + 1] = ink.second.toByte(); rgb[i * 3 + 2] = ink.third.toByte()
        }
        return rgb to fill(total, paper.first, paper.second, paper.third)
    }

    @Test
    fun yellowishShadowedPaperBecomesWhite() {
        val (rgb, paper) = page(paper = Triple(170, 160, 120), ink = Triple(40, 40, 40), inkCount = 100)
        val out = colorAgainstPaper(rgb, paper)
        assertEquals(Triple(255, 255, 255), out.px(500))
    }

    @Test
    fun darkInkBecomesBlack() {
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(60, 60, 60), inkCount = 100)
        assertEquals(Triple(0, 0, 0), colorAgainstPaper(rgb, paper).px(0))
    }

    @Test
    fun colouredInkKeepsItsHue() {
        val (rgb, paper) = page(paper = Triple(220, 220, 220), ink = Triple(200, 40, 40), inkCount = 100)
        val (r, g, b) = colorAgainstPaper(rgb, paper).px(0)
        assertTrue("red stays strong: $r", r > 200)
        assertTrue("green and blue drop: $g $b", g < 40 && b < 40)
    }

    @Test
    fun nearlyBlankPageIsNotStretchedIntoDirt() {
        // Paper grain only (97% of the paper's brightness), no ink: must stay white, not grey.
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(194, 194, 194), inkCount = 500)
        assertEquals(Triple(255, 255, 255), colorAgainstPaper(rgb, paper).px(0))
    }

    @Test
    fun midGreyGetsMoreContrastButStaysGrey() {
        // 3% black text sets the black point; a mid-grey area (a photo, a shaded box) stays in between.
        val total = 1000
        val (rgb, paper) = page(paper = Triple(200, 200, 200), ink = Triple(40, 40, 40), inkCount = 30, total = total)
        for (i in 30 until 130) { rgb[i * 3] = 120; rgb[i * 3 + 1] = 120; rgb[i * 3 + 2] = 120 }
        val (v, _, _) = colorAgainstPaper(rgb, paper).px(50)
        assertTrue("grey stays grey: $v", v in 60..200)
    }

    @Test
    fun emptyInputGivesEmptyOutput() {
        assertEquals(0, colorAgainstPaper(ByteArray(0), ByteArray(0)).size)
    }
}
