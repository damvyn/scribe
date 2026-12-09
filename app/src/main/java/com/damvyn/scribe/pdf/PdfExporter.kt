package com.damvyn.scribe.pdf

import androidx.core.graphics.scale
import androidx.core.net.toUri
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.OpenableColumns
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
        pages: List<String>,
        options: PdfOptions,
        fileName: String,
        target: Uri?,
        onProgress: (done: Int) -> Unit,
    ): Saved = withContext(Dispatchers.IO) {
        val uri = target ?: newDownload(fileName)
        try {
            val stream = resolver.openOutputStream(uri, "wt") ?: error("Cannot write $uri")
            stream.use { write(pages, options, fileName.removeSuffix(".pdf"), it, onProgress) }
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

    private suspend fun write(pages: List<String>, options: PdfOptions, title: String, out: OutputStream, onProgress: (Int) -> Unit) {
        val writer = PdfWriter(out)
        val maxSide = maxImageSide(options.pageSize, options.dpi)
        pages.forEachIndexed { i, page ->
            coroutineContext.ensureActive()
            val bitmap = decode(page, maxSide) ?: error("Cannot read page ${i + 1}")
            try {
                val place = placeImage(options.pageSize, bitmap.width, bitmap.height, options.margins)
                val image = when (options.color) {
                    ColorMode.Original -> {
                        val jpeg = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.JPEG, options.quality.jpegQuality, jpeg)
                        PdfImage.jpeg(jpeg.toByteArray(), bitmap.width, bitmap.height)
                    }
                    ColorMode.BlackWhite -> {
                        val gray = BlackWhite.convert(bitmap) ?: error("Black & white conversion unavailable")
                        PdfImage.bilevel(packBits(gray, bitmap.width, bitmap.height), bitmap.width, bitmap.height)
                    }
                }
                writer.addPage(image, place)
            } finally {
                bitmap.recycle()
            }
            onProgress(i + 1)
        }
        writer.finish(title)
    }

    /** A small picture of how [uri] will look in the PDF with [color]. */
    suspend fun preview(uri: String, color: ColorMode, maxSide: Int = 700): Bitmap? = withContext(Dispatchers.Default) {
        val bitmap = decode(uri, maxSide) ?: return@withContext null
        if (color == ColorMode.Original) return@withContext bitmap
        val gray = BlackWhite.convert(bitmap)
        val w = bitmap.width
        val h = bitmap.height
        bitmap.recycle()
        gray ?: return@withContext null
        val pixels = IntArray(w * h) { if ((gray[it].toInt() and 0xFF) >= 128) -1 else 0xFF000000.toInt() }
        Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888)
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

    /** True if the saved PDF still exists (the user may have deleted it). */
    fun exists(uri: Uri): Boolean = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { it.moveToFirst() } ?: false
    }.getOrDefault(false)

    companion object {
        const val FOLDER = "Scribe"
    }
}
