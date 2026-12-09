package com.pdfmaker.app.pages

/** One page of the PDF being built. [uri] is the image's content:// URI as a string. */
data class Page(val id: Long, val uri: String)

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

    /** Appends images in order, skipping any that are already in the list. */
    fun add(uris: List<String>): PageList {
        val existing = pages.mapTo(HashSet()) { it.uri }
        var id = nextId
        val added = uris.distinct().filter { it !in existing }.map { Page(id++, it) }
        return if (added.isEmpty()) this else PageList(pages + added, id)
    }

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

    companion object {
        fun of(uris: List<String>): PageList = PageList().add(uris)
    }
}
