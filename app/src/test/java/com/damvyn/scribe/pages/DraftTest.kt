package com.damvyn.scribe.pages

import com.damvyn.scribe.pdf.Adjust
import com.damvyn.scribe.pdf.ColorMode
import com.damvyn.scribe.pdf.PageSize
import com.damvyn.scribe.pdf.PdfOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime

class DraftTest {
    private fun sample(): Draft {
        val pages = PageList.of(listOf("content://a/drafts/d1/p1.jpg", "content://a/drafts/d1/p2.jpg"))
            .update(1) { it.copy(uri = "content://a/drafts/d1/crop.jpg", corners = Quad.FULL, rotation = 90) }
            .adjust(2, Adjust(brightness = 0.25f))
        return Draft(
            id = "d1",
            name = "Scan_2026-12-10_14-05",
            updatedAt = 1_765_000_000_000,
            pages = pages,
            options = PdfOptions(PageSize.Letter, ColorMode.BlackWhite, margins = false, darkness = 0.5f, searchable = true),
            fileName = "Invoice",
        )
    }

    @Test
    fun roundTripsPagesOptionsAndNames() {
        val draft = sample()
        val back = Draft.decode("d1", draft.encode())!!
        assertEquals(draft.name, back.name)
        assertEquals(draft.updatedAt, back.updatedAt)
        assertEquals(draft.options, back.options)
        assertEquals(draft.fileName, back.fileName)
        assertEquals(draft.pages.encode(), back.pages.encode())
    }

    @Test
    fun noFileNameStaysNull() {
        assertNull(Draft.decode("d1", sample().copy(fileName = null).encode())!!.fileName)
    }

    @Test
    fun namesWithNewlinesStayOnOneLine() {
        val back = Draft.decode("d1", sample().copy(name = "a\nb", fileName = "c\r\nd").encode())!!
        assertEquals("a b", back.name)
        assertEquals("c  d", back.fileName)
        assertEquals(2, back.pages.size)
    }

    @Test
    fun notADraftOrBrokenLines() {
        assertNull(Draft.decode("d1", "hello"))
        assertNull(Draft.decode("d1", ""))
        val text = "scribe-draft 1\nname=X\nupdated=soon\npage=\nnonsense\noption.color=Purple"
        val back = Draft.decode("d1", text)!!
        assertEquals("X", back.name)
        assertEquals(0L, back.updatedAt)
        assertEquals(0, back.pages.size)
        assertEquals(PdfOptions().color, back.options.color)
    }

    @Test
    fun blankNameFallsBackToTheId() {
        assertEquals("d1", Draft.decode("d1", "scribe-draft 1\nname=")!!.name)
    }

    @Test
    fun defaultNameHasDateAndTime() {
        assertEquals("Scan_2026-12-10_09-05", Draft.defaultName(LocalDateTime.of(2026, 12, 10, 9, 5, 59)))
    }

    @Test
    fun cleanNameTrimsAndRejectsBlank() {
        assertEquals("Tax 2026", Draft.cleanName("  Tax 2026 \n"))
        assertNull(Draft.cleanName("   "))
        assertEquals(100, Draft.cleanName("x".repeat(500))!!.length)
    }

    @Test
    fun onlySafeIdsAreFolderNames() {
        assertTrue(Draft.isValidId("1765000000000_ab12"))
        assertFalse(Draft.isValidId(""))
        assertFalse(Draft.isValidId(".."))
        assertFalse(Draft.isValidId("a/b"))
        assertFalse(Draft.isValidId("x".repeat(65)))
    }
}
