package com.damvyn.scribe.settings

import com.damvyn.scribe.ocr.OcrLanguages
import com.damvyn.scribe.pdf.Adjust
import com.damvyn.scribe.pdf.PdfOptions

/** Which camera the shutter button opens. */
enum class CameraChoice {
    /** Scribe's own camera (CameraX + OpenCV page detection): works on every phone. */
    Scribe,

    /** Google's ML Kit document scanner (needs Google Play services); falls back to [Scribe]. */
    Google,
}

enum class ThemeChoice { System, Light, Dark }

/**
 * The user's settings. [defaults] is what every new PDF starts with on the Save screen.
 * Plain Kotlin, stored as text ([toMap] / [fromMap]), so it can be unit-tested on the JVM.
 */
data class AppSettings(
    val camera: CameraChoice = CameraChoice.Scribe,
    val theme: ThemeChoice = ThemeChoice.System,
    val defaults: PdfOptions = PdfOptions(),
    /** Text recognition languages (Tesseract codes, in order); empty = the phone's languages. */
    val ocrLanguages: List<String> = emptyList(),
    /** Lets Scribe download more languages. Off: the app never connects to the internet. */
    val allowDownloads: Boolean = false,
) {
    fun toMap(): Map<String, String> = mapOf(
        CAMERA to camera.name,
        THEME to theme.name,
        OCR_LANGUAGES to OcrLanguages.encode(ocrLanguages),
        ALLOW_DOWNLOADS to allowDownloads.toString(),
    ) + defaults.toMap()

    /**
     * Only the settings that differ from the app's own defaults. Storing just these means a
     * better default in a later version still reaches users who never changed that setting.
     */
    fun changedMap(): Map<String, String> {
        val base = AppSettings().toMap()
        return toMap().filter { (key, value) -> base[key] != value }
    }

    companion object {
        private const val CAMERA = "camera"
        private const val THEME = "theme"
        private const val OCR_LANGUAGES = "ocr_languages"
        private const val ALLOW_DOWNLOADS = "allow_downloads"

        /** Reads settings back; anything missing or unknown (e.g. from an older version) keeps its default. */
        fun fromMap(map: Map<String, String?>): AppSettings {
            val base = AppSettings()
            return AppSettings(
                camera = enumOr(map[CAMERA], base.camera),
                theme = enumOr(map[THEME], base.theme),
                defaults = pdfOptionsFromMap(map),
                ocrLanguages = OcrLanguages.decode(map[OCR_LANGUAGES]),
                allowDownloads = map[ALLOW_DOWNLOADS]?.toBooleanStrictOrNull() ?: base.allowDownloads,
            )
        }
    }
}

private const val PAGE_SIZE = "page_size"
private const val MARGINS = "margins"
private const val COLOR = "color"
private const val DARKNESS = "darkness"
private const val QUALITY = "quality"
private const val ENHANCE = "enhance"
private const val STRENGTH = "strength"
private const val BRIGHTNESS = "brightness"
private const val CONTRAST = "contrast"
private const val SHARPNESS = "sharpness"
private const val SEARCHABLE = "searchable"

/** PDF options as text: used for the Settings defaults and to keep a PDF in progress. */
fun PdfOptions.toMap(): Map<String, String> = mapOf(
    PAGE_SIZE to pageSize.name,
    MARGINS to margins.toString(),
    COLOR to color.name,
    DARKNESS to darkness.toString(),
    QUALITY to quality.name,
    ENHANCE to adjust.enhance.toString(),
    STRENGTH to adjust.strength.toString(),
    BRIGHTNESS to adjust.brightness.toString(),
    CONTRAST to adjust.contrast.toString(),
    SHARPNESS to adjust.sharpness.toString(),
    SEARCHABLE to searchable.toString(),
)

/** Reads [toMap] back; anything missing, unknown or out of range keeps its default. */
fun pdfOptionsFromMap(map: Map<String, String?>): PdfOptions {
    val base = PdfOptions()
    return PdfOptions(
        pageSize = enumOr(map[PAGE_SIZE], base.pageSize),
        color = enumOr(map[COLOR], base.color),
        quality = enumOr(map[QUALITY], base.quality),
        margins = map[MARGINS]?.toBooleanStrictOrNull() ?: base.margins,
        // "NaN" parses as a float but would break the slider and the B&W threshold.
        darkness = map.float(DARKNESS, -1f, 1f) ?: base.darkness,
        adjust = Adjust(
            enhance = map[ENHANCE]?.toBooleanStrictOrNull() ?: base.adjust.enhance,
            strength = map.float(STRENGTH, 0f, 1f) ?: base.adjust.strength,
            brightness = map.float(BRIGHTNESS, -1f, 1f) ?: base.adjust.brightness,
            contrast = map.float(CONTRAST, -1f, 1f) ?: base.adjust.contrast,
            sharpness = map.float(SHARPNESS, 0f, 1f) ?: base.adjust.sharpness,
        ),
        searchable = map[SEARCHABLE]?.toBooleanStrictOrNull() ?: base.searchable,
    )
}

private fun Map<String, String?>.float(key: String, min: Float, max: Float): Float? =
    this[key]?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(min, max)

private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: fallback
