package com.damvyn.scribe.pages

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/** A point in normalized image coordinates: (0,0) is the top-left corner, (1,1) the bottom-right. */
data class Pt(val x: Float, val y: Float)

/** The four corners of a page in a photo, in normalized coordinates. */
data class Quad(val tl: Pt, val tr: Pt, val br: Pt, val bl: Pt) {
    val corners: List<Pt> get() = listOf(tl, tr, br, bl)

    fun withCorner(index: Int, p: Pt): Quad = when (index) {
        0 -> copy(tl = p)
        1 -> copy(tr = p)
        2 -> copy(br = p)
        3 -> copy(bl = p)
        else -> this
    }

    /** Area as a fraction of the whole image (shoelace formula). */
    fun area(): Float {
        val c = corners
        var sum = 0f
        for (i in c.indices) {
            val a = c[i]
            val b = c[(i + 1) % c.size]
            sum += a.x * b.y - b.x * a.y
        }
        return abs(sum) / 2f
    }

    /** True if the shape has no inward-pointing corner (a valid page outline). */
    fun isConvex(): Boolean {
        val c = corners
        var sign = 0
        for (i in c.indices) {
            val a = c[i]
            val b = c[(i + 1) % 4]
            val d = c[(i + 2) % 4]
            val cross = (b.x - a.x) * (d.y - b.y) - (b.y - a.y) * (d.x - b.x)
            if (cross == 0f) return false
            val s = if (cross > 0) 1 else -1
            if (sign == 0) sign = s else if (s != sign) return false
        }
        return true
    }

    /** Text form for saving: 8 numbers separated by commas. */
    fun encode(): String = corners.joinToString(",") { "${it.x},${it.y}" }

    companion object {
        val FULL = Quad(Pt(0f, 0f), Pt(1f, 0f), Pt(1f, 1f), Pt(0f, 1f))

        fun decode(text: String): Quad? {
            val n = text.split(',').mapNotNull { it.toFloatOrNull() }
            if (n.size != 8) return null
            return Quad(Pt(n[0], n[1]), Pt(n[2], n[3]), Pt(n[4], n[5]), Pt(n[6], n[7]))
        }
    }
}

/**
 * Puts 4 points in order top-left, top-right, bottom-right, bottom-left:
 * top-left has the smallest x+y, bottom-right the largest, top-right the largest x−y and
 * bottom-left the smallest. Returns null unless there are exactly 4 distinct corners.
 */
fun orderCorners(points: List<Pt>): Quad? {
    if (points.size != 4) return null
    val tl = points.minBy { it.x + it.y }
    val br = points.maxBy { it.x + it.y }
    val tr = points.maxBy { it.x - it.y }
    val bl = points.minBy { it.x - it.y }
    if (setOf(tl, tr, br, bl).size != 4) return null
    return Quad(tl, tr, br, bl)
}

/**
 * Chooses the page among candidate 4-point outlines: the largest convex one covering at least
 * [minArea] of the photo. Outlines covering nearly the whole photo (more than [maxArea]) are
 * ignored, because that is usually the photo's own border rather than the paper.
 */
fun pickBestQuad(candidates: List<List<Pt>>, minArea: Float = 0.15f, maxArea: Float = 0.97f): Quad? =
    candidates
        .mapNotNull(::orderCorners)
        .filter { it.isConvex() && it.area() in minArea..maxArea }
        .maxByOrNull { it.area() }

/**
 * How much brighter it is just inside each edge of [quad] than just outside, in a grey image
 * ([gray], one byte per pixel, [width]×[height]), sampled at [band] pixels on either side along the
 * middle of each edge. One value per edge (top, right, bottom, left): the median difference, or
 * null where the outside is beyond the image for most of the edge (no evidence either way).
 */
fun edgeContrasts(gray: ByteArray, width: Int, height: Int, quad: Quad, band: Float): List<Float?> {
    require(gray.size == width * height)
    val pts = quad.corners.map { Pt(it.x * width, it.y * height) }
    val cx = pts.sumOf { it.x.toDouble() }.toFloat() / 4
    val cy = pts.sumOf { it.y.toDouble() }.toFloat() / 4
    fun at(x: Float, y: Float): Int? {
        val xi = x.toInt()
        val yi = y.toInt()
        if (x < 0 || y < 0 || xi >= width || yi >= height) return null
        return gray[yi * width + xi].toInt() and 0xFF
    }
    return (0 until 4).map { e ->
        val a = pts[e]
        val b = pts[(e + 1) % 4]
        val len = hypot(b.x - a.x, b.y - a.y).coerceAtLeast(1e-3f)
        // Unit normal, turned to point away from the middle of the quad (outwards).
        var nx = -(b.y - a.y) / len
        var ny = (b.x - a.x) / len
        val mx = (a.x + b.x) / 2
        val my = (a.y + b.y) / 2
        if ((mx - cx) * nx + (my - cy) * ny < 0) { nx = -nx; ny = -ny }
        val samples = EDGE_SAMPLES
        val diffs = (0 until samples).mapNotNull { k ->
            // Stay away from the corners, where two edges meet.
            val t = 0.15f + 0.7f * k / (samples - 1)
            val px = a.x + (b.x - a.x) * t
            val py = a.y + (b.y - a.y) * t
            val inside = at(px - nx * band, py - ny * band)
            val outside = at(px + nx * band, py + ny * band)
            if (inside == null || outside == null) null else (inside - outside).toFloat()
        }
        if (diffs.size < samples / 2) null else diffs.sorted()[diffs.size / 2]
    }
}

private const val EDGE_SAMPLES = 21

/**
 * True if the outline found looks like the edges of a sheet of paper on a darker background:
 * along every edge where it can be seen, it is clearly brighter inside than outside, and at least
 * three edges can be seen. A table, a frame or a shadow inside a page that fills the photo has
 * paper on both sides of some of its lines, so it is rejected (the photo is then used as it is).
 */
fun looksLikePaperEdges(contrasts: List<Float?>, minStep: Float = 25f): Boolean {
    val seen = contrasts.filterNotNull()
    return seen.size >= 3 && seen.all { it >= minStep }
}

/**
 * Pixel size of the straightened page cut from a [width]×[height] photo:
 * the longer of each pair of opposite edges.
 */
fun outputSize(q: Quad, width: Int, height: Int): Pair<Int, Int> {
    fun len(a: Pt, b: Pt) = hypot((a.x - b.x) * width, (a.y - b.y) * height)
    val w = maxOf(len(q.tl, q.tr), len(q.bl, q.br)).roundToInt().coerceAtLeast(1)
    val h = maxOf(len(q.tl, q.bl), len(q.tr, q.br)).roundToInt().coerceAtLeast(1)
    return w to h
}
