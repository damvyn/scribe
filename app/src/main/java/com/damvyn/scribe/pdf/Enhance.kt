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
 * "Enhance" for colour pages: white paper, no shadows or tint, darker and sharper text, colours kept.
 *
 * Inspired by OSS Document Scanner (MIT License, Copyright (c) 2022 Martin Guillon), whose
 * "Whitepaper" removes the paper's lighting and then stretches the contrast. Two things are done
 * differently, both found on real textbook photos:
 * - no detailEnhance: it also boosts text showing through thin paper from the back of the page,
 *   which turned into grey "clouds" around the lines;
 * - no difference-of-Gaussians for the lighting: it hollows out bold text. Each colour is divided by
 *   the same paper estimate the Grayscale filter uses instead.
 * Sharpening only touches real edges (a thresholded unsharp mask), so paper texture stays flat.
 */
object Enhance {
    /** Unsharp mask radius, in pixels of the page image. */
    private const val SHARPEN_SIGMA = 1.2

    fun enhance(bitmap: Bitmap, strength: Float = ENHANCE_DEFAULT_STRENGTH, sharpness: Float = ENHANCE_DEFAULT_SHARPNESS): Bitmap? {
        if (!BlackWhite.loaded) return null
        val w = bitmap.width
        val h = bitmap.height
        val rgba = Mat()
        val rgb = Mat()
        val small = Mat()
        val paper = Mat()
        val luma = Mat(h, w, CvType.CV_8UC1)
        val blurred = Mat()
        val k = BlackWhite.PAPER_KERNEL.toDouble()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(k, k))
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, rgb, Imgproc.COLOR_RGBA2RGB)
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
            val toned = toneAgainstPaper(pixels, paperPixels, strength)
            val sharpened = if (sharpness > 0f) {
                luma.put(0, 0, toned.luma)
                Imgproc.GaussianBlur(luma, blurred, Size(0.0, 0.0), SHARPEN_SIGMA)
                val blur = ByteArray(w * h)
                blurred.get(0, 0, blur)
                sharpenEdges(toned.luma, blur, sharpness)
            } else toned.luma
            rgb.put(0, 0, withLuma(toned.rgb, sharpened))
            Imgproc.cvtColor(rgb, rgba, Imgproc.COLOR_RGB2RGBA)
            val out = createBitmap(w, h)
            Utils.matToBitmap(rgba, out)
            return out
        } finally {
            rgba.release(); rgb.release(); small.release(); paper.release()
            luma.release(); blurred.release(); kernel.release()
        }
    }
}

/** The Enhance strength new PDFs start with: 0 (gentle) to 1 (strong). */
const val ENHANCE_DEFAULT_STRENGTH = 0.5f

/** The sharpening new PDFs start with: 0 (none) to 1 (strong). */
const val ENHANCE_DEFAULT_SHARPNESS = 0.5f

/** Share of pixels (the darkest, by brightness against the paper) that become pure black. */
const val ENHANCE_BLACK_SHARE = 0.03f

/** The black point never goes above this, so a nearly blank page's paper grain isn't stretched into dirt. */
const val ENHANCE_MAX_BLACK = 0.5f

/** Above this share of the paper's brightness a pixel turns white: 0.95 at strength 0, 0.85 at 1. */
fun enhanceWhite(strength: Float): Float = 0.95f - 0.10f * strength.coerceIn(0f, 1f)

/** Brightness curve exponent: higher darkens strokes while white stays white. */
fun enhanceGamma(strength: Float): Float = 1f + 1.6f * strength.coerceIn(0f, 1f)

/** [rgb] after the paper is removed and the contrast stretched, and its brightness after the curve. */
class Toned(val rgb: ByteArray, val luma: ByteArray)

/**
 * Colour against the paper, for interleaved RGB bytes ([rgb]) and the paper's colour at each pixel
 * ([paper], same layout). Each channel is divided by the paper's, so paper of any colour or
 * lighting becomes white and coloured ink keeps its hue. Then one contrast stretch for all
 * channels: the darkest [ENHANCE_BLACK_SHARE] turns black (capped at [ENHANCE_MAX_BLACK]) and
 * anything above [enhanceWhite] turns white. [Toned.luma] is the stretched brightness after the
 * [enhanceGamma] curve; [withLuma] puts it back, so the curve never changes hue or saturation.
 */
fun toneAgainstPaper(rgb: ByteArray, paper: ByteArray, strength: Float = ENHANCE_DEFAULT_STRENGTH): Toned {
    require(rgb.size == paper.size && rgb.size % 3 == 0)
    val n = rgb.size / 3
    if (n == 0) return Toned(ByteArray(0), ByteArray(0))
    // How bright each pixel is against the paper (0..100), for the black point.
    val hist = IntArray(101)
    for (i in 0 until n) {
        val o = i * 3
        val lum = luminance(rgb[o], rgb[o + 1], rgb[o + 2])
        val bg = maxOf(luminance(paper[o], paper[o + 1], paper[o + 2]), 1)
        hist[minOf(100, lum * 100 / bg)]++
    }
    val black = minOf(percentile(hist, n, ENHANCE_BLACK_SHARE), ENHANCE_MAX_BLACK)
    val span = maxOf(enhanceWhite(strength) - black, 0.05f)
    val gamma = enhanceGamma(strength)
    // The curve as a table: 256 steps of stretched brightness are plenty.
    val curve = ByteArray(256) { v -> ((v / 255f).pow(gamma) * 255f).roundToInt().toByte() }
    val out = ByteArray(rgb.size)
    val luma = ByteArray(n)
    for (i in 0 until n) {
        var lum = 0f
        for (c in 0..2) {
            val o = i * 3 + c
            val v = rgb[o].toInt() and 0xFF
            val bg = maxOf(paper[o].toInt() and 0xFF, 1)
            val t = ((v.toFloat() / bg - black) / span).coerceIn(0f, 1f)
            out[o] = (t * 255f).roundToInt().toByte()
            lum += t * LUMA[c]
        }
        luma[i] = curve[(lum * 255f).roundToInt().coerceIn(0, 255)]
    }
    return Toned(out, luma)
}

/**
 * Thresholded unsharp mask on brightness: only differences from the [blurred] copy larger than
 * [EDGE_THRESHOLD] (a letter's edge, not paper grain or show-through) are boosted.
 */
fun sharpenEdges(luma: ByteArray, blurred: ByteArray, sharpness: Float): ByteArray {
    require(luma.size == blurred.size)
    val amount = 1.2f * sharpness.coerceIn(0f, 1f)
    return ByteArray(luma.size) { i ->
        val v = luma[i].toInt() and 0xFF
        val d = v - (blurred[i].toInt() and 0xFF)
        if (d > EDGE_THRESHOLD || d < -EDGE_THRESHOLD) (v + amount * d).roundToInt().coerceIn(0, 255).toByte() else luma[i]
    }
}

/** A difference from the blurred copy above this (out of 255) counts as an edge. */
const val EDGE_THRESHOLD = 8

/** Scales each pixel of [rgb] so its brightness becomes [luma]: same hue and saturation. */
fun withLuma(rgb: ByteArray, luma: ByteArray): ByteArray {
    require(rgb.size == luma.size * 3)
    val out = ByteArray(rgb.size)
    for (i in luma.indices) {
        val o = i * 3
        val r = rgb[o].toInt() and 0xFF
        val g = rgb[o + 1].toInt() and 0xFF
        val b = rgb[o + 2].toInt() and 0xFF
        val target = luma[i].toInt() and 0xFF
        val current = r * LUMA[0] + g * LUMA[1] + b * LUMA[2]
        if (current < 0.5f) {
            out[o] = target.toByte(); out[o + 1] = target.toByte(); out[o + 2] = target.toByte()
            continue
        }
        val s = target / current
        out[o] = (r * s).roundToInt().coerceIn(0, 255).toByte()
        out[o + 1] = (g * s).roundToInt().coerceIn(0, 255).toByte()
        out[o + 2] = (b * s).roundToInt().coerceIn(0, 255).toByte()
    }
    return out
}

private val LUMA = floatArrayOf(0.299f, 0.587f, 0.114f)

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
