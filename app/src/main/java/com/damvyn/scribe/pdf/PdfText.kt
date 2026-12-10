package com.damvyn.scribe.pdf

import com.damvyn.scribe.ocr.OcrWord
import com.damvyn.scribe.pdf.PdfWriter.Companion.n

/**
 * The invisible text layer of a searchable PDF: each recognised word is drawn with text render
 * mode 3 (neither filled nor stroked) right over its spot in the page image, so viewers can
 * search, select and copy it while the page looks exactly like the image.
 *
 * The font is a "glyph-less" Type0 font (like Tesseract's own PDF output): character codes are
 * UTF-16 code units (Identity-H), every glyph is half an em wide, and a ToUnicode map turns each
 * code back into the same Unicode value, so any script (Cyrillic, Polish, German…) copies correctly.
 */
internal object PdfText {
    /** Every glyph's width, in thousandths of the font size (the font's /DW). */
    const val GLYPH_WIDTH = 500

    /** Content stream operators that draw [words] invisibly over the image at [place]. */
    fun layer(words: List<OcrWord>, place: Placement): String {
        if (words.isEmpty()) return ""
        val sb = StringBuilder("BT 3 Tr\n")
        for (word in words) {
            val units = word.text.length // UTF-16 code units: one glyph each
            if (units == 0) continue
            // PDF y grows upwards; the image's top is at place.y + place.h.
            val x = place.x + word.left * place.w
            val y = place.y + (1f - word.bottom) * place.h
            val height = (word.bottom - word.top) * place.h
            val width = (word.right - word.left) * place.w
            if (height <= 0f || width <= 0f) continue
            // Font size = the word's height; stretch horizontally so the text spans the word.
            val natural = units * height * GLYPH_WIDTH / 1000f
            val stretch = 100f * width / natural
            sb.append("/F0 ").append(n(height)).append(" Tf ")
                .append(n(stretch)).append(" Tz ")
                .append("1 0 0 1 ").append(n(x)).append(' ').append(n(y)).append(" Tm ")
                .append(hex(word.text)).append(" Tj\n")
        }
        sb.append("ET\n")
        return sb.toString()
    }

    /** [text] as 2-byte codes (its UTF-16 code units), hex. */
    fun hex(text: String): String =
        text.toByteArray(Charsets.UTF_16BE).joinToString("", "<", ">") { "%02X".format(it) }

    /** Maps every 2-byte code to the Unicode value with the same number. */
    fun toUnicodeCMap(): String = buildString {
        append("/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n")
        append("/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n")
        append("/CMapName /Adobe-Identity-UCS def\n/CMapType 2 def\n")
        append("1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n")
        // A bfrange may only vary in its last byte, so one range per high byte (max 100 per block).
        for (block in 0 until 256 step 100) {
            val end = minOf(block + 100, 256)
            append(end - block).append(" beginbfrange\n")
            for (hi in block until end) {
                val h = "%02X".format(hi)
                append("<${h}00> <${h}FF> <${h}00>\n")
            }
            append("endbfrange\n")
        }
        append("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend\n")
    }
}
