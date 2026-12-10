package com.damvyn.scribe.pdf

import kotlin.math.min
import kotlin.math.roundToInt

/** Page sizes in PDF points (1/72 inch). */
enum class PageSize(val widthPt: Float, val heightPt: Float) {
    A4(595.28f, 841.89f),
    Letter(612f, 792f),
    /** Page shaped like the image (A4 width). */
    FitToImage(595.28f, 0f),
}

enum class ColorMode { Original, Grayscale, BlackWhite }

/**
 * Resolution and compression per quality level. Grayscale and Black & White are about text, so
 * they get more pixels ([scanDpi]); 1-bit pages are tiny anyway.
 */
enum class Quality(val colorDpi: Int, val jpegQuality: Int, val scanDpi: Int) {
    Small(110, 60, 150),
    Balanced(160, 75, 200),
    Best(240, 88, 300),
}

data class PdfOptions(
    val pageSize: PageSize = PageSize.A4,
    val color: ColorMode = ColorMode.Original,
    val quality: Quality = Quality.Balanced,
    val margins: Boolean = true,
    /** Grayscale and Black & White: -1 (lighter) to 1 (darker). */
    val darkness: Float = 0f,
    /** The Adjust tab's settings for every page that has none of its own ([com.damvyn.scribe.pages.Page.adjust]). */
    val adjust: Adjust = Adjust(),
    /** Recognise the text and add it invisibly, so the PDF can be searched and copied from. */
    val searchable: Boolean = false,
) {
    /** True if a page with [adjust] gets [Enhance]: Original colour only. */
    fun enhanced(adjust: Adjust = this.adjust): Boolean = color == ColorMode.Original && adjust.enhance

    /** Enhanced colour pages are documents too, so they get the text resolution. */
    fun dpi(adjust: Adjust = this.adjust): Int = if (color == ColorMode.Original && !adjust.enhance) quality.colorDpi else quality.scanDpi
}

/** Where an image goes on its page, in points, with the origin at the bottom-left (PDF style). */
data class Placement(val pageW: Float, val pageH: Float, val x: Float, val y: Float, val w: Float, val h: Float)

/** 10 mm white border when margins are on. */
const val MARGIN_PT = 28.35f

/**
 * Fits an image of [imgW]×[imgH] pixels on a page: scaled to fit inside the margins, centered.
 * A4 and Letter turn to landscape for landscape images.
 */
fun placeImage(size: PageSize, imgW: Int, imgH: Int, margins: Boolean): Placement {
    val m = if (margins) MARGIN_PT else 0f
    if (size == PageSize.FitToImage) {
        val w = size.widthPt - 2 * m
        val h = w * imgH / imgW
        return Placement(size.widthPt, h + 2 * m, m, m, w, h)
    }
    val landscape = imgW > imgH
    val pageW = if (landscape) size.heightPt else size.widthPt
    val pageH = if (landscape) size.widthPt else size.heightPt
    val scale = min((pageW - 2 * m) / imgW, (pageH - 2 * m) / imgH)
    val w = imgW * scale
    val h = imgH * scale
    return Placement(pageW, pageH, (pageW - w) / 2, (pageH - h) / 2, w, h)
}

/**
 * The most pixels an image needs on the longest side at [dpi] for this page size, so images
 * are scaled down before going into the PDF (never up).
 */
fun maxImageSide(size: PageSize, dpi: Int): Int {
    val longestPt = if (size == PageSize.FitToImage) PageSize.A4.heightPt else maxOf(size.widthPt, size.heightPt)
    return (longestPt / 72f * dpi).roundToInt()
}

/** Rough file size, shown as "About 1.2 MB" before saving: every page with the default adjustments. */
fun estimateBytes(pageCount: Int, options: PdfOptions): Long = estimateBytes(List(pageCount) { options.adjust }, options)

/** Rough file size for pages with these adjustments (each page's own, or the default). */
fun estimateBytes(pages: List<Adjust>, options: PdfOptions): Long = pages.sumOf { adjust ->
    if (options.enhanced(adjust)) {
        // More pixels than plain Original, and crisp text costs bytes: measured 1.1–1.9 MB per textbook page at Best.
        when (options.quality) {
            Quality.Small -> 200_000L
            Quality.Balanced -> 500_000L
            Quality.Best -> 1_400_000L
        }
    } else {
        perPageWithoutEnhance(options)
    }
}

private fun perPageWithoutEnhance(options: PdfOptions): Long =
    when (options.color) {
        ColorMode.Original -> when (options.quality) {
            Quality.Small -> 120_000L
            Quality.Balanced -> 260_000L
            Quality.Best -> 650_000L
        }
        ColorMode.Grayscale -> when (options.quality) {
            Quality.Small -> 90_000L
            Quality.Balanced -> 170_000L
            Quality.Best -> 420_000L
        }
        // Measured: real documents 25–45 KB per page at Balanced, plain pages far less.
        ColorMode.BlackWhite -> when (options.quality) {
            Quality.Small -> 20_000L
            Quality.Balanced -> 35_000L
            Quality.Best -> 70_000L
        }
    }
