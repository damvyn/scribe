package com.damvyn.scribe.pages

import android.content.Context
import java.io.File

/**
 * PDFs in progress ("folders" on Home), each in the app's private files/drafts/<id>/ folder: its
 * photos and a [Draft.FILE_NAME] with the page list and options. Private to Scribe (not in the
 * gallery, not readable by other apps) and kept until the PDF is finished or the folder deleted.
 * Call off the main thread.
 */
class DraftStore(context: Context) {
    private val root = File(context.applicationContext.filesDir, "drafts")

    fun folder(id: String): File {
        require(Draft.isValidId(id)) { "Bad draft id" }
        return File(root, id)
    }

    /** Every draft with at least one page, newest first. Empty or broken folders are removed. */
    fun list(keep: String? = null): List<Draft> =
        root.listFiles().orEmpty().filter { it.isDirectory }.mapNotNull { dir ->
            val draft = if (Draft.isValidId(dir.name)) load(dir.name) else null
            if (draft != null && !draft.pages.isEmpty()) {
                draft
            } else {
                // Never the open one: it may not have its first page yet.
                if (dir.name != keep) dir.deleteRecursively()
                null
            }
        }.sortedByDescending { it.updatedAt }

    fun load(id: String): Draft? = runCatching {
        Draft.decode(id, File(folder(id), Draft.FILE_NAME).readText())
    }.getOrNull()

    /** Writes the draft's file: first to a temporary file, then renamed, so it is never half-written. */
    fun save(draft: Draft) {
        val dir = folder(draft.id).apply { mkdirs() }
        val tmp = File(dir, Draft.FILE_NAME + ".tmp")
        tmp.writeText(draft.encode())
        if (!tmp.renameTo(File(dir, Draft.FILE_NAME))) {
            File(dir, Draft.FILE_NAME).delete()
            tmp.renameTo(File(dir, Draft.FILE_NAME))
        }
    }

    /** Deletes the draft's folder with all its photos. */
    fun delete(id: String) {
        folder(id).deleteRecursively()
    }
}
