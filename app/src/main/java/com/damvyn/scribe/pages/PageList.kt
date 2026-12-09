package com.damvyn.scribe.pages

import com.damvyn.scribe.pdf.Adjust

/**
 * One page of the PDF being built.
 * [uri] is the image shown and used in the PDF (the cropped page, if cropped);
 * [source] is the original photo; [corners] is the crop applied to [source], or null if uncropped.
 * [rotation] (0, 90, 180 or 270, clockwise) is applied after the crop, when the page is drawn.
 * [adjust] is set when the user adjusted only this page; null means the PDF's default.
 */
data class Page(
    val id: Long,
    val uri: String,
    val source: String = uri,
    val corners: Quad? = null,
    val rotation: Int = 0,
    val adjust: Adjust? = null,
)

/**
 * The ordered pages of the PDF being built. Immutable: every change returns a new list.
 * Plain Kotlin (no Android types) so it can be unit-tested on the JVM.
 */
data class PageList(
    val pages: List<Page> = emptyList(),
    private val nextId: Long = 1,
) {
    val size: Int get() = pages.size
    fun isEmpty(): Boolean = pages.isEmpty()
    fun find(id: Long): Page? = pages.firstOrNull { it.id == id }

    /** Appends images in order, skipping any that are already in the list. */
    fun add(uris: List<String>): PageList {
        val existing = pages.flatMapTo(HashSet()) { listOf(it.uri, it.source) }
        var id = nextId
        val added = uris.distinct().filter { it !in existing }.map { Page(id++, it) }
        return if (added.isEmpty()) this else PageList(pages + added, id)
    }

    /** Changes one page; does nothing if it was removed meanwhile. */
    fun update(id: Long, change: (Page) -> Page): PageList {
        if (pages.none { it.id == id }) return this
        return copy(pages = pages.map { if (it.id == id) change(it).copy(id = id) else it })
    }

    /** Turns a page a quarter turn clockwise. */
    fun rotate(id: Long): PageList = update(id) { it.copy(rotation = (it.rotation + 90) % 360) }

    /**
     * Retake: a new photo in this page's place. The crop and rotation belonged to the old photo,
     * so they go; the page's own adjustments stay.
     */
    fun replace(id: Long, uri: String): PageList = update(id) { it.copy(uri = uri, source = uri, corners = null, rotation = 0) }

    /** This page's own adjustments; null goes back to the PDF's default. */
    fun adjust(id: Long, adjust: Adjust?): PageList = update(id) { it.copy(adjust = adjust) }

    /** Every page back to the PDF's default adjustments ("All pages"). */
    fun clearAdjustments(): PageList =
        if (pages.none { it.adjust != null }) this else copy(pages = pages.map { it.copy(adjust = null) })

    fun remove(id: Long): PageList {
        val kept = pages.filterNot { it.id == id }
        return if (kept.size == pages.size) this else copy(pages = kept)
    }

    /** Puts a removed page back at [index] (clamped to the list), e.g. for "Undo". */
    fun restore(page: Page, index: Int): PageList {
        if (pages.any { it.id == page.id }) return this
        val list = pages.toMutableList()
        list.add(index.coerceIn(0, list.size), page)
        return PageList(list, maxOf(nextId, page.id + 1))
    }

    /** Moves the page at [from] to [to]; out-of-range indexes leave the list unchanged. */
    fun move(from: Int, to: Int): PageList {
        if (from == to || from !in pages.indices || to !in pages.indices) return this
        val list = pages.toMutableList()
        list.add(to, list.removeAt(from))
        return copy(pages = list)
    }

    /** Text form for saving across process death: one string per page. */
    fun encode(): List<String> = pages.map {
        listOf(it.uri, it.source, it.corners?.encode().orEmpty(), it.rotation.toString(), it.adjust?.encode().orEmpty()).joinToString(SEP)
    }

    companion object {
        // URIs never contain a newline, so it is a safe separator.
        private const val SEP = "\n"

        fun of(uris: List<String>): PageList = PageList().add(uris)

        fun decode(saved: List<String>): PageList {
            var id = 1L
            val pages = saved.mapNotNull { line ->
                val parts = line.split(SEP)
                if (parts.size !in 3..5 || parts[0].isEmpty()) return@mapNotNull null
                val rotation = parts.getOrNull(3)?.toIntOrNull()?.takeIf { it in listOf(0, 90, 180, 270) } ?: 0
                val adjust = parts.getOrNull(4)?.let { Adjust.decode(it) }
                Page(id++, uri = parts[0], source = parts[1].ifEmpty { parts[0] }, corners = Quad.decode(parts[2]), rotation = rotation, adjust = adjust)
            }
            return PageList(pages, id)
        }
    }
}
