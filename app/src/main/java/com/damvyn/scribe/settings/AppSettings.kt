package com.damvyn.scribe.settings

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
) {
    fun toMap(): Map<String, String> = mapOf(
        CAMERA to camera.name,
        THEME to theme.name,
        PAGE_SIZE to defaults.pageSize.name,
        MARGINS to defaults.margins.toString(),
        COLOR to defaults.color.name,
        DARKNESS to defaults.darkness.toString(),
        QUALITY to defaults.quality.name,
    )

    companion object {
        private const val CAMERA = "camera"
        private const val THEME = "theme"
        private const val PAGE_SIZE = "page_size"
        private const val MARGINS = "margins"
        private const val COLOR = "color"
        private const val DARKNESS = "darkness"
        private const val QUALITY = "quality"

        /** Reads settings back; anything missing or unknown (e.g. from an older version) keeps its default. */
        fun fromMap(map: Map<String, String?>): AppSettings {
            val base = AppSettings()
            val pdf = base.defaults
            return AppSettings(
                camera = enumOr(map[CAMERA], base.camera),
                theme = enumOr(map[THEME], base.theme),
                defaults = PdfOptions(
                    pageSize = enumOr(map[PAGE_SIZE], pdf.pageSize),
                    color = enumOr(map[COLOR], pdf.color),
                    quality = enumOr(map[QUALITY], pdf.quality),
                    margins = map[MARGINS]?.toBooleanStrictOrNull() ?: pdf.margins,
                    darkness = map[DARKNESS]?.toFloatOrNull()?.coerceIn(-1f, 1f) ?: pdf.darkness,
                ),
            )
        }

        private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: fallback
    }
}

