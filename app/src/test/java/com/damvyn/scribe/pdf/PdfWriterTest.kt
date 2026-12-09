package com.damvyn.scribe.pdf

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.InflaterInputStream

class PdfWriterTest {
    private fun place() = placeImage(PageSize.A4, 100, 141, margins = true)

    private fun writePdf(pages: Int): String {
        val out = ByteArrayOutputStream()
        val w = PdfWriter(out)
        repeat(pages) { i ->
            if (i % 2 == 0) {
                w.addPage(PdfImage.jpeg(byteArrayOf(-1, -40, 1, 2, 3, -1, -39), 100, 141), place())
            } else {
                w.addPage(PdfImage.bilevel(packBits(ByteArray(100 * 141) { -1 }, 100, 141), 100, 141), place())
            }
        }
        w.finish("Тест / test")
        return String(out.toByteArray(), Charsets.ISO_8859_1)
    }

    @Test
    fun headerAndTrailer() {
        val pdf = writePdf(2)
        assertTrue(pdf.startsWith("%PDF-1.4\n"))
        assertTrue(pdf.endsWith("%%EOF\n"))
        assertTrue(pdf.contains("/Count 2"))
        assertTrue(pdf.contains("/Root 1 0 R"))
    }

    @Test
    fun crossReferenceOffsetsPointAtTheirObjects() {
        val pdf = writePdf(3)
        val startxref = pdf.substringAfterLast("startxref\n").substringBefore("\n").toInt()
        assertTrue(pdf.startsWith("xref\n", startxref))
        val lines = pdf.substring(startxref).lines()
        val count = lines[1].split(" ")[1].toInt()
        // 3 pages × 3 objects + catalog + page tree + info + object 0.
        assertEquals(3 * 3 + 3 + 1, count)
        for (obj in 1 until count) {
            val offset = lines[2 + obj].substring(0, 10).toInt()
            assertTrue("object $obj at $offset", pdf.startsWith("$obj 0 obj\n", offset))
        }
    }

    @Test
    fun streamLengthsMatchTheirData() {
        val pdf = writePdf(2)
        Regex("""/Length (\d+) >>\nstream\n""").findAll(pdf).forEach { m ->
            val start = m.range.last + 1
            val len = m.groupValues[1].toInt()
            assertTrue(pdf.startsWith("\nendstream", start + len))
        }
    }

    @Test
    fun usesJpegForColorAndOneBitForBlackWhite() {
        val pdf = writePdf(2)
        assertTrue(pdf.contains("/ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode"))
        assertTrue(pdf.contains("/ColorSpace /DeviceGray /BitsPerComponent 1 /Filter /FlateDecode"))
    }

    @Test
    fun titleIsUtf16Hex() {
        assertEquals("<FEFF0041>", PdfWriter.utf16Hex("A"))
        assertTrue(writePdf(1).contains("/Title <FEFF0422"))  // "Т"
    }

    @Test
    fun numbersAlwaysUseADot() {
        val default = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY) // decimal comma
            assertEquals("595.28", PdfWriter.n(595.28f))
            assertEquals("12", PdfWriter.n(12f))
            assertEquals("0.5", PdfWriter.n(0.5f))
        } finally {
            java.util.Locale.setDefault(default)
        }
    }

    @Test(expected = IllegalStateException::class)
    fun emptyPdfIsRejected() {
        PdfWriter(ByteArrayOutputStream()).finish("x")
    }

    @Test
    fun packBitsPadsRowsAndMarksWhite() {
        // 10×2: row 0 all white, row 1 alternating black/white.
        val gray = ByteArray(20) { i -> if (i < 10 || i % 2 == 1) -1 else 0 }
        val packed = packBits(gray, 10, 2)
        assertEquals(4, packed.size) // 2 bytes per row
        assertArrayEquals(
            byteArrayOf(0xFF.toByte(), 0xC0.toByte(), 0x55, 0x40),
            packed,
        )
    }

    @Test
    fun bilevelDataInflatesBackToPackedBits() {
        val packed = packBits(ByteArray(64) { if (it % 3 == 0) 0 else -1 }, 8, 8)
        val image = PdfImage.bilevel(packed, 8, 8)
        val restored = InflaterInputStream(image.data.inputStream()).readBytes()
        assertArrayEquals(packed, restored)
    }
}

class ThresholdAgainstPaperTest {
    private fun b(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }

    @Test
    fun inkIsBlackPaperIsWhite() {
        val out = thresholdAgainstPaper(gray = b(20, 240, 120), paper = b(240, 240, 240))
        assertArrayEquals(b(0, 255, 0), out)
    }

    @Test
    fun shadowedPaperStaysWhite() {
        // Paper in a shadow (110) is as bright as its surroundings: white, not black.
        val out = thresholdAgainstPaper(gray = b(110, 40), paper = b(115, 115))
        assertArrayEquals(b(255, 0), out)
    }

    @Test
    fun faintTextureIsDropped() {
        // 10% darker than the paper: texture or a faint stain, not ink.
        assertArrayEquals(b(255), thresholdAgainstPaper(b(216), b(240)))
    }

    @Test
    fun allBlackAreaStaysBlack() {
        // e.g. a large black photo: the "paper" estimate is black too, and must not crash.
        assertArrayEquals(b(0), thresholdAgainstPaper(b(0), b(0)))
    }
}

class FilterTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun ByteArray.values() = map { it.toInt() and 0xFF }

    @Test
    fun darknessMovesTheInkThreshold() {
        assertEquals(0.7f, inkRatio(0f), 1e-6f)
        assertTrue(inkRatio(1f) > inkRatio(0f))
        assertTrue(inkRatio(-1f) < inkRatio(0f))
        assertEquals(inkRatio(1f), inkRatio(5f), 1e-6f)
    }

    @Test
    fun darkerKeepsFaintGreyText() {
        // Grey text at 78% of the paper: dropped at the default, kept when darker.
        val gray = bytes(156)
        val paper = bytes(200)
        assertEquals(listOf(255), thresholdAgainstPaper(gray, paper, inkRatio(0f)).values())
        assertEquals(listOf(0), thresholdAgainstPaper(gray, paper, inkRatio(1f)).values())
    }

    @Test
    fun normalPageKeepsTheDefaultThreshold() {
        // Crisp black text (10% of the paper) on paper: 20% ink pixels.
        val n = 1000
        val gray = ByteArray(n) { if (it % 5 == 0) 20 else 200.toByte() }
        val paper = ByteArray(n) { 200.toByte() }
        assertEquals(DEFAULT_INK_RATIO, autoInkRatio(gray, paper), 1e-6f)
    }

    @Test
    fun faintPageMovesThresholdBetweenInkAndPaper() {
        // Blurry grey text at 80% of the paper: the default (70%) would erase all of it.
        val n = 1000
        val gray = ByteArray(n) { if (it % 5 == 0) 160.toByte() else 200.toByte() }
        val paper = ByteArray(n) { 200.toByte() }
        val ratio = autoInkRatio(gray, paper)
        assertTrue(ratio > 0.8f && ratio <= 0.88f)
        assertEquals(n / 5, thresholdAgainstPaper(gray, paper, ratio).count { it.toInt() == 0 })
    }

    @Test
    fun blankPageKeepsTheDefaultThreshold() {
        val n = 10_000
        val gray = ByteArray(n) { if (it == 0) 150.toByte() else 200.toByte() }
        val paper = ByteArray(n) { 200.toByte() }
        assertEquals(DEFAULT_INK_RATIO, autoInkRatio(gray, paper), 1e-6f)
    }

    @Test
    fun darknessShiftsFromThePagesOwnStart() {
        assertEquals(0.85f + 0.2f * 0.5f, inkRatio(0.5f, base = 0.85f), 1e-6f)
        assertEquals(0.95f, inkRatio(1f, base = 0.88f), 1e-6f)
    }

    @Test
    fun grayscaleWhitensPaperAndKeepsMidTones() {
        val paper = bytes(200, 200, 200, 120)
        // paper itself, black ink, mid grey, shadowed paper
        val out = grayAgainstPaper(bytes(200, 20, 120, 120), paper).values()
        assertEquals(255, out[0])
        assertEquals(0, out[1])
        assertTrue(out[2] in 60..200)
        assertEquals(255, out[3])
    }

    @Test
    fun grayscaleOnFaintPageMakesInkDarker() {
        val gray = bytes(160)
        val paper = bytes(200)
        val normal = grayAgainstPaper(gray, paper, 0f).values()[0]
        val faint = grayAgainstPaper(gray, paper, 0f, base = 0.85f).values()[0]
        assertTrue(faint < normal)
        // The paper itself stays white either way.
        assertEquals(255, grayAgainstPaper(paper, paper, 1f, base = 0.88f).values()[0])
    }

    @Test
    fun grayscaleDarkerMakesInkDarker() {
        val gray = bytes(120)
        val paper = bytes(200)
        val light = grayAgainstPaper(gray, paper, -1f).values()[0]
        val normal = grayAgainstPaper(gray, paper, 0f).values()[0]
        val dark = grayAgainstPaper(gray, paper, 1f).values()[0]
        assertTrue(light > normal && normal > dark)
    }
}
