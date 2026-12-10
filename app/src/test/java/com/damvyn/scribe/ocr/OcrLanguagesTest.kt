package com.damvyn.scribe.ocr

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrLanguagesTest {
    private val bundled = OcrLanguages.BUNDLED.toSet()

    @Test
    fun bundledLanguagesAreOffered() {
        assertTrue(OcrLanguages.AVAILABLE.keys.containsAll(OcrLanguages.BUNDLED))
    }

    @Test
    fun packsAreUniqueAndPinned() {
        assertEquals(OcrLanguages.PACKS.size, OcrLanguages.PACKS.map { it.code }.toSet().size)
        assertEquals(OcrLanguages.PACKS.size, OcrLanguages.PACKS.map { it.iso }.toSet().size)
        OcrLanguages.PACKS.forEach {
            assertTrue(it.code, it.gitSha1.matches(Regex("[0-9a-f]{40}")) && it.size > 100_000)
        }
        val ukr = OcrLanguages.pack("ukr")!!
        assertEquals("https://raw.githubusercontent.com/tesseract-ocr/tessdata_fast/4.1.0/ukr.traineddata", OcrLanguages.url(ukr))
    }

    @Test
    fun gitBlobHashMatchesGit() {
        // `printf 'hello\n' | git hash-object --stdin`
        assertEquals("ce013625030ba8dba906f756967f9e9ca394464a", PackDownloader.gitBlobSha1("hello\n".toByteArray()))
    }

    @Test
    fun bundledPacksMatchTheirPins() {
        // The files in assets must be exactly the pinned ones (same check as a download).
        for (code in OcrLanguages.BUNDLED) {
            val file = java.io.File("src/main/assets/tessdata/$code.traineddata")
            val pack = OcrLanguages.pack(code)!!
            assertEquals(code, pack.size, file.length())
            assertEquals(code, pack.gitSha1, PackDownloader.gitBlobSha1(file.readBytes()))
        }
    }

    @Test
    fun phoneLanguageMapsToTesseractCode() {
        assertEquals("ukr", OcrLanguages.forLocale("uk"))
        assertEquals("deu", OcrLanguages.forLocale("DE"))
        assertNull(OcrLanguages.forLocale("xx"))
    }

    @Test
    fun defaultsArePhoneLanguagesThenEnglish() {
        assertEquals(listOf("ukr", "eng"), OcrLanguages.defaults(listOf("uk", "en"), bundled))
        assertEquals(listOf("pol", "eng"), OcrLanguages.defaults(listOf("pl"), bundled))
        // French isn't installed: only English.
        assertEquals(listOf("eng"), OcrLanguages.defaults(listOf("fr"), bundled))
    }

    @Test
    fun argumentKeepsOrderAndSkipsUnusable() {
        assertEquals("ukr+eng", OcrLanguages.argument(listOf("ukr", "eng", "ukr"), bundled))
        assertEquals("eng", OcrLanguages.argument(listOf("fra", "eng", "nope"), bundled))
        assertEquals("", OcrLanguages.argument(listOf("fra"), bundled))
    }

    @Test
    fun encodeDecodeRoundTrip() {
        val codes = listOf("ukr", "eng", "deu")
        assertEquals(codes, OcrLanguages.decode(OcrLanguages.encode(codes)))
        assertEquals(listOf("eng"), OcrLanguages.decode(" eng , bogus,eng"))
        assertEquals(emptyList<String>(), OcrLanguages.decode(null))
    }

    @Test
    fun wordBoxesBecomeFractionsAndBadOnesAreDropped() {
        val page = OcrPage.fromPixels(
            200, 100,
            listOf(
                "Hello" to intArrayOf(20, 10, 60, 30),
                "  " to intArrayOf(0, 0, 10, 10), // blank
                "flat" to intArrayOf(5, 5, 5, 20), // no width
                "edge" to intArrayOf(190, 90, 250, 130), // clipped to the image
            ),
        )
        assertEquals(2, page.words.size)
        assertEquals(OcrWord("Hello", 0.1f, 0.1f, 0.3f, 0.3f), page.words[0])
        assertEquals(OcrWord("edge", 0.95f, 0.9f, 1f, 1f), page.words[1])
        assertTrue(OcrPage.fromPixels(0, 100, emptyList()).isEmpty)
    }
}
