package com.damvyn.scribe.pdf

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class PdfFileNameTest {
    private val fallback = "Scan_2026-12-09.pdf"

    @Test
    fun defaultNameUsesIsoDate() {
        assertEquals("Scan_2026-12-09.pdf", defaultPdfFileName(LocalDate.of(2026, 12, 9)))
    }

    @Test
    fun addsPdfExtensionOnce() {
        assertEquals("Invoice.pdf", sanitizePdfFileName("Invoice", fallback))
        assertEquals("Invoice.pdf", sanitizePdfFileName("Invoice.pdf", fallback))
        assertEquals("Invoice.pdf", sanitizePdfFileName("Invoice.PDF", fallback))
    }

    @Test
    fun replacesForbiddenCharacters() {
        assertEquals("a_b_c_.pdf", sanitizePdfFileName("a/b:c?", fallback))
    }

    @Test
    fun trimsSpacesAndDots() {
        assertEquals("Lease.pdf", sanitizePdfFileName("  Lease.  ", fallback))
    }

    @Test
    fun blankInputFallsBack() {
        assertEquals(fallback, sanitizePdfFileName("   ", fallback))
        assertEquals(fallback, sanitizePdfFileName("...", fallback))
    }
}
