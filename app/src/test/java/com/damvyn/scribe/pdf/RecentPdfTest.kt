package com.damvyn.scribe.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecentPdfTest {
    private fun pdf(n: Int) = RecentPdf("content://media/external/downloads/$n", "Scan_$n.pdf", n, n * 1000L, 1_700_000_000_000 + n)

    @Test
    fun roundTrip() {
        val list = listOf(pdf(1), pdf(2))
        assertEquals(list, RecentPdf.decodeAll(RecentPdf.encodeAll(list)))
    }

    @Test
    fun tabsAndNewlinesInNamesDontBreakTheList() {
        val odd = pdf(1).copy(name = "a\tb\nc.pdf")
        val back = RecentPdf.decodeAll(RecentPdf.encodeAll(listOf(odd, pdf(2))))
        assertEquals(2, back.size)
        assertEquals("a b c.pdf", back[0].name)
    }

    @Test
    fun brokenLinesAreSkipped() {
        assertNull(RecentPdf.decode("only\ttwo"))
        assertNull(RecentPdf.decode("uri\tname\tnot-a-number\t1\t2"))
        assertEquals(emptyList<RecentPdf>(), RecentPdf.decodeAll(null))
    }

    @Test
    fun addPutsNewestFirstWithoutDuplicatesAndCaps() {
        var list = emptyList<RecentPdf>()
        for (i in 1..40) list = RecentPdf.add(list, pdf(i))
        assertEquals(RecentPdf.MAX, list.size)
        assertEquals(pdf(40), list.first())
        list = RecentPdf.add(list, pdf(35).copy(name = "renamed.pdf"))
        assertEquals("renamed.pdf", list.first().name)
        assertEquals(1, list.count { it.uri == pdf(35).uri })
    }

    @Test
    fun justNowIsTheFirstMinute() {
        val pdf = pdf(1)
        assertEquals(true, pdf.savedJustNow(pdf.savedAt + 59_000))
        assertEquals(false, pdf.savedJustNow(pdf.savedAt + 60_000))
        assertEquals(false, pdf.savedJustNow(pdf.savedAt - 1_000)) // clock moved back: not "just now"
    }

    @Test
    fun renameKeepsPlaceAndOtherEntries() {
        val list = listOf(pdf(1), pdf(2), pdf(3))
        val out = RecentPdf.renamed(list, pdf(2).uri, "content://new/2", "Invoice.pdf")
        assertEquals(listOf(pdf(1).uri, "content://new/2", pdf(3).uri), out.map { it.uri })
        assertEquals("Invoice.pdf", out[1].name)
        assertEquals(pdf(2).pages, out[1].pages)
        assertEquals(list, RecentPdf.renamed(list, "content://missing", "x", "y.pdf"))
    }
}
