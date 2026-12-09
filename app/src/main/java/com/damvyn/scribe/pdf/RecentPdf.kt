package com.damvyn.scribe.pdf

/** A PDF the app saved, shown in "Recent PDFs" on Home. */
data class RecentPdf(
    val uri: String,
    val name: String,
    val pages: Int,
    val sizeBytes: Long,
    val savedAt: Long,
) {
    fun encode(): String = listOf(uri, name.replace('\t', ' ').replace('\n', ' '), pages, sizeBytes, savedAt).joinToString("\t")

    companion object {
        const val MAX = 30

        fun decode(line: String): RecentPdf? {
            val p = line.split('\t')
            if (p.size != 5 || p[0].isEmpty()) return null
            return RecentPdf(p[0], p[1], p[2].toIntOrNull() ?: return null, p[3].toLongOrNull() ?: return null, p[4].toLongOrNull() ?: return null)
        }

        fun encodeAll(list: List<RecentPdf>): String = list.joinToString("\n") { it.encode() }

        fun decodeAll(text: String?): List<RecentPdf> =
            text.orEmpty().lineSequence().mapNotNull(::decode).toList()

        /** Newest first, without duplicates, capped at [MAX]. */
        fun add(list: List<RecentPdf>, pdf: RecentPdf): List<RecentPdf> =
            (listOf(pdf) + list.filterNot { it.uri == pdf.uri }).take(MAX)
    }
}
