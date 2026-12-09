package com.damvyn.scribe.pages

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.util.UUID

/**
 * Camera photos live in the app's private files/pages folder (not the user's gallery).
 * They are removed when the PDF is discarded, or when the app starts with no PDF in progress.
 */
class PageStore(context: Context) {
    private val appContext = context.applicationContext
    private val authority = "${appContext.packageName}.files"
    private val dir: File get() = File(appContext.filesDir, "pages").apply { mkdirs() }

    /** A new file in files/pages, e.g. for the camera or a cropped page. */
    fun newPhotoFile(prefix: String = "photo"): File = File(dir, "${prefix}_${UUID.randomUUID()}.jpg")

    /** Deletes a photo the app stored itself; other URIs (gallery photos) are left alone. */
    fun delete(uri: String) {
        ownedPageFileName(uri, authority)?.let { File(dir, it).delete() }
    }

    /** The content:// URI the rest of the app uses for a stored photo. */
    fun uriFor(file: File): Uri = FileProvider.getUriForFile(appContext, authority, file)

    /**
     * Copies an image (e.g. a scanner result) into files/pages and returns the copy,
     * or null if it can't be read. A source file in the app's own cache is deleted after copying.
     * Call off the main thread.
     */
    fun import(source: Uri): File? {
        val target = newPhotoFile()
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

    fun clearAll() {
        dir.listFiles()?.forEach { it.delete() }
    }
}
