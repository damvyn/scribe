package com.damvyn.scribe.pages

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/**
 * Page photos live in the app's private files/drafts/<id>/ folder of the PDF they belong to
 * ([folder] gives the open one), not in the user's gallery. Gallery photos are copied there too,
 * so a PDF in progress keeps its pages after the app is closed. See [DraftStore].
 */
class PageStore(context: Context, private val folder: () -> File) {
    private val appContext = context.applicationContext
    private val authority = "${appContext.packageName}.files"

    /**
     * A new file in the open draft's folder, e.g. for the camera; with [nextTo] (a stored photo),
     * in that photo's folder instead, e.g. for its cropped page.
     */
    fun newPhotoFile(prefix: String = "photo", nextTo: String? = null): File {
        val dir = nextTo?.let { ownedPagePath(it, authority) }?.let { File(appContext.filesDir, it).parentFile } ?: folder()
        return File(dir.apply { mkdirs() }, "${prefix}_${UUID.randomUUID()}.jpg")
    }

    /** Deletes a photo the app stored itself; other URIs are left alone. */
    fun delete(uri: String) {
        ownedPagePath(uri, authority)?.let { File(appContext.filesDir, it).delete() }
    }

    /** True for a photo in one of the app's draft folders (not, e.g., a gallery photo). */
    fun isOwned(uri: String): Boolean = ownedPagePath(uri, authority) != null

    /** The content:// URI the rest of the app uses for a stored photo. */
    fun uriFor(file: File): Uri = FileProvider.getUriForFile(appContext, authority, file)

    /**
     * Copies an image (a gallery photo, a shared image or a scanner result) into [into] (the open
     * draft's folder by default) and returns the copy, or null if it can't be read. A source file in the app's own
     * cache is deleted after copying. Call off the main thread.
     */
    fun import(source: Uri, into: File = folder()): File? {
        val target = File(into.apply { mkdirs() }, "photo_${UUID.randomUUID()}.jpg")
        return try {
            appContext.contentResolver.openInputStream(source)?.use { input ->
                target.outputStream().use { input.copyTo(it) }
            } ?: return null
            if (source.scheme == "file") {
                source.path?.let(::File)?.takeIf { it.canonicalPath.startsWith(appContext.cacheDir.canonicalPath) }?.delete()
            }
            target
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    /** Photos from versions before drafts (files/pages); their page list wasn't kept. */
    fun deleteLegacy() {
        File(appContext.filesDir, "pages").deleteRecursively()
    }
}
