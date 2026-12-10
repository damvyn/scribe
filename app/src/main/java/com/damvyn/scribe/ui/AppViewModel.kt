package com.damvyn.scribe.ui

import androidx.core.net.toUri
import android.app.Application
import android.app.UiModeManager
import com.damvyn.scribe.settings.ThemeChoice
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import com.damvyn.scribe.settings.AppSettings
import com.damvyn.scribe.settings.SettingsStore
import com.damvyn.scribe.settings.pdfOptionsFromMap
import com.damvyn.scribe.settings.toMap
import androidx.lifecycle.viewModelScope
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.PageList
import com.damvyn.scribe.pages.PageProcessor
import com.damvyn.scribe.pages.PageStore
import com.damvyn.scribe.pages.Quad
import com.damvyn.scribe.pdf.Adjust
import com.damvyn.scribe.pdf.PdfExporter
import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.pdf.RecentPdf
import com.damvyn.scribe.pdf.RecentStore
import com.damvyn.scribe.pdf.sanitizePdfFileName
import android.os.Build
import android.os.LocaleList
import androidx.compose.runtime.snapshotFlow
import com.damvyn.scribe.ocr.OcrEngine
import com.damvyn.scribe.ocr.OcrLanguages
import com.damvyn.scribe.ocr.OcrPage
import com.damvyn.scribe.ocr.PackDownloader
import kotlinx.coroutines.Job
import com.damvyn.scribe.pages.Page
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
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

    private val settingsStore = SettingsStore(app)

    /** Settings screen: camera, theme and the defaults for new PDFs. */
    var settings by mutableStateOf(settingsStore.load())
        private set

    private var optionsState by mutableStateOf(
        saved.get<HashMap<String, String>>(KEY_OPTIONS)?.let { pdfOptionsFromMap(it) } ?: settings.defaults,
    )

    /**
     * Save screen settings, kept while the user goes back to edit and saves again. Saved with the
     * page list, so they also survive Android closing the app in the background.
     */
    var options: PdfOptions
        get() = optionsState
        set(value) {
            optionsState = value
            saved[KEY_OPTIONS] = HashMap(value.toMap())
        }

    private var fileNameState by mutableStateOf(saved.get<String>(KEY_FILE_NAME))

    /** The file name typed on the Save screen; null until then (a dated default is used). */
    var fileName: String?
        get() = fileNameState
        set(value) {
            fileNameState = value
            saved[KEY_FILE_NAME] = value
        }

    private val ocr = OcrEngine(app)

    /** At most two pages recognised at a time: each takes a full CPU core and ~40 MB. */
    private val ocrSlots = Semaphore(2)

    /** Recognised (or being recognised) text, by [textKey]: page image, rotation and languages. */
    private val textJobs = mutableMapOf<String, Deferred<OcrPage?>>()

    /** Pages whose text is still being recognised (shown in the File tab). */
    var textPending by mutableIntStateOf(0)
        private set

    /** Languages whose pack is in the app or downloaded, in the order of [OcrLanguages.PACKS]. */
    var ocrInstalled by mutableStateOf(installedPacks())
        private set

    private fun installedPacks(): List<String> {
        val here = OcrLanguages.BUNDLED.toSet() + ocr.installed()
        return OcrLanguages.AVAILABLE.keys.filter { it in here }
    }

    /** Language downloads running, with their progress (0..1). */
    var downloads by mutableStateOf(emptyMap<String, Float>())
        private set

    private val downloader = PackDownloader(ocr.packDir)
    private val downloadJobs = mutableMapOf<String, Job>()

    /** Downloads a language (only while the user allows downloads) and starts using it. */
    fun downloadLanguage(code: String) {
        val pack = OcrLanguages.pack(code) ?: return
        if (!settings.allowDownloads || code in downloads || code in ocrInstalled) return
        downloads = downloads + (code to 0f)
        downloadJobs[code] = viewModelScope.launch {
            val ok = try {
                downloader.download(pack) { p -> viewModelScope.launch { if (code in downloads) downloads = downloads + (code to p) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                false
            } finally {
                downloads = downloads - code
                downloadJobs.remove(code)
            }
            if (ok) {
                ocrInstalled = installedPacks()
                updateSettings(settings.copy(ocrLanguages = (ocrLanguages() + code).distinct()))
            } else {
                message = R.string.download_failed
            }
        }
    }

    /** Deletes a downloaded language and stops using it. */
    fun deleteLanguage(code: String) {
        if (!ocr.delete(code)) return
        ocrInstalled = installedPacks()
        val left = settings.ocrLanguages - code
        updateSettings(settings.copy(ocrLanguages = left))
    }

    private fun cancelDownloads() {
        downloadJobs.values.forEach { it.cancel() }
    }

    /** The languages to recognise: the user's choice, or the phone's languages that are installed. */
    fun ocrLanguages(): List<String> {
        val installed = ocrInstalled.toSet()
        val chosen = settings.ocrLanguages.filter { it in installed }
        if (chosen.isNotEmpty()) return chosen
        val locales = LocaleList.getDefault()
        return OcrLanguages.defaults((0 until locales.size()).map { locales[it].language }, installed)
    }

    private fun textKey(page: Page, languages: List<String>) = "${page.uri}|${page.rotation}|${languages.joinToString("+")}"

    /** The text of [page] in [languages]: already recognised, being recognised, or started now. */
    private fun textJob(page: Page, languages: List<String>): Deferred<OcrPage?> =
        textJobs.getOrPut(textKey(page, languages)) {
            textPending++
            viewModelScope.async(Dispatchers.Default) {
                try {
                    ocrSlots.withPermit {
                        val image = exporter.ocrImage(page) ?: return@withPermit null
                        try { ocr.recognize(image, languages) } finally { image.recycle() }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null // no text for this page; the PDF is still saved
                } catch (e: OutOfMemoryError) {
                    null
                } finally {
                    withContext(NonCancellable + Dispatchers.Main) { textPending-- }
                }
            }
        }

    /**
     * Starts recognition for every ready page (not while it is still being cropped) when the PDF
     * is searchable, and drops text that no page shows any more.
     */
    private fun scheduleText() {
        val languages = ocrLanguages()
        val wanted = if (options.searchable) pages.pages.filter { it.id !in processing } else emptyList()
        val keys = wanted.map { textKey(it, languages) }.toSet()
        val shown = pages.pages.map { textKey(it, languages) }.toSet()
        // Keep what is wanted, and finished text of pages still shown (e.g. switched off and on
        // again). Stop the rest: a cancelled job must not stay, Save would wait on it.
        textJobs.entries.removeAll { (key, job) ->
            val drop = key !in keys && (key !in shown || !job.isCompleted)
            if (drop) job.cancel()
            drop
        }
        wanted.forEach { textJob(it, languages) }
    }

    init {
        applyNightMode(settings.theme)
        // Leftover photos from an earlier session with no PDF in progress.
        if (pages.isEmpty()) store.clearAll()
        // Searchable PDF: recognise each page's text in the background as soon as it is ready.
        viewModelScope.launch {
            snapshotFlow { Triple(pages.pages, options.searchable, processing) to (settings.ocrLanguages to ocrInstalled) }
                .collect { scheduleText() }
        }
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

    /**
     * Images from the gallery: add them now, and crop each to its page in the background, but only
     * when it is clearly a photo of paper on a background. Flat scans and screenshots stay as
     * they are.
     */
    fun addGalleryImages(uris: List<String>) = addAndAutoCrop(uris, requireBackground = true)

    /** A photo from the built-in camera: add it now, crop it to the page in the background. */
    fun addCameraPhoto(uri: String) = addAndAutoCrop(listOf(uri), requireBackground = false)

    /**
     * Adds the photos, then looks for a page in each one (OpenCV) and crops to it. A photo with no
     * clear page (a screenshot, an already-cropped scan) stays as it is; the user can always
     * adjust or undo the crop in Adjust edges.
     */
    private val cropSlots = Semaphore(2)

    private fun addAndAutoCrop(uris: List<String>, requireBackground: Boolean) {
        val before = pages.pages.map { it.id }.toSet()
        val next = pages.add(uris)
        if (next === pages) return
        updatePages(next)
        next.pages.filter { it.id !in before }.forEach { page ->
            runOn(page.id) {
                // At most two at a time: each decodes a full-size photo.
                cropSlots.withPermit { processor.autoCrop(page.uri, requireBackground) }?.let { cropped ->
                    // Only if the page still shows this photo (not retaken meanwhile).
                    updatePages(pages.update(page.id) { if (it.source == page.source) it.copy(uri = cropped.uri, corners = cropped.corners) else it })
                }
            }
        }
    }

    /**
     * Retake: [uri] replaces page [id]'s photo and is cropped to its page in the background, like
     * a new page (gallery photos only when clearly a photo of paper). The old photo's files go.
     */
    fun replacePage(id: Long, uri: String, fromGallery: Boolean) {
        val old = pages.find(id) ?: return
        updatePages(pages.replace(id, uri))
        store.delete(old.uri)
        store.delete(old.source)
        runOn(id) {
            cropSlots.withPermit { processor.autoCrop(uri, requireBackground = fromGallery) }?.let { cropped ->
                // Only if the page still shows this photo (not retaken again meanwhile).
                updatePages(pages.update(id) { if (it.source == uri) it.copy(uri = cropped.uri, corners = cropped.corners) else it })
            }
        }
    }

    /** Retake with Google's scanner: its page is already cropped; copy it into the app's folder. */
    fun replaceWithScanned(id: Long, scanned: Uri) {
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) { store.import(scanned)?.let { store.uriFor(it).toString() } }
            if (uri == null) {
                message = R.string.photo_not_saved
                return@launch
            }
            val old = pages.find(id) ?: return@launch
            updatePages(pages.replace(id, uri))
            store.delete(old.uri)
            store.delete(old.source)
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
        val toSave = pages.pages
        export = ExportState.Working(0, toSave.size)
        // Pages not recognised yet start now; saving waits for each page's text in turn.
        val languages = ocrLanguages()
        val texts = if (options.searchable) toSave.associate { it.id to textJob(it, languages) } else emptyMap()
        viewModelScope.launch {
            try {
                val saved = exporter.save(toSave, options, fileName, target, text = { texts[it.id]?.await() }) { done ->
                    export = ExportState.Working(done, toSave.size)
                }
                val pdf = RecentPdf(saved.uri.toString(), saved.name, toSave.size, saved.sizeBytes, System.currentTimeMillis())
                storeRecents(RecentPdf.add(recents, pdf))
                // The pages stay until Finish, so the user can go back, fix a page and save again.
                export = ExportState.Done(pdf, inDownloads = target == null)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                export = ExportState.Idle
                message = R.string.save_failed
            }
        }
    }

    /** Done screen → Back to edit: keep the pages and options. */
    fun exportFinished() {
        export = ExportState.Idle
    }

    /** Done screen → Finish: the PDF is saved; free the photos and start fresh next time. */
    fun finish() {
        export = ExportState.Idle
        discard()
    }

    fun updateSettings(new: AppSettings) {
        if (!new.allowDownloads) cancelDownloads()
        val themeChanged = new.theme != settings.theme
        settings = new
        settingsStore.save(new)
        if (themeChanged) applyNightMode(new.theme)
        // A PDF already in progress keeps what the user chose for it; otherwise start from the new defaults.
        if (pages.isEmpty()) options = new.defaults
    }

    fun rotatePage(id: Long) = updatePages(pages.rotate(id))

    /** Adjust tab, "This page": only this page gets [adjust]. */
    fun adjustPage(id: Long, adjust: Adjust) = updatePages(pages.adjust(id, adjust.clamped()))

    /** Adjust tab, "All pages": [adjust] becomes the default and every page follows it. */
    fun adjustAllPages(adjust: Adjust) {
        options = options.copy(adjust = adjust.clamped())
        updatePages(pages.clearAdjustments())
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

    /** Drops the PDF in progress: its pages, its Save options and its file name. */
    fun discard() {
        textJobs.values.forEach { it.cancel() }
        textJobs.clear()
        ocr.release()
        options = settings.defaults
        fileName = null
        updatePages(PageList())
        store.clearAll()
    }

    /**
     * Tells Android the app's own light/dark choice. Android remembers it, so the startup screen
     * and window background (values / values-night) match the theme before Compose draws.
     * Android 12+ only: on 10 and 11 the startup background follows the phone, and Compose still
     * draws the chosen theme.
     */
    private fun applyNightMode(theme: ThemeChoice) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val mode = when (theme) {
            ThemeChoice.System -> UiModeManager.MODE_NIGHT_AUTO
            ThemeChoice.Light -> UiModeManager.MODE_NIGHT_NO
            ThemeChoice.Dark -> UiModeManager.MODE_NIGHT_YES
        }
        val uiMode = getApplication<Application>().getSystemService(UiModeManager::class.java)
        uiMode?.setApplicationNightMode(mode)
    }

    private fun deleteCrop(uri: String, source: String) {
        if (uri != source) store.delete(uri)
    }

    override fun onCleared() {
        ocr.release()
    }

    /** Jobs running per page: a retake can start a second job before the first one ends. */
    private val jobs = mutableMapOf<Long, Int>()

    private fun runOn(id: Long, work: suspend () -> Unit) {
        jobs[id] = (jobs[id] ?: 0) + 1
        processing = processing + id
        viewModelScope.launch {
            try {
                work()
            } finally {
                val left = (jobs[id] ?: 1) - 1
                if (left > 0) {
                    jobs[id] = left
                } else {
                    jobs.remove(id)
                    processing = processing - id
                }
            }
        }
    }

    private companion object {
        const val KEY_PAGES = "pages"
        const val KEY_OPTIONS = "options"
        const val KEY_FILE_NAME = "file_name"
    }
}

sealed interface ExportState {
    data object Idle : ExportState
    data class Working(val done: Int, val total: Int) : ExportState
    data class Done(val pdf: RecentPdf, val inDownloads: Boolean) : ExportState
}
