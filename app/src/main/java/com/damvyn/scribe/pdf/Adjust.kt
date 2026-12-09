package com.damvyn.scribe.pdf

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.CvType
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * The Adjust tab's settings for a page (or the default for all pages, in [PdfOptions.adjust]).
 * [enhance] and [strength] are for Original colour only ([Enhance]); [brightness] and [contrast]
 * (-1 to 1, 0 = unchanged) and [sharpness] (0 to 1) work for Original and Grayscale. Black & White
 * has its own lighter ↔ darker slider on the Color tab.
 */
data class Adjust(
    val enhance: Boolean = true,
    val strength: Float = ENHANCE_DEFAULT_STRENGTH,
    val brightness: Float = 0f,
    val contrast: Float = 0f,
    val sharpness: Float = ENHANCE_DEFAULT_SHARPNESS,
) {
    /** Text form, for saving a page's own adjustments with the page list. */
    fun encode(): String = listOf(enhance, strength, brightness, contrast, sharpness).joinToString(",")

    /** Every value in range, whatever was read or dragged. */
    fun clamped(): Adjust = copy(
        strength = strength.unit(),
        brightness = brightness.signed(),
        contrast = contrast.signed(),
        sharpness = sharpness.unit(),
    )

    companion object {
        /** Reads [encode] back; null for anything that doesn't fit. */
        fun decode(text: String): Adjust? {
            val p = text.split(",")
            if (p.size != 5) return null
            val enhance = p[0].toBooleanStrictOrNull() ?: return null
            val numbers = p.drop(1).map { it.toFloatOrNull()?.takeIf(Float::isFinite) ?: return null }
            return Adjust(enhance, numbers[0], numbers[1], numbers[2], numbers[3]).clamped()
        }
    }
}

private fun Float.unit() = if (isFinite()) coerceIn(0f, 1f) else 0f
private fun Float.signed() = if (isFinite()) coerceIn(-1f, 1f) else 0f

/** Brightness moves every level by up to this much (out of 255). */
private const val BRIGHTNESS_RANGE = 70f

/**
 * Brightness and contrast as a 256-entry table: contrast scales around mid-grey (×0.5 at -1, ×2 at
 * 1), then brightness shifts. All zeros gives the identity.
 */
fun toneTable(brightness: Float, contrast: Float): ByteArray {
    val f = 2f.pow(contrast.coerceIn(-1f, 1f))
    val shift = brightness.coerceIn(-1f, 1f) * BRIGHTNESS_RANGE
    return ByteArray(256) { v -> ((v - 127.5f) * f + 127.5f + shift).roundToInt().coerceIn(0, 255).toByte() }
}

/** Applies [toneTable] to every byte (any number of channels). */
fun applyTone(pixels: ByteArray, table: ByteArray): ByteArray = ByteArray(pixels.size) { table[pixels[it].toInt() and 0xFF] }

/** Bitmap side of the Adjust tab. OpenCV does the blur; the per-pixel math is in pure functions. */
object Adjustments {
    /** Sharpening radius, in pixels of the page image (same as Enhance's). */
    private const val SIGMA = 1.2

    /**
     * [bitmap] with [brightness], [contrast] and [sharpness] applied; the same bitmap when nothing
     * changes, else a new one (the caller recycles the old). Null if OpenCV is missing.
     */
    fun color(bitmap: Bitmap, brightness: Float, contrast: Float, sharpness: Float): Bitmap? {
        if (brightness == 0f && contrast == 0f && sharpness <= 0f) return bitmap
        if (!BlackWhite.loaded) return null
        val w = bitmap.width
        val h = bitmap.height
        val rgba = Mat()
        val rgb = Mat()
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            var pixels = ByteArray(w * h * 3)
            rgb.get(0, 0, pixels)
            pixels = sharpen(pixels, rgb, sharpness)
            if (brightness != 0f || contrast != 0f) pixels = applyTone(pixels, toneTable(brightness, contrast))
            rgb.put(0, 0, pixels)
            Imgproc.cvtColor(rgb, rgba, Imgproc.COLOR_RGB2RGBA)
            val out = createBitmap(w, h)
            Utils.matToBitmap(rgba, out)
            return out
        } finally {
            rgba.release(); rgb.release()
        }
    }

    /** One byte per pixel (Grayscale), adjusted the same way. Null if OpenCV is missing. */
    fun gray(gray: ByteArray, w: Int, h: Int, brightness: Float, contrast: Float, sharpness: Float): ByteArray? {
        var out = gray
        if (sharpness > 0f) {
            if (!BlackWhite.loaded) return null
            val mat = Mat(h, w, CvType.CV_8UC1)
            try {
                mat.put(0, 0, gray)
                out = sharpen(gray, mat, sharpness)
            } finally {
                mat.release()
            }
        }
        if (brightness != 0f || contrast != 0f) out = applyTone(out, toneTable(brightness, contrast))
        return out
    }

    /** Thresholded unsharp mask ([sharpenEdges]) of [pixels], which [mat] holds too. */
    private fun sharpen(pixels: ByteArray, mat: Mat, sharpness: Float): ByteArray {
        if (sharpness <= 0f) return pixels
        val blurred = Mat()
        try {
            Imgproc.GaussianBlur(mat, blurred, Size(0.0, 0.0), SIGMA)
            val blur = ByteArray(pixels.size)
            blurred.get(0, 0, blur)
            return sharpenEdges(pixels, blur, sharpness)
        } finally {
            blurred.release()
        }
    }
}
