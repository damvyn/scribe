package com.damvyn.scribe.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** Keeps the Ukrainian strings in step with the English ones. Unit tests run from the app module folder. */
class StringsTranslationTest {
    private class Strings(val strings: Map<String, String>, val plurals: Map<String, Map<String, String>>)

    private fun load(folder: String): Strings {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml"))
        fun Element.children(tag: String) =
            (0 until getElementsByTagName(tag).length).map { getElementsByTagName(tag).item(it) as Element }
        val root = doc.documentElement
        val strings = root.children("string").associate { it.getAttribute("name") to it.textContent }
        val plurals = root.children("plurals").associate { p ->
            p.getAttribute("name") to p.children("item").associate { it.getAttribute("quantity") to it.textContent }
        }
        return Strings(strings, plurals)
    }

    private val english = load("values")
    private val ukrainian = load("values-uk")

    private fun placeholders(s: String) = Regex("""%\d+\$[ds]""").findAll(s).map { it.value }.sorted().toList()

    @Test
    fun everyStringIsTranslated() {
        assertEquals(english.strings.keys, ukrainian.strings.keys)
        assertEquals(english.plurals.keys, ukrainian.plurals.keys)
    }

    @Test
    fun placeholdersMatch() {
        for ((name, text) in english.strings) {
            assertEquals("placeholders in $name", placeholders(text), placeholders(ukrainian.strings.getValue(name)))
        }
        for ((name, items) in ukrainian.plurals) {
            val expected = placeholders(english.plurals.getValue(name).getValue("other"))
            items.forEach { (quantity, text) -> assertEquals("$name/$quantity", expected, placeholders(text)) }
        }
    }

    @Test
    fun ukrainianPluralsHaveAllFourForms() {
        // 1 сторінка, 2 сторінки, 5 сторінок, 1,5 сторінки
        for ((name, items) in ukrainian.plurals) {
            assertTrue("$name: ${items.keys}", items.keys.containsAll(listOf("one", "few", "many", "other")))
        }
    }
}
