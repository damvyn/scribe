package com.damvyn.scribe.pdf

import com.damvyn.scribe.ocr.OcrWord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class PdfTextTest {
    // A 200×100 pt image at (10, 20) on a 220×140 page.
    private val place = Placement(220f, 140f, 10f, 20f, 200f, 100f)

    @Test
    fun cyrillicBecomesUtf16Codes() {
        assertEquals("<041F0440>", PdfText.hex("Пр"))
        assertEquals("<0041>", PdfText.hex("A"))
    }

    @Test
    fun wordSitsOnItsBoxFromTheImageBottomUp() {
        // Top-left quarter of the image: x 10..110, y (PDF, upwards) 70..120.
        val layer = PdfText.layer(listOf(OcrWord("Тест", 0f, 0f, 0.5f, 0.5f)), place)
        assertTrue(layer.startsWith("BT 3 Tr\n"))
        assertTrue(layer.endsWith("ET\n"))
        // Height 50 pt → font size 50; 4 glyphs × 25 pt = 100 pt = the box width → 100% stretch.
        assertTrue(layer, layer.contains("/F0 50 Tf 100 Tz 1 0 0 1 10 70 Tm <0422043504410442> Tj"))
    }

    @Test
    fun narrowBoxSqueezesTheText() {
        val layer = PdfText.layer(listOf(OcrWord("ab", 0f, 0.9f, 0.05f, 1f)), place)
        // Height 10 → 2 glyphs are 10 pt wide; the box is 10 pt → 100%. Halve the box:
        val half = PdfText.layer(listOf(OcrWord("ab", 0f, 0.9f, 0.025f, 1f)), place)
        assertTrue(layer, layer.contains(" 100 Tz "))
        assertTrue(half, half.contains(" 50 Tz "))
    }

    @Test
    fun noWordsNoLayer() {
        assertEquals("", PdfText.layer(emptyList(), place))
    }

    @Test
    fun toUnicodeCoversEveryCodeInValidBlocks() {
        val cmap = PdfText.toUnicodeCMap()
        assertTrue(cmap.contains("<0400> <04FF> <0400>")) // Cyrillic
        assertTrue(cmap.contains("<FF00> <FFFF> <FF00>"))
        // At most 100 entries per block (PDF limit).
        Regex("""(\d+) beginbfrange""").findAll(cmap).forEach { assertTrue(it.groupValues[1].toInt() <= 100) }
        assertEquals(256, Regex("""<..00> <..FF> <..00>""").findAll(cmap).count())
    }

    @Test
    fun writerAddsFontOnlyWhenThereIsText() {
        fun pdf(words: List<OcrWord>): String {
            val out = ByteArrayOutputStream()
            PdfWriter(out).apply {
                addPage(PdfImage.jpeg(byteArrayOf(-1, -40, -1, -39), 10, 10), place, words)
                addPage(PdfImage.jpeg(byteArrayOf(-1, -40, -1, -39), 10, 10), place, words)
                finish("t")
            }
            return String(out.toByteArray(), Charsets.ISO_8859_1)
        }
        val plain = pdf(emptyList())
        assertFalse(plain.contains("/Font"))
        val searchable = pdf(listOf(OcrWord("Hi", 0.1f, 0.1f, 0.2f, 0.2f)))
        // One shared font, referenced by both pages.
        assertEquals(1, Regex("/Subtype /Type0").findAll(searchable).count())
        assertEquals(2, Regex("/Font << /F0 \\d+ 0 R >>").findAll(searchable).count())
        assertTrue(searchable.contains("/ToUnicode"))
        // The cross-reference table still points at every object.
        val startxref = searchable.substringAfterLast("startxref\n").substringBefore("\n").toInt()
        val lines = searchable.substring(startxref).lines()
        val count = lines[1].split(" ")[1].toInt()
        for (obj in 1 until count) {
            val offset = lines[2 + obj].substring(0, 10).toInt()
            assertTrue("object $obj", searchable.startsWith("$obj 0 obj\n", offset))
        }
    }
}
