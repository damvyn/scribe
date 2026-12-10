package com.damvyn.scribe.pages

/** What another app shared with Scribe: the images to add, and how many other files were left out. */
data class SharedItems<T>(val images: List<T>, val skipped: Int)

/**
 * Splits shared [items] (each with its MIME type, or null if unknown) into images and the rest.
 * A file of unknown type counts as an image only if the whole share was declared as images
 * ([shareType] such as "image/jpeg" or "image/\*"). The same file shared twice is added once.
 */
fun <T> splitShared(items: List<Pair<T, String?>>, shareType: String?): SharedItems<T> {
    val distinct = items.distinctBy { it.first }
    val fallback = shareType?.takeIf { isPageImageType(it) }
    val images = distinct.filter { (_, type) -> isPageImageType(type ?: fallback) }.map { it.first }
    return SharedItems(images, distinct.size - images.size)
}

/** Image types a page can be made from: any image Android can decode (not drawings such as SVG). */
fun isPageImageType(type: String?): Boolean {
    val t = type?.lowercase()?.substringBefore(';')?.trim() ?: return false
    return t.startsWith("image/") && !t.startsWith("image/svg")
}
