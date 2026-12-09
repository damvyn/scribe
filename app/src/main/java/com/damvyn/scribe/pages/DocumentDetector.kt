package com.damvyn.scribe.pages

import android.graphics.Bitmap
import org.opencv.android.OpenCVLoader
import org.opencv.android.Utils
import org.opencv.core.Mat
import org.opencv.core.MatOfPoint
import org.opencv.core.MatOfPoint2f
import org.opencv.core.Size
import org.opencv.geometry.Geometry
import org.opencv.imgproc.Imgproc

/**
 * Finds the outline of a sheet of paper in a photo with OpenCV.
 * Two passes produce candidate outlines: edges (Canny), which handles most backgrounds,
 * and brightness (Otsu threshold), which catches light paper on a darker surface.
 * [pickBestQuad] then chooses the page among them.
 */
object DocumentDetector {
    private val loaded: Boolean by lazy { runCatching { OpenCVLoader.initLocal() }.getOrDefault(false) }

    /**
     * [bitmap] should be small (about 1000 px on the longest side) and ARGB_8888 in memory.
     * With [requireBackground], a page is only reported when each of its edges looks like a paper
     * edge on a darker background ([looksLikePaperEdges]); used for gallery images, which are often
     * flat scans where a table or frame inside the page would otherwise be taken for the page.
     */
    fun detect(bitmap: Bitmap, requireBackground: Boolean = false): Quad? {
        if (!loaded) return null
        val w = bitmap.width.toDouble()
        val h = bitmap.height.toDouble()
        val rgba = Mat()
        val gray = Mat()
        val edges = Mat()
        val bright = Mat()
        val kernel = Imgproc.getStructuringElement(Imgproc.MORPH_RECT, Size(5.0, 5.0))
        try {
            Utils.bitmapToMat(bitmap, rgba)
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            Imgproc.GaussianBlur(gray, gray, Size(5.0, 5.0), 0.0)
            val candidates = ArrayList<List<Pt>>()

            Imgproc.Canny(gray, edges, 40.0, 120.0)
            // Close small gaps so the paper's border becomes one connected outline.
            Imgproc.morphologyEx(edges, edges, Imgproc.MORPH_CLOSE, kernel)
            collectQuads(edges, w, h, candidates)

            Imgproc.threshold(gray, bright, 0.0, 255.0, Imgproc.THRESH_BINARY or Imgproc.THRESH_OTSU)
            Imgproc.morphologyEx(bright, bright, Imgproc.MORPH_CLOSE, kernel)
            collectQuads(bright, w, h, candidates)

            val quad = pickBestQuad(candidates) ?: return null
            if (!requireBackground) return quad
            val pixels = ByteArray(gray.cols() * gray.rows())
            gray.get(0, 0, pixels)
            val band = 0.015f * maxOf(gray.cols(), gray.rows())
            return quad.takeIf { looksLikePaperEdges(edgeContrasts(pixels, gray.cols(), gray.rows(), it, band)) }
        } finally {
            rgba.release(); gray.release(); edges.release(); bright.release(); kernel.release()
        }
    }

    private fun collectQuads(image: Mat, w: Double, h: Double, out: MutableList<List<Pt>>) {
        val contours = ArrayList<MatOfPoint>()
        val hierarchy = Mat()
        Imgproc.findContours(image, contours, hierarchy, Imgproc.RETR_LIST, Imgproc.CHAIN_APPROX_SIMPLE)
        hierarchy.release()
        val minArea = 0.1 * w * h
        for (contour in contours) {
            if (Geometry.contourArea(contour) >= minArea) {
                val curve = MatOfPoint2f(*contour.toArray())
                val perimeter = Geometry.arcLength(curve, true)
                // Simplify the outline more and more until it has 4 corners.
                for (tolerance in doubleArrayOf(0.02, 0.03, 0.05)) {
                    val approx = MatOfPoint2f()
                    Geometry.approxPolyDP(curve, approx, tolerance * perimeter, true)
                    val points = approx.toArray()
                    approx.release()
                    if (points.size == 4) {
                        out += points.map { Pt((it.x / w).toFloat(), (it.y / h).toFloat()) }
                        break
                    }
                    if (points.size < 4) break
                }
                curve.release()
            }
            contour.release()
        }
    }
}
