package com.damvyn.scribe.ui

import androidx.core.net.toUri
import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.PageList
import com.damvyn.scribe.pages.PageProcessor
import com.damvyn.scribe.pages.PageStore
import com.damvyn.scribe.pages.Quad
import com.damvyn.scribe.pdf.PdfExporter
import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.pdf.RecentPdf
import com.damvyn.scribe.pdf.RecentStore
import com.damvyn.scribe.pdf.sanitizePdfFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Holds the PDF being built. Lives across screen rotation, so background cropping isn't lost,
 * and saves the page list so it also survives Android closing the app in the background.
 */
class AppViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    val store = PageStore(app)
    private val processor = PageProcessor(app, store)

    var pages by mutableStateOf(PageList.decode(saved.get<List<String>>(KEY_PAGES).orEmpty()))
        private set

    /** Pages currently being detected or cropped (show a spinner on them). */
    var processing by mutableStateOf(emptySet<Long>())
        private set

    /** A short message for the UI to show once (string resource id). */
    var message by mutableStateOf<Int?>(null)
        private set

    private val exporter = PdfExporter(app)
    private val recentStore = RecentStore(app)

    /** PDFs saved earlier, newest first. */
    var recents by mutableStateOf(recentStore.load())
        private set

    var export by mutableStateOf<ExportState>(ExportState.Idle)
        private set

    init {
        // Leftover photos from an earlier session with no PDF in progress.
        if (pages.isEmpty()) store.clearAll()
        // Forget PDFs the user has deleted since.
        viewModelScope.launch {
            val existing = withContext(Dispatchers.IO) { recents.filter { exporter.exists(it.uri.toUri()) } }
            if (existing.size != recents.size) storeRecents(existing)
        }
    }

    fun updatePages(next: PageList) {
        pages = next
        saved[KEY_PAGES] = ArrayList(next.encode())
    }

    fun messageShown() {
        message = null
    }

    /** Photos from the gallery: add them now, crop each to its page in the background. */
    fun addGalleryImages(uris: List<String>) = addAndAutoCrop(uris)

    /** A photo from the built-in camera: add it now, crop it to the page in the background. */
    fun addCameraPhoto(uri: String) = addAndAutoCrop(listOf(uri))

    /**
     * Adds the photos, then looks for a page in each one (OpenCV) and crops to it. A photo with no
     * clear page (a screenshot, an already-cropped scan) stays as it is; the user can always
     * adjust or undo the crop in Adjust edges.
     */
    private val cropSlots = Semaphore(2)

    private fun addAndAutoCrop(uris: List<String>) {
        val before = pages.pages.map { it.id }.toSet()
        val next = pages.add(uris)
        if (next === pages) return
        updatePages(next)
        next.pages.filter { it.id !in before }.forEach { page ->
            runOn(page.id) {
                // At most two at a time: each decodes a full-size photo.
                cropSlots.withPermit { processor.autoCrop(page.uri) }?.let { cropped ->
                    updatePages(pages.update(page.id) { it.copy(uri = cropped.uri, corners = cropped.corners) })
                }
            }
        }
    }

    /** Pages from Google's scanner, already cropped: copy them into the app's own folder. */
    fun addScannedPages(scanned: List<Uri>) {
        viewModelScope.launch {
            val uris = withContext(Dispatchers.IO) {
                scanned.mapNotNull { store.import(it) }.map { store.uriFor(it).toString() }
            }
            if (uris.size < scanned.size) message = R.string.photo_not_saved
            updatePages(pages.add(uris))
        }
    }

    suspend fun detect(source: String): Quad? = processor.detect(source)

    /** Re-crops a page with corners the user adjusted; null means "use the whole photo". */
    fun applyCorners(id: Long, corners: Quad?) {
        val page = pages.find(id) ?: return
        if (corners == null) {
            updatePages(pages.update(id) { it.copy(uri = it.source, corners = null) })
            deleteCrop(page.uri, page.source)
            return
        }
        if (corners == page.corners) return
        runOn(id) {
            val uri = processor.crop(page.source, corners)
            if (uri == null) {
                message = R.string.crop_failed
            } else {
                updatePages(pages.update(id) { it.copy(uri = uri, corners = corners) })
                deleteCrop(page.uri, page.source)
            }
        }
    }

    /** Creates the PDF from the current pages. [target] null means Downloads/Scribe. */
    fun savePdf(options: PdfOptions, fileName: String, target: Uri?) {
        if (export is ExportState.Working || pages.isEmpty()) return
        val uris = pages.pages.map { it.uri }
        export = ExportState.Working(0, uris.size)
        viewModelScope.launch {
            try {
                val saved = exporter.save(uris, options, fileName, target) { done ->
                    export = ExportState.Working(done, uris.size)
                }
                val pdf = RecentPdf(saved.uri.toString(), saved.name, uris.size, saved.sizeBytes, System.currentTimeMillis())
                storeRecents(RecentPdf.add(recents, pdf))
                // The photos are in the PDF now; free the space.
                discard()
                export = ExportState.Done(pdf, inDownloads = target == null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                export = ExportState.Idle
                message = R.string.save_failed
            }
        }
    }

    fun exportFinished() {
        export = ExportState.Idle
    }

    fun forgetRecent(uri: String) = storeRecents(recents.filterNot { it.uri == uri })

    /** Renames a saved PDF file (and its entry in Recent PDFs). */
    fun renameRecent(uri: String, input: String) {
        val old = recents.find { it.uri == uri } ?: return
        val newName = sanitizePdfFileName(input, old.name)
        if (newName == old.name) return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { exporter.rename(uri.toUri(), newName) }
            if (result == null) {
                message = R.string.rename_failed
            } else {
                storeRecents(RecentPdf.renamed(recents, uri, result.first.toString(), result.second))
            }
        }
    }

    /** Deletes a saved PDF file and forgets it. */
    fun deleteRecent(uri: String) {
        viewModelScope.launch {
            val deleted = withContext(Dispatchers.IO) { exporter.delete(uri.toUri()) }
            if (deleted) {
                forgetRecent(uri)
                message = R.string.pdf_deleted
            } else {
                message = R.string.delete_failed
            }
        }
    }

    private fun storeRecents(list: List<RecentPdf>) {
        recents = list
        recentStore.save(list)
    }

    fun discard() {
        updatePages(PageList())
        store.clearAll()
    }

    private fun deleteCrop(uri: String, source: String) {
        if (uri != source) store.delete(uri)
    }

    private fun runOn(id: Long, work: suspend () -> Unit) {
        processing = processing + id
        viewModelScope.launch {
            try {
                work()
            } finally {
                processing = processing - id
            }
        }
    }

    private companion object {
        const val KEY_PAGES = "pages"
    }
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Working(val done: Int, val total: Int) : ExportState
    data class Done(val pdf: RecentPdf, val inDownloads: Boolean) : ExportState
}
