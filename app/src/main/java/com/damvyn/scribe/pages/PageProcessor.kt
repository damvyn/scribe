package com.damvyn.scribe.pages

import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/** Detects the page in a photo and cuts it out as a straight, flat image. */
class PageProcessor(context: Context, private val store: PageStore) {
    private val resolver = context.applicationContext.contentResolver

    data class Cropped(val uri: String, val corners: Quad)

    suspend fun detect(source: String, requireBackground: Boolean = false): Quad? = withContext(Dispatchers.Default) {
        val small = decode(source, maxSide = 1000) ?: return@withContext null
        try {
            DocumentDetector.detect(small, requireBackground)
        } finally {
            small.recycle()
        }
    }

    /**
     * Detects and crops; null if no page was found (the photo is then used as it is).
     * [requireBackground]: see [DocumentDetector.detect].
     */
    suspend fun autoCrop(source: String, requireBackground: Boolean = false): Cropped? {
        val corners = detect(source, requireBackground) ?: return null
        val uri = crop(source, corners) ?: return null
        return Cropped(uri, corners)
    }

    /** Cuts [corners] out of [source], straightens it, and saves it as a new JPEG. */
    suspend fun crop(source: String, corners: Quad): String? = withContext(Dispatchers.Default) {
        runCatching {
            // Full resolution of a 12 MP photo: small print needs every pixel.
            val photo = decode(source, maxSide = 4000) ?: return@withContext null
            val page = warp(photo, corners)
            photo.recycle()
            // Next to its photo: the user may have switched to another folder meanwhile.
            val file = store.newPhotoFile(prefix = "crop", nextTo = source)
            file.outputStream().use { page.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            page.recycle()
            store.uriFor(file).toString()
        }.getOrNull()
    }

    private fun warp(photo: Bitmap, q: Quad): Bitmap {
        val w = photo.width
        val h = photo.height
        val (outW, outH) = outputSize(q, w, h)
        val from = q.corners.flatMap { listOf(it.x * w, it.y * h) }.toFloatArray()
        val to = floatArrayOf(0f, 0f, outW.toFloat(), 0f, outW.toFloat(), outH.toFloat(), 0f, outH.toFloat())
        val matrix = Matrix().apply { setPolyToPoly(from, 0, to, 0, 4) }
        val out = createBitmap(outW, outH)
        Canvas(out).drawBitmap(photo, matrix, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        return out
    }

    /**
     * Decodes into normal memory (OpenCV and Canvas can't use hardware bitmaps), scaled down so
     * the longest side is at most [maxSide]. ImageDecoder applies the EXIF rotation, so the
     * normalized corners always refer to the upright photo.
     */
    private fun decode(source: String, maxSide: Int): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, source.toUri())) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val w = info.size.width
            val h = info.size.height
            val longest = maxOf(w, h)
            if (longest > maxSide) {
                val f = maxSide.toFloat() / longest
                decoder.setTargetSize((w * f).roundToInt().coerceAtLeast(1), (h * f).roundToInt().coerceAtLeast(1))
            }
        }
    }.getOrNull()
}
