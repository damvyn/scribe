package com.damvyn.scribe.pdf

import com.damvyn.scribe.pages.PageList
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdjustTest {
    private fun ByteArray.u(i: Int) = this[i].toInt() and 0xFF

    @Test
    fun encodeRoundTrips() {
        val a = Adjust(enhance = false, strength = 0.2f, brightness = -0.5f, contrast = 0.75f, sharpness = 1f)
        assertEquals(a, Adjust.decode(a.encode()))
        assertEquals(Adjust(), Adjust.decode(Adjust().encode()))
    }

    @Test
    fun decodeRejectsBrokenTextAndClampsValues() {
        assertNull(Adjust.decode(""))
        assertNull(Adjust.decode("true,0.5"))
        assertNull(Adjust.decode("maybe,0.5,0,0,0.5"))
        assertNull(Adjust.decode("true,NaN,0,0,0.5"))
        assertEquals(Adjust(strength = 1f, brightness = -1f, contrast = 1f, sharpness = 0f), Adjust.decode("true,3,-5,9,-1"))
    }

    @Test
    fun neutralToneTableChangesNothing() {
        val table = toneTable(0f, 0f)
        for (v in 0..255) assertEquals(v, table.u(v))
    }

    @Test
    fun brightnessShiftsAndContrastSpreads() {
        assertTrue(toneTable(0.5f, 0f).u(100) > 100)
        assertTrue(toneTable(-0.5f, 0f).u(100) < 100)
        val more = toneTable(0f, 1f)
        assertTrue("dark gets darker", more.u(60) < 60)
        assertTrue("light gets lighter", more.u(200) > 200)
        val less = toneTable(0f, -1f)
        assertTrue(less.u(20) > 20 && less.u(230) < 230)
        assertEquals(0, toneTable(-1f, 1f).u(10))
        assertEquals(255, toneTable(1f, 1f).u(245))
    }

    @Test
    fun applyToneUsesTheTableForEveryByte() {
        val table = ByteArray(256) { (255 - it).toByte() }
        assertArrayEquals(byteArrayOf(255.toByte(), 0, 127), applyTone(byteArrayOf(0, 255.toByte(), 128.toByte()), table))
    }

    @Test
    fun pageAdjustmentsSurviveTheSavedPageList() {
        val own = Adjust(brightness = 0.3f)
        val list = PageList.of(listOf("a", "b")).let { it.adjust(it.pages[1].id, own) }
        val back = PageList.decode(list.encode())
        assertNull(back.pages[0].adjust)
        assertEquals(own, back.pages[1].adjust)
        // Lists saved by the previous version (no adjustments) still load.
        assertNull(PageList.decode(listOf("x\nx\n\n90")).pages[0].adjust)
    }

    @Test
    fun allPagesClearsEachPagesOwnAdjustments() {
        val list = PageList.of(listOf("a", "b")).let { it.adjust(it.pages[0].id, Adjust(contrast = 1f)) }
        assertTrue(list.clearAdjustments().pages.all { it.adjust == null })
    }

    @Test
    fun estimateFollowsEachPagesEnhance() {
        val options = PdfOptions(quality = Quality.Best)
        val mixed = estimateBytes(listOf(Adjust(), Adjust(enhance = false)), options)
        assertTrue(mixed < estimateBytes(2, options))
        assertTrue(mixed > estimateBytes(2, options.copy(adjust = Adjust(enhance = false))))
    }
}
