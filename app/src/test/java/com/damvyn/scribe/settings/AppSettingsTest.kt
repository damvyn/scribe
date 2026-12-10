package com.damvyn.scribe.settings

import com.damvyn.scribe.pdf.Adjust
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

    @Test
    fun darknessThatIsNotANumberKeepsTheDefault() {
        val base = PdfOptions().darkness
        listOf("NaN", "Infinity", "-Infinity").forEach {
            assertEquals(it, base, AppSettings.fromMap(mapOf("darkness" to it)).defaults.darkness)
        }
    }

    @Test
    fun onlyChangedSettingsAreStored() {
        assertEquals(emptyMap<String, String>(), AppSettings().changedMap())
        val s = AppSettings(theme = ThemeChoice.Dark, defaults = PdfOptions(color = ColorMode.BlackWhite))
        assertEquals(mapOf("theme" to "Dark", "color" to "BlackWhite"), s.changedMap())
        assertEquals(s, AppSettings.fromMap(s.changedMap()))
    }

    @Test
    fun enhanceIsOnByDefaultAndCanBeTurnedOff() {
        assertEquals(true, AppSettings().defaults.adjust.enhance)
        assertEquals(true, AppSettings.fromMap(emptyMap()).defaults.adjust.enhance) // settings saved before Enhance existed
        val off = AppSettings(defaults = PdfOptions(adjust = Adjust(enhance = false)))
        assertEquals(mapOf("enhance" to "false"), off.changedMap())
        assertEquals(off, AppSettings.fromMap(off.changedMap()))
    }

    @Test
    fun adjustmentsRoundTripAndStayInRange() {
        val custom = AppSettings(defaults = PdfOptions(adjust = Adjust(enhance = false, strength = 0.8f, brightness = -0.3f, contrast = 0.4f, sharpness = 0f)))
        assertEquals(custom, AppSettings.fromMap(custom.changedMap()))
        val wild = AppSettings.fromMap(mapOf("strength" to "7", "brightness" to "-9", "contrast" to "NaN", "sharpness" to "x"))
        assertEquals(Adjust(strength = 1f, brightness = -1f), wild.defaults.adjust)
    }

    @Test
    fun pdfOptionsRoundTripOnTheirOwn() {
        val o = PdfOptions(PageSize.Letter, ColorMode.Grayscale, Quality.Small, margins = false, darkness = -0.25f)
        assertEquals(o, pdfOptionsFromMap(o.toMap()))
    }

    @Test
    fun textRecognitionIsOffByDefaultAndRoundTrips() {
        assertEquals(false, AppSettings().defaults.searchable)
        assertEquals(emptyList<String>(), AppSettings().ocrLanguages)
        val s = AppSettings(defaults = PdfOptions(searchable = true), ocrLanguages = listOf("ukr", "eng", "pol"))
        assertEquals(s, AppSettings.fromMap(s.changedMap()))
        // Unknown language codes from a broken or newer setting are dropped.
        assertEquals(listOf("deu"), AppSettings.fromMap(mapOf("ocr_languages" to "xyz,deu")).ocrLanguages)
    }
}
