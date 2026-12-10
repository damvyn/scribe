package com.damvyn.scribe.pages

import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.settings.pdfOptionsFromMap
import com.damvyn.scribe.settings.toMap
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * A PDF in progress, kept on disk (files/drafts/<id>/) until its PDF is made, so the pages
 * survive closing the app. Shown on Home as a folder. Plain Kotlin, stored as text.
 */
data class Draft(
    val id: String,
    val name: String,
    /** Last change (ms since 1970), for sorting and "5 minutes ago" on Home. */
    val updatedAt: Long,
    val pages: PageList = PageList(),
    val options: PdfOptions = PdfOptions(),
    /** The PDF file name typed in the editor; null: the folder's name is used. */
    val fileName: String? = null,
) {
    fun encode(): String = buildList {
        add(HEADER)
        add("$NAME=${oneLine(name)}")
        add("$UPDATED=$updatedAt")
        fileName?.let { add("$FILE=${oneLine(it)}") }
        options.toMap().forEach { (key, value) -> add("$OPTION$key=$value") }
        // A page is several lines in PageList's own text form; here it is one line, fields split by tabs.
        pages.encode().forEach { add("$PAGE=${it.replace("\n", "\t")}") }
    }.joinToString("\n")

    companion object {
        const val FILE_NAME = "draft.txt"
        private const val HEADER = "scribe-draft 1"
        private const val NAME = "name"
        private const val UPDATED = "updated"
        private const val FILE = "file"
        private const val OPTION = "option."
        private const val PAGE = "page"

        private fun oneLine(text: String) = text.replace('\n', ' ').replace('\r', ' ')

        /** Reads [encode] back. Null if it isn't a draft; unknown lines and broken values are skipped. */
        fun decode(id: String, text: String): Draft? {
            val lines = text.lines()
            if (lines.firstOrNull() != HEADER) return null
            var name = ""
            var updated = 0L
            var file: String? = null
            val options = mutableMapOf<String, String>()
            val pages = mutableListOf<String>()
            for (line in lines.drop(1)) {
                val key = line.substringBefore('=', missingDelimiterValue = "")
                val value = line.substringAfter('=')
                when {
                    key == NAME -> name = value
                    key == UPDATED -> updated = value.toLongOrNull() ?: 0L
                    key == FILE -> file = value.ifBlank { null }
                    key == PAGE -> pages += value.replace("\t", "\n")
                    key.startsWith(OPTION) -> options[key.removePrefix(OPTION)] = value
                }
            }
            return Draft(id, name.ifBlank { id }, updated, PageList.decode(pages), pdfOptionsFromMap(options), file)
        }

        /** A new folder's name, e.g. "Scan_2026-12-10_14-05" (the PDF gets the same name). */
        fun defaultName(now: LocalDateTime): String = "Scan_" + now.format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm"))

        /** A folder name the user typed, or null if nothing usable is left. */
        fun cleanName(input: String): String? = oneLine(input).trim().take(100).ifBlank { null }

        /** Only safe ids are used as folder names: letters, digits, '-' and '_'. */
        fun isValidId(id: String): Boolean = id.isNotEmpty() && id.length <= 64 && id.all { it.isLetterOrDigit() || it == '-' || it == '_' }
    }
}
