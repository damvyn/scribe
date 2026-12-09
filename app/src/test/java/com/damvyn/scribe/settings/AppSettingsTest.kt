package com.damvyn.scribe.settings

import com.damvyn.scribe.pdf.ColorMode
import com.damvyn.scribe.pdf.PageSize
import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.pdf.Quality
import org.junit.Assert.assertEquals
import org.junit.Test

class AppSettingsTest {
    @Test
    fun defaultsAreScribeCameraSystemThemeAndStandardPdf() {
        val s = AppSettings()
        assertEquals(CameraChoice.Scribe, s.camera)
        assertEquals(ThemeChoice.System, s.theme)
        assertEquals(PdfOptions(), s.defaults)
    }

    @Test
    fun roundTripsThroughText() {
        val s = AppSettings(
            camera = CameraChoice.Google,
            theme = ThemeChoice.Light,
            defaults = PdfOptions(PageSize.FitToImage, ColorMode.BlackWhite, Quality.Best, margins = false, darkness = 0.5f),
        )
        assertEquals(s, AppSettings.fromMap(s.toMap()))
    }

    @Test
    fun nothingStoredGivesDefaults() {
        assertEquals(AppSettings(), AppSettings.fromMap(emptyMap()))
    }

    @Test
    fun unknownOrBrokenValuesKeepTheirDefaults() {
        val s = AppSettings.fromMap(
            mapOf("camera" to "Polaroid", "theme" to null, "page_size" to "A3", "margins" to "maybe", "darkness" to "x", "quality" to "Best"),
        )
        assertEquals(AppSettings(defaults = PdfOptions(quality = Quality.Best)), s)
    }

    @Test
    fun darknessIsClampedToTheSliderRange() {
        assertEquals(1f, AppSettings.fromMap(mapOf("darkness" to "7")).defaults.darkness)
        assertEquals(-1f, AppSettings.fromMap(mapOf("darkness" to "-3")).defaults.darkness)
    }
}
