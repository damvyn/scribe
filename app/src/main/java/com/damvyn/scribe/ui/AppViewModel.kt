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
import androidx.lifecycle.viewModelScope
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.Draft
import com.damvyn.scribe.pages.DraftStore
import com.damvyn.scribe.pages.PageList
import com.damvyn.scribe.pages.SharedItems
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
import java.time.LocalDateTime
import java.util.UUID

/**
 * Holds the PDF being built (the open draft) and the drafts kept as folders on Home. Lives across
 * screen rotation, so background cropping isn't lost. Every change to the open draft is written
 * to its folder ([DraftStore]), so it also survives closing the app.
 */
class AppViewModel(app: Application, private val saved: SavedStateHandle) : AndroidViewModel(app) {
    private val draftStore = DraftStore(app)

    /** Writes drafts one at a time, in the order of the changes. */
    private val draftIo = Dispatchers.IO.limitedParallelism(1)

    /** The open draft's id (its folder), or null: none open yet (Home, or before the first page). */
    var draftId by mutableStateOf(saved.get<String>(KEY_DRAFT)?.takeIf { Draft.isValidId(it) })
        private set

    /** The open draft's name, shown on Home; also the PDF's default file name. */
    var draftName by mutableStateOf("")
        private set

    /** Drafts with pages, newest first: shown as folders on Home. */
    var drafts by mutableStateOf(emptyList<Draft>())
        private set

    val store = PageStore(app) { draftStore.folder(ensureDraft()) }
    private val processor = PageProcessor(app, store)

    var pages by mutableStateOf(PageList())
        private set

    /** Background jobs (detect, crop) running per draft and page: a retake can start a second one. */
    private var running by mutableStateOf(emptyMap<Pair<String?, Long>, Int>())

    /** The open draft's pages currently being detected or cropped (show a spinner on them). */
    val processing: Set<Long>
        get() = running.keys.filter { it.first == draftId }.mapTo(HashSet()) { it.second }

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

    private var optionsState by mutableStateOf(settings.defaults)

    /** The editor's settings for the open draft; kept with it, so they survive closing the app. */
    var options: PdfOptions
        get() = optionsState
        set(value) {
            optionsState = value
            persist()
        }

    private var fileNameState by mutableStateOf<String?>(null)

    /** The file name typed on the Save screen; null until then (the draft's name is used). */
    var fileName: String?
        get() = fileNameState
        set(value) {
            fileNameState = value
            persist()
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
        // The draft that was open when Android closed the app in the background.
        draftId?.let { id -> draftStore.load(id)?.let(::show) ?: setDraft(null) }
        viewModelScope.launch {
            val list = withContext(draftIo) {
                store.deleteLegacy()
                draftStore.list(keep = draftId)
            }
            drafts = list
        }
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
        persist()
    }

    private fun setDraft(id: String?) {
        draftId = id
        saved[KEY_DRAFT] = id
    }

    /** Shows [draft] in the editor (without writing it back). */
    private fun show(draft: Draft) {
        setDraft(draft.id)
        draftName = draft.name
        pages = draft.pages
        optionsState = draft.options
        fileNameState = draft.fileName
    }

    /** The open draft's id; a new, empty draft (folder) is started if none is open. */
    private fun ensureDraft(): String {
        draftId?.let { return it }
        val id = "${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}"
        setDraft(id)
        draftName = Draft.defaultName(LocalDateTime.now())
        return id
    }

    /** Writes the open draft to its folder and puts it first on Home. */
    private fun persist() {
        val id = draftId ?: return
        val draft = Draft(id, draftName, System.currentTimeMillis(), pages, options, fileName)
        drafts = listOf(draft).filter { !it.pages.isEmpty() } + drafts.filterNot { it.id == id }
        viewModelScope.launch(draftIo) { draftStore.save(draft) }
    }

    /**
     * Applies a background job's result to draft [owner]'s pages: the open pages, or the draft on
     * disk if the user has switched to another one meanwhile.
     */
    private fun updatePagesOf(owner: String?, change: (PageList) -> PageList) {
        if (owner == draftId) {
            updatePages(change(pages))
            return
        }
        if (owner == null) return
        viewModelScope.launch {
            val next = withContext(draftIo) {
                draftStore.load(owner)?.let { it.copy(pages = change(it.pages)) }?.also(draftStore::save)
            } ?: return@launch
            if (owner != draftId) drafts = drafts.map { if (it.id == owner) next else it }
        }
    }

    /** Home → a folder: opens that draft in the editor. False if it is gone. */
    fun openDraft(id: String): Boolean {
        if (id == draftId) return true
        closeDraft()
        val draft = draftStore.load(id)
        if (draft == null || draft.pages.isEmpty()) {
            drafts = drafts.filterNot { it.id == id }
            message = R.string.folder_missing
            return false
        }
        show(draft)
        return true
    }

    /**
     * Leaves the open draft (back to Home): it stays as a folder, unless it has no pages or
     * [delete] is set, then its folder is removed. The next pages start a new draft.
     */
    fun closeDraft(delete: Boolean = false) {
        val id = draftId
        if (id != null && (delete || pages.isEmpty())) {
            drafts = drafts.filterNot { it.id == id }
            viewModelScope.launch(draftIo) { draftStore.delete(id) }
        }
        textJobs.values.forEach { it.cancel() }
        textJobs.clear()
        ocr.release()
        setDraft(null)
        draftName = ""
        pages = PageList()
        optionsState = settings.defaults
        fileNameState = null
    }

    /** Home → folder → Delete: removes the draft and all its photos. */
    fun deleteDraft(id: String) {
        if (id == draftId) {
            closeDraft(delete = true)
        } else {
            drafts = drafts.filterNot { it.id == id }
            viewModelScope.launch(draftIo) { draftStore.delete(id) }
        }
        message = R.string.folder_deleted
    }

    /** Home → folder → Rename. */
    fun renameDraft(id: String, input: String) {
        val name = Draft.cleanName(input) ?: return
        if (id == draftId) {
            draftName = name
            persist()
            return
        }
        val old = drafts.find { it.id == id } ?: return
        val next = old.copy(name = name)
        drafts = drafts.map { if (it.id == id) next else it }
        viewModelScope.launch(draftIo) {
            draftStore.load(id)?.let { draftStore.save(it.copy(name = name)) }
        }
    }

    fun messageShown() {
        message = null
    }

    /** Shared files that weren't images: shown in the middle of the screen until tapped. */
    var shareNotice by mutableStateOf<ShareNotice?>(null)
        private set

    fun shareNoticeShown() {
        shareNotice = null
    }

    /** Set when shared images were added: the editor should open. */
    var editorRequested by mutableStateOf(false)
        private set

    fun editorShown() {
        editorRequested = false
    }

    /** A share that came while a PDF was being saved: added once the save ends. */
    private var pendingShare: SharedItems<Uri>? = null

    /**
     * Images shared from another app (gallery, file manager): copies go into a new folder, which
     * opens in the editor. The PDF that was open stays as a folder on Home.
     */
    fun addShared(shared: SharedItems<Uri>) {
        if (export is ExportState.Working) {
            pendingShare = shared
            return
        }
        if (shared.skipped > 0) shareNotice = ShareNotice(skipped = shared.skipped, added = shared.images.size)
        if (shared.images.isEmpty()) return
        export = ExportState.Idle
        closeDraft()
        addGalleryImages(shared.images.map(Uri::toString))
        editorRequested = true
    }

    /**
     * Images from the gallery: add them now, and crop each to its page in the background, but only
     * when it is clearly a photo of paper on a background. Flat scans and screenshots stay as
     * they are.
     */
    fun addGalleryImages(uris: List<String>) {
        val owner = ensureDraft()
        val folder = draftStore.folder(owner)
        val wanted = uris.distinct()
        viewModelScope.launch {
            // Copied into the draft's folder: the gallery only lends them until the app closes.
            val copies = withContext(Dispatchers.IO) {
                wanted.mapNotNull { uri -> store.import(uri.toUri(), folder)?.let { store.uriFor(it).toString() } }
            }
            if (copies.size < wanted.size) message = R.string.photo_not_saved
            if (copies.isNotEmpty()) addAndAutoCrop(owner, copies, requireBackground = true)
        }
    }

    /** A photo from the built-in camera: add it now, crop it to the page in the background. */
    fun addCameraPhoto(uri: String) = addAndAutoCrop(ensureDraft(), listOf(uri), requireBackground = false)

    /**
     * Adds the photos, then looks for a page in each one (OpenCV) and crops to it. A photo with no
     * clear page (a screenshot, an already-cropped scan) stays as it is; the user can always
     * adjust or undo the crop in Adjust edges.
     */
    private val cropSlots = Semaphore(2)

    private fun addAndAutoCrop(owner: String, uris: List<String>, requireBackground: Boolean) {
        // The user left this draft meanwhile: add the pages to it as they are.
        if (owner != draftId) return updatePagesOf(owner) { it.add(uris) }
        val before = pages.pages.map { it.id }.toSet()
        val next = pages.add(uris)
        if (next === pages) return
        updatePages(next)
        next.pages.filter { it.id !in before }.forEach { page ->
            runOn(page.id) {
                // At most two at a time: each decodes a full-size photo.
                cropSlots.withPermit { processor.autoCrop(page.uri, requireBackground) }?.let { cropped ->
                    // Only if the page still shows this photo (not retaken meanwhile).
                    updatePagesOf(owner) { list -> list.update(page.id) { if (it.source == page.source) it.copy(uri = cropped.uri, corners = cropped.corners) else it } }
                }
            }
        }
    }

    /**
     * Retake: [uri] replaces page [id]'s photo and is cropped to its page in the background, like
     * a new page (gallery photos only when clearly a photo of paper). The old photo's files go.
     */
    fun replacePage(id: Long, uri: String, fromGallery: Boolean) {
        val owner = draftId ?: return
        if (!fromGallery) return replaceWith(owner, id, uri, requireBackground = false)
        val folder = draftStore.folder(owner)
        viewModelScope.launch {
            // A gallery photo is copied into the draft's folder first (see addGalleryImages).
            val copy = withContext(Dispatchers.IO) { store.import(uri.toUri(), folder)?.let { store.uriFor(it).toString() } }
            if (copy == null) message = R.string.photo_not_saved else replaceWith(owner, id, copy, requireBackground = true)
        }
    }

    private fun replaceWith(owner: String, id: Long, uri: String, requireBackground: Boolean) {
        if (owner != draftId) return
        val old = pages.find(id) ?: return
        updatePages(pages.replace(id, uri))
        store.delete(old.uri)
        store.delete(old.source)
        runOn(id) {
            cropSlots.withPermit { processor.autoCrop(uri, requireBackground) }?.let { cropped ->
                // Only if the page still shows this photo (not retaken again meanwhile).
                updatePagesOf(owner) { list -> list.update(id) { if (it.source == uri) it.copy(uri = cropped.uri, corners = cropped.corners) else it } }
            }
        }
    }

    /** Retake with Google's scanner: its page is already cropped; copy it into the app's folder. */
    fun replaceWithScanned(id: Long, scanned: Uri) {
        val owner = draftId ?: return
        val folder = draftStore.folder(owner)
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) { store.import(scanned, folder)?.let { store.uriFor(it).toString() } }
            if (uri == null) {
                message = R.string.photo_not_saved
                return@launch
            }
            if (owner != draftId) return@launch
            val old = pages.find(id) ?: return@launch
            updatePages(pages.replace(id, uri))
            store.delete(old.uri)
            store.delete(old.source)
        }
    }

    /** Pages from Google's scanner, already cropped: copy them into the app's own folder. */
    fun addScannedPages(scanned: List<Uri>) {
        val owner = ensureDraft()
        val folder = draftStore.folder(owner)
        viewModelScope.launch {
            val uris = withContext(Dispatchers.IO) {
                scanned.mapNotNull { store.import(it, folder) }.map { store.uriFor(it).toString() }
            }
            if (uris.size < scanned.size) message = R.string.photo_not_saved
            updatePagesOf(owner) { it.add(uris) }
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
        val owner = draftId
        runOn(id) {
            val uri = processor.crop(page.source, corners)
            if (uri == null) {
                message = R.string.crop_failed
            } else {
                updatePagesOf(owner) { list -> list.update(id) { it.copy(uri = uri, corners = corners) } }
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
            pendingShare?.let {
                pendingShare = null
                if (export is ExportState.Done) message = R.string.pdf_saved
                addShared(it)
            }
        }
    }

    /** Done screen → Back to edit: keep the pages and options. */
    fun exportFinished() {
        export = ExportState.Idle
    }

    /** Done screen → Finish: the PDF is saved; its folder and photos go, the next pages start fresh. */
    fun finish() {
        export = ExportState.Idle
        closeDraft(delete = true)
    }

    fun updateSettings(new: AppSettings) {
        if (!new.allowDownloads) cancelDownloads()
        val themeChanged = new.theme != settings.theme
        settings = new
        settingsStore.save(new)
        if (themeChanged) applyNightMode(new.theme)
        // A PDF already in progress keeps what the user chose for it; otherwise start from the new defaults.
        if (draftId == null) optionsState = new.defaults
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

    /** The folder a saved PDF is in (for "Remove from list"), or null if unknown. */
    suspend fun pdfFolder(uri: String): String? = withContext(Dispatchers.IO) { exporter.folderOf(uri.toUri()) }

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

    /** Runs [work] for page [id] of the open draft, with a spinner on the page while it runs. */
    private fun runOn(id: Long, work: suspend () -> Unit) {
        val key = draftId to id
        running = running + (key to (running[key] ?: 0) + 1)
        viewModelScope.launch {
            try {
                work()
            } finally {
                val left = (running[key] ?: 1) - 1
                running = if (left > 0) running + (key to left) else running - key
            }
        }
    }

    private companion object {
        const val KEY_DRAFT = "draft"
    }
}

/** [skipped] shared files weren't images; [added] images were added. */
data class ShareNotice(val skipped: Int, val added: Int)

sealed interface ExportState {
    data object Idle : ExportState
    data class Working(val done: Int, val total: Int) : ExportState
    data class Done(val pdf: RecentPdf, val inDownloads: Boolean) : ExportState
}
