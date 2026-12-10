package com.damvyn.scribe.ocr

import android.content.Context
import android.graphics.Bitmap
import com.googlecode.tesseract.android.TessBaseAPI
import java.io.File

/**
 * Text recognition with Tesseract 5 (Tesseract4Android, Apache 2.0). Language packs live in
 * files/tessdata: the bundled ones are copied there from the APK's assets on first use, downloaded
 * ones are saved there directly.
 *
 * A TessBaseAPI is not thread-safe and loading a language takes a moment, so each call to
 * [recognize] borrows an engine for the languages asked for, and returns it for the next page.
 */
class OcrEngine(context: Context) {
    private val appContext = context.applicationContext

    /** The folder that holds "tessdata" (Tesseract wants the parent). */
    private val dataRoot = File(appContext.filesDir, "ocr")
    val packDir = File(dataRoot, "tessdata")

    private val idle = mutableListOf<Pair<String, TessBaseAPI>>()

    /** Copies the bundled packs out of the APK once (again only if the file is missing or cut short). */
    @Synchronized
    fun installBundled() {
        packDir.mkdirs()
        for (code in OcrLanguages.BUNDLED) {
            val target = packFile(code)
            val asset = "tessdata/$code.traineddata"
            val size = runCatching { appContext.assets.openFd(asset).use { it.length } }.getOrDefault(-1L)
            if (target.exists() && (size < 0 || target.length() == size)) continue
            val part = File(packDir, "$code.traineddata.part")
            appContext.assets.open(asset).use { input -> part.outputStream().use { input.copyTo(it) } }
            part.renameTo(target)
        }
    }

    fun packFile(code: String) = File(packDir, "$code.traineddata")

    /** Removes a downloaded pack (bundled ones stay). Frees the engines that may have it loaded. */
    fun delete(code: String): Boolean {
        if (code in OcrLanguages.BUNDLED) return false
        release()
        return packFile(code).delete()
    }

    /** Languages whose pack is here, by code. */
    fun installed(): Set<String> =
        packDir.listFiles { f -> f.name.endsWith(".traineddata") }
            ?.map { it.name.removeSuffix(".traineddata") }
            ?.filter { it in OcrLanguages.AVAILABLE }
            ?.toSet()
            .orEmpty()

    /**
     * Recognises the words in [bitmap] (best a clean grayscale page, ~300 dpi) in [languages].
     * Returns null if no language is usable or Tesseract fails. Slow (seconds): call off the main thread.
     */
    fun recognize(bitmap: Bitmap, languages: List<String>): OcrPage? {
        installBundled()
        val arg = OcrLanguages.argument(languages, installed())
        if (arg.isEmpty()) return null
        val api = borrow(arg) ?: return null
        var broken = false
        try {
            api.setPageSegMode(TessBaseAPI.PageSegMode.PSM_AUTO)
            api.setImage(bitmap)
            api.getUTF8Text() // runs the recognition
            val words = mutableListOf<Pair<String, IntArray>>()
            val it = api.resultIterator ?: return OcrPage.EMPTY
            try {
                it.begin()
                do {
                    val text = it.getUTF8Text(TessBaseAPI.PageIteratorLevel.RIL_WORD) ?: continue
                    val r = it.getBoundingRect(TessBaseAPI.PageIteratorLevel.RIL_WORD)
                    words += text to intArrayOf(r.left, r.top, r.right, r.bottom)
                } while (it.next(TessBaseAPI.PageIteratorLevel.RIL_WORD))
            } finally {
                it.delete()
            }
            return OcrPage.fromPixels(bitmap.width, bitmap.height, words)
        } catch (e: RuntimeException) {
            broken = true
            return null
        } finally {
            api.clear()
            if (broken) api.recycle() else giveBack(arg, api)
        }
    }

    @Synchronized
    private fun take(arg: String): TessBaseAPI? {
        val i = idle.indexOfFirst { it.first == arg }
        return if (i >= 0) idle.removeAt(i).second else null
    }

    private fun borrow(arg: String): TessBaseAPI? {
        take(arg)?.let { return it }
        val api = TessBaseAPI()
        if (!api.init(dataRoot.absolutePath, arg)) {
            api.recycle()
            return null
        }
        return api
    }

    @Synchronized
    private fun giveBack(arg: String, api: TessBaseAPI) {
        // Keep at most two (the two pages recognised at a time); an engine for other languages goes.
        idle.removeAll { (a, old) -> (a != arg).also { if (it) old.recycle() } }
        if (idle.size >= 2) api.recycle() else idle += arg to api
    }

    /** Frees every idle engine (their language models take tens of MB each). */
    @Synchronized
    fun release() {
        idle.forEach { it.second.recycle() }
        idle.clear()
    }
}
