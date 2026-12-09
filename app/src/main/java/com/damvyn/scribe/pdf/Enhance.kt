package com.damvyn.scribe.pdf

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import org.opencv.photo.Photo
import kotlin.math.roundToInt

/**
 * "Enhance" for colour pages: white paper, no shadows or tint, sharper text, colours kept.
 *
 * Inspired by OSS Document Scanner (MIT License, Copyright (c) 2022 Martin Guillon), whose
 * "Enhance" is OpenCV's detailEnhance and whose "Whitepaper" removes the paper's lighting and then
 * stretches the contrast. Their lighting step is a small difference-of-Gaussians, which hollows out
 * bold text and photos (see CLAUDE.md); here each colour is divided by the same paper estimate the
 * Grayscale filter uses instead ([colorAgainstPaper]), which keeps them solid.
 */
object Enhance {
    /** detailEnhance strength, as in OSS Document Scanner: edge-preserving, so text gets crisper without noise. */
    private const val SIGMA_S = 10f
    private const val SIGMA_R = 0.15f

    fun enhance(bitmap: Bitmap): Bitmap? {
        if (!BlackWhite.loaded) return null
        val w = bitmap.width
        val h = bitmap.height
        val rgba = Mat()
        val rgb = Mat()
        val small = Mat()
        val paper = Mat()
        val k = BlackWhite.PAPER_KERNEL.toDouble()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(k, k))
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
            Photo.detailEnhance(rgb, rgb, SIGMA_S, SIGMA_R)
            // Paper colour everywhere, per channel: shrink, remove the ink (local maximum), smooth, grow back.
            val f = BlackWhite.PAPER_SIDE / maxOf(w, h)
            val smallSize = Size((w * f).roundToInt().coerceAtLeast(1).toDouble(), (h * f).roundToInt().coerceAtLeast(1).toDouble())
            Imgproc.resize(rgb, small, smallSize, 0.0, 0.0, Imgproc.INTER_AREA)
            Imgproc.dilate(small, small, kernel)
            Imgproc.medianBlur(small, small, BlackWhite.PAPER_KERNEL)
            Imgproc.resize(small, paper, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
            val pixels = ByteArray(w * h * 3)
            val paperPixels = ByteArray(w * h * 3)
            rgb.get(0, 0, pixels)
            paper.get(0, 0, paperPixels)
            rgb.put(0, 0, colorAgainstPaper(pixels, paperPixels))
            Imgproc.cvtColor(rgb, rgba, Imgproc.COLOR_RGB2RGBA)
            val out = createBitmap(w, h)
            Utils.matToBitmap(rgba, out)
            return out
        } finally {
            rgba.release(); rgb.release(); small.release(); paper.release(); kernel.release()
        }
    }
}

/** Brighter than this share of the paper: pure white (paper texture, faint shadows). */
const val ENHANCE_WHITE = 0.90f

/** The black point never goes above this, so a nearly blank page's paper grain isn't stretched into dirt. */
const val ENHANCE_MAX_BLACK = 0.45f

/** Share of pixels (the darkest) that become pure black, as in OSS Document Scanner's contrast stretch. */
const val ENHANCE_BLACK_SHARE = 0.02f

/**
 * Colour against the paper, for interleaved RGB bytes ([rgb]) and the paper's colour at each pixel
 * ([paper], same layout). Each channel is divided by the paper's, so paper of any colour or
 * lighting becomes white and coloured ink keeps its hue. Then one contrast stretch for all
 * channels: the darkest [ENHANCE_BLACK_SHARE] of the page (by brightness against the paper) turns
 * black, capped at [ENHANCE_MAX_BLACK], and anything above [ENHANCE_WHITE] turns white.
 */
fun colorAgainstPaper(rgb: ByteArray, paper: ByteArray): ByteArray {
    require(rgb.size == paper.size && rgb.size % 3 == 0)
    val n = rgb.size / 3
    if (n == 0) return ByteArray(0)
    // How bright each pixel is against the paper (0..100), for the black point.
    val hist = IntArray(101)
    for (i in 0 until n) {
        val o = i * 3
        val lum = luminance(rgb[o], rgb[o + 1], rgb[o + 2])
        val bg = maxOf(luminance(paper[o], paper[o + 1], paper[o + 2]), 1)
        hist[minOf(100, lum * 100 / bg)]++
    }
    val black = minOf(percentile(hist, n, ENHANCE_BLACK_SHARE), ENHANCE_MAX_BLACK)
    val span = ENHANCE_WHITE - black
    val out = ByteArray(rgb.size)
    for (i in rgb.indices) {
        val c = rgb[i].toInt() and 0xFF
        val bg = maxOf(paper[i].toInt() and 0xFF, 1)
        val v = ((c.toFloat() / bg - black) / span).coerceIn(0f, 1f)
        out[i] = (v * 255f).roundToInt().toByte()
    }
    return out
}

/** Rec. 601 luma, 0–255. */
private fun luminance(r: Byte, g: Byte, b: Byte): Int =
    ((r.toInt() and 0xFF) * 299 + (g.toInt() and 0xFF) * 587 + (b.toInt() and 0xFF) * 114) / 1000

/** The value (0..1) below which [share] of the [total] counts in [hist] (bins 0..100) lie. */
private fun percentile(hist: IntArray, total: Int, share: Float): Float {
    val target = total * share
    var seen = 0
    for (k in hist.indices) {
        seen += hist[k]
        if (seen >= target) return k / 100f
    }
    return 1f
}
