package com.damvyn.scribe.pdf

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.Size
import org.opencv.imgproc.Imgproc
import kotlin.math.roundToInt

/**
 * Scanner-style black & white: estimates the paper's brightness everywhere (to cancel shadows
 * and tint), then makes every pixel pure black or white. Returns one byte per pixel (0 or 255),
 * ready for [packBits].
 */
object BlackWhite {
    private val loaded: Boolean by lazy { runCatching { OpenCVLoader.initLocal() }.getOrDefault(false) }

    /** Paper is estimated on a copy this size: fast, and wide enough to "see past" bold text. */
    private const val PAPER_SIDE = 500.0
    private const val PAPER_KERNEL = 15

    fun convert(bitmap: Bitmap): ByteArray? {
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
            Imgproc.resize(gray, small, Size((w * f).roundToInt().toDouble(), (h * f).roundToInt().toDouble()), 0.0, 0.0, Imgproc.INTER_AREA)
            Imgproc.dilate(small, small, kernel)
            Imgproc.medianBlur(small, small, PAPER_KERNEL)
            Imgproc.resize(small, paper, Size(w.toDouble(), h.toDouble()), 0.0, 0.0, Imgproc.INTER_LINEAR)
            val g = ByteArray(w * h)
            val p = ByteArray(w * h)
            gray.get(0, 0, g)
            paper.get(0, 0, p)
            return thresholdAgainstPaper(g, p)
        } finally {
            rgba.release(); gray.release(); small.release(); paper.release(); kernel.release()
        }
    }
}

/**
 * A pixel is ink (0) when it is clearly darker than the paper around it, otherwise white (255).
 * [inkRatio] is how dark relative to the paper still counts as ink: 0.7 keeps light pencil and
 * grey print, and drops faint shadows and paper texture.
 */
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
