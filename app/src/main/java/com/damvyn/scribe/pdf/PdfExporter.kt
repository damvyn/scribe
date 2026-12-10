package com.damvyn.scribe.pdf

import androidx.core.graphics.scale
import androidx.core.net.toUri
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
import com.damvyn.scribe.ocr.OcrPage
import com.damvyn.scribe.pages.Page
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.OutputStream
import kotlin.coroutines.coroutineContext
import kotlin.math.roundToInt

/** Renders page images into a PDF and saves it to Downloads/Scribe or a chosen document. */
class PdfExporter(context: Context) {
    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    data class Saved(val uri: Uri, val name: String, val sizeBytes: Long)

    /**
     * Writes the PDF. With [target] null it goes to Downloads/Scribe as [fileName]
     * (Android adds " (1)" if the name is taken); otherwise into the document the user chose.
     */
    suspend fun save(
        pages: List<Page>,
        options: PdfOptions,
        fileName: String,
        target: Uri?,
        text: suspend (Page) -> OcrPage? = { null },
        onProgress: (done: Int) -> Unit,
    ): Saved = withContext(Dispatchers.IO) {
        val uri = target ?: newDownload(fileName)
        try {
            val stream = resolver.openOutputStream(uri, "wt") ?: error("Cannot write $uri")
            stream.use { write(pages, options, fileName.removeSuffix(".pdf"), it, text, onProgress) }
            if (target == null) {
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
            }
            val (name, size) = nameAndSize(uri, fileName)
            Saved(uri, name, size)
        } catch (e: Throwable) {
            if (target == null) runCatching { resolver.delete(uri, null, null) }
            throw e
        }
    }

    private suspend fun write(
        pages: List<Page>,
        options: PdfOptions,
        title: String,
        out: OutputStream,
        text: suspend (Page) -> OcrPage?,
        onProgress: (Int) -> Unit,
    ) {
        val writer = PdfWriter(out)
        pages.forEachIndexed { i, page ->
            coroutineContext.ensureActive()
            // Usually recognised in the background already; otherwise this waits for it.
            val words = if (options.searchable) text(page)?.words.orEmpty() else emptyList()
            val adjust = page.adjust ?: options.adjust
            val bitmap = decode(page, maxImageSide(options.pageSize, options.dpi(adjust))) ?: error("Cannot read page ${i + 1}")
            val w = bitmap.width
            val h = bitmap.height
            val place = placeImage(options.pageSize, w, h, options.margins)
            val image = if (options.color == ColorMode.BlackWhite) {
                val bw = try { BlackWhite.blackWhite(bitmap, options.darkness) } finally { bitmap.recycle() }
                PdfImage.bilevel(packBits(bw ?: error("Filter unavailable"), w, h), w, h)
            } else {
                val filtered = filter(bitmap, options, adjust) ?: error("Filter unavailable")
                try { jpeg(filtered, options) } finally { filtered.recycle() }
            }
            writer.addPage(image, place, words)
            onProgress(i + 1)
        }
        writer.finish(title)
    }

    /**
     * Original or Grayscale [bitmap] with the page's [adjust]ments, as it goes into the PDF. Takes
     * over [bitmap] (recycles it if it makes a new one). Null if OpenCV is missing.
     */
    private fun filter(bitmap: Bitmap, options: PdfOptions, adjust: Adjust): Bitmap? {
        val a = adjust.clamped()
        return when (options.color) {
            ColorMode.Original -> {
                // Enhance sharpens on its own, so the sharpness slider goes to it instead.
                val base = if (a.enhance) Enhance.enhance(bitmap, a.strength, a.sharpness).also { bitmap.recycle() } else bitmap
                base ?: return null
                val out = Adjustments.color(base, a.brightness, a.contrast, if (a.enhance) 0f else a.sharpness)
                if (out !== base) base.recycle()
                out
            }
            ColorMode.Grayscale, ColorMode.BlackWhite -> {
                val w = bitmap.width
                val h = bitmap.height
                val gray = try { BlackWhite.grayscale(bitmap, options.darkness) } finally { bitmap.recycle() } ?: return null
                Adjustments.gray(gray, w, h, a.brightness, a.contrast, a.sharpness)?.let { grayBitmap(it, w, h) }
            }
        }
    }

    private fun jpeg(bitmap: Bitmap, options: PdfOptions): PdfImage {
        val jpeg = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, options.quality.jpegQuality, jpeg)
        return PdfImage.jpeg(jpeg.toByteArray(), bitmap.width, bitmap.height)
    }

    /**
     * [page] as it will look in the PDF with [options]: same rotation, filter and resolution
     * (capped at [maxSide]), so zooming into the preview shows the pixels that go into the PDF.
     */
    suspend fun preview(page: Page, options: PdfOptions, maxSide: Int = 2800): Bitmap? = withContext(Dispatchers.Default) {
        val adjust = page.adjust ?: options.adjust
        val bitmap = decode(page, minOf(maxSide, maxImageSide(options.pageSize, options.dpi(adjust)))) ?: return@withContext null
        if (options.color != ColorMode.BlackWhite) return@withContext filter(bitmap, options, adjust)
        val w = bitmap.width
        val h = bitmap.height
        val bw = try { BlackWhite.blackWhite(bitmap, options.darkness) } finally { bitmap.recycle() }
        bw?.let { grayBitmap(it, w, h) }
    }

    /**
     * [page] prepared for text recognition: upright and rotated like in the PDF, about 250 dpi on
     * an A4 page, and in paper-normalised grayscale (shadows and tinted paper evened out), which
     * is what Tesseract reads best. Null if the photo can't be read.
     */
    suspend fun ocrImage(page: Page): Bitmap? = withContext(Dispatchers.Default) {
        val bitmap = decode(page, OCR_MAX_SIDE) ?: return@withContext null
        val w = bitmap.width
        val h = bitmap.height
        val gray = BlackWhite.grayscale(bitmap) ?: return@withContext bitmap // no OpenCV: as it is
        bitmap.recycle()
        grayBitmap(gray, w, h)
    }

    /** One byte per pixel (0 black … 255 white) as an opaque bitmap. */
    private fun grayBitmap(gray: ByteArray, w: Int, h: Int): Bitmap {
        val pixels = IntArray(w * h) {
            val v = gray[it].toInt() and 0xFF
            (0xFF shl 24) or (v shl 16) or (v shl 8) or v
        }
        return Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
    }

    /** Decodes [page] upright and turned by its rotation, longest side at most [maxSide]. */
    private fun decode(page: Page, maxSide: Int): Bitmap? {
        val bitmap = decode(page.uri, maxSide) ?: return null
        if (page.rotation == 0) return bitmap
        val turned = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(page.rotation.toFloat()) }, true)
        if (turned !== bitmap) bitmap.recycle()
        return turned
    }

    /** Decodes upright (EXIF applied), scaled so the longest side is at most [maxSide]. */
    private fun decode(uri: String, maxSide: Int): Bitmap? {
        val decoded = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri.toUri())) { d, info, _ ->
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                // Power-of-two step first (cheap, same for both sides whatever the rotation).
                val longest = maxOf(info.size.width, info.size.height)
                var sample = 1
                while (longest / (sample * 2) >= maxSide) sample *= 2
                d.setTargetSampleSize(sample)
            }
        }.getOrNull() ?: return null
        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= maxSide && decoded.config == Bitmap.Config.ARGB_8888) return decoded
        val f = minOf(1f, maxSide.toFloat() / longest)
        val scaled = decoded.scale(
            (decoded.width * f).roundToInt().coerceAtLeast(1),
            (decoded.height * f).roundToInt().coerceAtLeast(1),
        ).copy(Bitmap.Config.ARGB_8888, false)
        decoded.recycle()
        return scaled
    }

    private fun newDownload(fileName: String): Uri {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/$FOLDER")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        return resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("Cannot create the file in Downloads")
    }

    private fun nameAndSize(uri: Uri, fallback: String): Pair<String, Long> =
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) (c.getString(0) ?: fallback) to c.getLong(1) else null
            }
        }.getOrNull() ?: (fallback to 0L)

    /**
     * Renames a saved PDF. Works for files in Downloads/Scribe (MediaStore) and for files saved to
     * a chosen location (Storage Access Framework). Returns the new uri and name, or null if the
     * file can't be renamed (e.g. it was saved by an earlier install of the app).
     */
    fun rename(uri: Uri, newName: String): Pair<Uri, String>? = runCatching {
        val newUri = if (DocumentsContract.isDocumentUri(appContext, uri)) {
            DocumentsContract.renameDocument(resolver, uri, newName) ?: uri
        } else {
            val values = ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, newName) }
            if (resolver.update(uri, values, null, null) == 0) return null
            uri
        }
        newUri to nameAndSize(newUri, newName).first
    }.getOrNull()

    /** Deletes a saved PDF file. True if it is gone (also when it was already deleted). */
    fun delete(uri: Uri): Boolean = runCatching {
        if (DocumentsContract.isDocumentUri(appContext, uri)) {
            DocumentsContract.deleteDocument(resolver, uri)
        } else {
            resolver.delete(uri, null, null) > 0
        }
    }.getOrDefault(false) || !exists(uri)

    /**
     * The folder a saved PDF is in, as a path ("Download/Scribe", or "Documents/Scans" for a place
     * the user picked), or null if Android doesn't say.
     */
    fun folderOf(uri: Uri): String? = runCatching {
        if (DocumentsContract.isDocumentUri(appContext, uri)) {
            // Phone storage documents have ids like "primary:Scans/Invoice.pdf"; other providers' ids mean nothing.
            DocumentsContract.getDocumentId(uri).substringAfter(':', "").substringBeforeLast('/', "")
        } else {
            resolver.query(uri, arrayOf(MediaStore.MediaColumns.RELATIVE_PATH), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }
    }.getOrNull()?.trim('/')?.ifBlank { null }

    /** True if the saved PDF still exists (the user may have deleted it). */
    fun exists(uri: Uri): Boolean = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    companion object {
        /** Long side of the image given to text recognition: ~250 dpi on A4, enough for normal print. */
        private const val OCR_MAX_SIDE = 3000

        const val FOLDER = "Scribe"
    }
}
