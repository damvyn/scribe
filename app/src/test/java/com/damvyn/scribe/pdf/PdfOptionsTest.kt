package com.damvyn.scribe.pdf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PdfOptionsTest {
    private val eps = 0.01f

    @Test
    fun portraitImageCenteredOnA4WithMargins() {
        // A4-shaped image: fills the width inside the margins.
        val p = placeImage(PageSize.A4, 1000, 1414, margins = true)
        assertEquals(595.28f, p.pageW, eps)
        assertEquals(841.89f, p.pageH, eps)
        assertEquals(595.28f - 2 * MARGIN_PT, p.w, 0.5f)
        assertEquals(MARGIN_PT, p.x, 0.5f)
        assertTrue(p.y >= MARGIN_PT - 0.5f)
        assertEquals(p.pageH - p.y - p.h, p.y, 0.01f) // vertically centered
    }

    @Test
    fun landscapeImageTurnsThePage() {
        val p = placeImage(PageSize.A4, 2000, 1000, margins = false)
        assertEquals(841.89f, p.pageW, eps)
        assertEquals(595.28f, p.pageH, eps)
        assertEquals(841.89f, p.w, eps) // limited by width: 2:1 image on a 1.41:1 page
        assertEquals(0f, p.x, eps)
    }

    @Test
    fun noMarginsFillsTheLimitingSide() {
        val p = placeImage(PageSize.Letter, 600, 1200, margins = false)
        assertEquals(792f, p.h, eps)
        assertEquals(396f, p.w, eps)
        assertEquals((612f - 396f) / 2, p.x, eps)
        assertEquals(0f, p.y, eps)
    }

    @Test
    fun fitToImageMakesPageShapedLikeTheImage() {
        val p = placeImage(PageSize.FitToImage, 1000, 500, margins = false)
        assertEquals(595.28f, p.pageW, eps)
        assertEquals(297.64f, p.pageH, eps)
        assertEquals(p.pageW, p.w, eps)
        assertEquals(p.pageH, p.h, eps)
    }

    @Test
    fun fitToImageWithMarginsAddsBorderAllAround() {
        val p = placeImage(PageSize.FitToImage, 1000, 1000, margins = true)
        assertEquals(MARGIN_PT, p.x, eps)
        assertEquals(MARGIN_PT, p.y, eps)
        assertEquals(p.pageH - 2 * MARGIN_PT, p.h, eps)
    }

    @Test
    fun maxImageSideFollowsDpi() {
        assertEquals(1754, maxImageSide(PageSize.A4, 150))   // 11.69 in × 150
        assertEquals(1650, maxImageSide(PageSize.Letter, 150)) // 11 in × 150
        assertEquals(maxImageSide(PageSize.A4, 200), maxImageSide(PageSize.FitToImage, 200))
    }

    @Test
    fun blackWhiteUsesHigherDpiButSmallerEstimate() {
        val color = PdfOptions(color = ColorMode.Original, quality = Quality.Balanced, adjust = Adjust(enhance = false))
        val bw = color.copy(color = ColorMode.BlackWhite)
        assertTrue(bw.dpi() > color.dpi())
        assertTrue(estimateBytes(5, bw) < estimateBytes(5, color))
        val gray = color.copy(color = ColorMode.Grayscale)
        assertEquals(bw.dpi(), gray.dpi())
        assertTrue(estimateBytes(5, bw) < estimateBytes(5, gray))
        assertEquals(0L, estimateBytes(0, color))
    }

    @Test
    fun enhancedColourGetsTextResolution() {
        val plain = PdfOptions(color = ColorMode.Original, quality = Quality.Balanced, adjust = Adjust(enhance = false))
        val enhanced = plain.copy(adjust = Adjust())
        assertTrue(enhanced.enhanced())
        assertEquals(Quality.Balanced.scanDpi, enhanced.dpi())
        assertEquals(Quality.Balanced.colorDpi, plain.dpi())
        assertTrue(estimateBytes(5, enhanced) > estimateBytes(5, enhanced.copy(color = ColorMode.BlackWhite)))
        assertTrue(estimateBytes(5, enhanced) > estimateBytes(5, plain)) // more pixels, crisper text
        // Enhance belongs to Original: it changes nothing for Grayscale or B&W.
        val gray = enhanced.copy(color = ColorMode.Grayscale)
        assertTrue(!gray.enhanced())
        assertEquals(estimateBytes(5, gray.copy(adjust = Adjust(enhance = false))), estimateBytes(5, gray))
    }
}
