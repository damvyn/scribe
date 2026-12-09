package com.damvyn.scribe.pdf

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.roundToInt

/**
 * Scanner-style filters. Both first estimate the paper's brightness everywhere (to cancel shadows
 * and tint), then compare each pixel with the paper around it:
 * - [blackWhite]: every pixel pure black or white, one byte per pixel (0 or 255), for [packBits].
 * - [grayscale]: shades of grey on a white background, one byte per pixel (0–255).
 * [darkness] goes from -1 (lighter) to 1 (darker); 0 is the default.
 */
object BlackWhite {
    internal val loaded: Boolean by lazy { runCatching { OpenCVLoader.initLocal() }.getOrDefault(false) }

    /** Paper is estimated on a copy this size: fast, and wide enough to "see past" bold text. */
    internal const val PAPER_SIDE = 500.0
    internal const val PAPER_KERNEL = 15

    fun blackWhite(bitmap: Bitmap, darkness: Float = 0f): ByteArray? =
        grayAndPaper(bitmap)?.let { (g, p) -> thresholdAgainstPaper(g, p, inkRatio(darkness, autoInkRatio(g, p))) }

    fun grayscale(bitmap: Bitmap, darkness: Float = 0f): ByteArray? =
        grayAndPaper(bitmap)?.let { (g, p) -> grayAgainstPaper(g, p, darkness, autoInkRatio(g, p)) }

    private fun grayAndPaper(bitmap: Bitmap): Pair<ByteArray, ByteArray>? {
        if (!loaded) return null
        val w = bitmap.width
        val h = bitmap.height
        val rgba = Mat()
        val gray = Mat()
        val small = Mat()
        val paper = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(PAPER_KERNEL.toDouble(), PAPER_KERNEL.toDouble()))
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            // Paper brightness: shrink, remove the dark ink (dilate = local maximum), smooth, grow back.
            val f = PAPER_SIDE / maxOf(w, h)
            Imgproc.resize(gray, small, Size((w * f).roundToInt().coerceAtLeast(1).toDouble(), (h * f).roundToInt().coerceAtLeast(1).toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            Imgproc.dilate(small, small, kernel)
            Imgproc.medianBlur(small, small, PAPER_KERNEL)
            Imgproc.resize(small, paper, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
            val g = ByteArray(w * h)
            val p = ByteArray(w * h)
            gray.get(0, 0, g)
            paper.get(0, 0, p)
            return g to p
        } finally {
            rgba.release(); gray.release(); small.release(); paper.release(); kernel.release()
        }
    }
}

/**
 * How dark relative to the paper still counts as ink: the page's own starting point [base]
 * (see [autoInkRatio]) moved by [darkness] from -1 (lighter: only clearly dark print) to 1
 * (darker: keeps faint grey and blurry text).
 */
fun inkRatio(darkness: Float, base: Float = DEFAULT_INK_RATIO): Float =
    (base + 0.2f * darkness.coerceIn(-1f, 1f)).coerceIn(0.4f, 0.95f)

/** Keeps light pencil and grey print, drops faint shadows and paper texture. */
const val DEFAULT_INK_RATIO = 0.7f

/**
 * The starting ink threshold for one page. Most pages use [DEFAULT_INK_RATIO]. On a page whose
 * ink is faint (grey or blurry print, where the default would erase it), the threshold moves up
 * to sit between the ink and the paper: Otsu's method on how dark each pixel is relative to the
 * paper, capped at 0.88 so paper texture never turns into speckles.
 */
fun autoInkRatio(gray: ByteArray, paper: ByteArray): Float {
    require(gray.size == paper.size)
    if (gray.isEmpty()) return DEFAULT_INK_RATIO
    val hist = IntArray(101)
    for (i in gray.indices) {
        val g = gray[i].toInt() and 0xFF
        val bg = maxOf(paper[i].toInt() and 0xFF, 1)
        hist[minOf(100, g * 100 / bg)]++
    }
    val total = gray.size.toDouble()
    var sumAll = 0.0
    for (k in hist.indices) sumAll += k.toDouble() * hist[k]
    var below = 0.0
    var sumBelow = 0.0
    var best = 0.0
    var bestT = 70
    for (t in 1..100) {
        below += hist[t - 1]
        sumBelow += (t - 1).toDouble() * hist[t - 1]
        val above = total - below
        if (below == 0.0 || above == 0.0) continue
        val diff = sumBelow / below - (sumAll - sumBelow) / above
        val between = below * above * diff * diff
        if (between > best) { best = between; bestT = t }
    }
    // Hardly any pixels below the split: a blank page, nothing to adapt to.
    var ink = 0
    for (k in 0 until bestT) ink += hist[k]
    if (ink < total * 0.005) return DEFAULT_INK_RATIO
    return (bestT / 100f).coerceIn(DEFAULT_INK_RATIO, 0.88f)
}

/** A pixel is ink (0) when it is darker than [inkRatio] × the paper around it, otherwise white (255). */
fun thresholdAgainstPaper(gray: ByteArray, paper: ByteArray, inkRatio: Float = 0.7f): ByteArray {
    require(gray.size == paper.size)
    val out = ByteArray(gray.size)
    for (i in gray.indices) {
        val g = gray[i].toInt() and 0xFF
        val bg = maxOf(paper[i].toInt() and 0xFF, 1)
        out[i] = if (g >= bg * inkRatio) -1 else 0
    }
    return out
}

/**
 * Grey levels relative to the paper: the paper itself (and anything nearly as bright) becomes
 * white, ink is stretched towards black, and everything in between keeps its shade, so faint or
 * blurry text stays readable. [darkness] (-1…1) moves both ends: darker makes ink blacker.
 * [base] is the page's own ink threshold ([autoInkRatio]): on a faint page it is higher, and the
 * black end moves up with it, so faint text comes out darker.
 */
fun grayAgainstPaper(gray: ByteArray, paper: ByteArray, darkness: Float = 0f, base: Float = DEFAULT_INK_RATIO): ByteArray {
    require(gray.size == paper.size)
    val d = darkness.coerceIn(-1f, 1f)
    val white = 0.88f + 0.06f * d // brighter than this share of the paper: pure white
    // darker than this share: pure black
    val black = (0.30f + 0.20f * d + 2f * (base - DEFAULT_INK_RATIO)).coerceAtMost(white - 0.1f)
    val out = ByteArray(gray.size)
    for (i in gray.indices) {
        val g = gray[i].toInt() and 0xFF
        val bg = maxOf(paper[i].toInt() and 0xFF, 1)
        val v = ((g.toFloat() / bg - black) / (white - black)).coerceIn(0f, 1f)
        out[i] = (v * 255f).roundToInt().toByte()
    }
    return out
}
