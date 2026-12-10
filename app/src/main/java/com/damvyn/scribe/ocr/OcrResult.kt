package com.damvyn.scribe.ocr

/**
 * One recognised word. The box is in fractions of the page image (0 = left/top, 1 = right/bottom),
 * so it fits the image at any resolution, and later the PDF page.
 */
data class OcrWord(val text: String, val left: Float, val top: Float, val right: Float, val bottom: Float)

/** The words recognised on one page, in reading order. */
data class OcrPage(val words: List<OcrWord>) {
    val isEmpty get() = words.isEmpty()

    companion object {
        val EMPTY = OcrPage(emptyList())

        /**
         * Words found in a [width]×[height] image (boxes in pixels: left, top, right, bottom), as
         * fractions of the image. Blank words and boxes with no area are dropped; boxes are clipped
         * to the image.
         */
        fun fromPixels(width: Int, height: Int, words: List<Pair<String, IntArray>>): OcrPage {
            if (width <= 0 || height <= 0) return EMPTY
            val w = width.toFloat()
            val h = height.toFloat()
            return OcrPage(
                words.mapNotNull { (text, box) ->
                    val t = text.trim()
                    val l = box[0].coerceIn(0, width)
                    val tp = box[1].coerceIn(0, height)
                    val r = box[2].coerceIn(0, width)
                    val b = box[3].coerceIn(0, height)
                    if (t.isEmpty() || r <= l || b <= tp) null else OcrWord(t, l / w, tp / h, r / w, b / h)
                },
            )
        }
    }
}
