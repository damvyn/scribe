package com.damvyn.scribe.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import android.text.format.Formatter
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import com.damvyn.scribe.ocr.OcrLanguages
import java.util.Locale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import com.damvyn.scribe.pdf.ColorMode
import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.settings.AppSettings
import com.damvyn.scribe.settings.CameraChoice
import com.damvyn.scribe.settings.ThemeChoice
import com.damvyn.scribe.ui.save.ColorChoice
import com.damvyn.scribe.ui.save.DarknessSlider
import com.damvyn.scribe.ui.save.PageSizeChoice
import com.damvyn.scribe.ui.save.QualityChoice
import com.damvyn.scribe.ui.save.Segmented
import com.damvyn.scribe.ui.save.SwitchRow

/**
 * Settings: which camera to use, light/dark look, and the defaults every new PDF starts with.
 * Changes are saved at once. No back arrow: Android's back gesture or button returns to Home.
 */
@Composable
fun SettingsScreen(
    settings: AppSettings,
    onChange: (AppSettings) -> Unit,
    /** Text recognition languages with a pack here (bundled or downloaded). */
    ocrInstalled: List<String> = OcrLanguages.BUNDLED,
    /** The languages recognised now (the user's choice, or the phone's languages). */
    ocrActive: List<String> = listOf("eng"),
    /** Language downloads running, with progress 0..1. */
    downloads: Map<String, Float> = emptyMap(),
    onDownload: (String) -> Unit = {},
    onDeleteLanguage: (String) -> Unit = {},
) {
    val pdf = settings.defaults
    fun setPdf(change: PdfOptions.() -> PdfOptions) = onChange(settings.copy(defaults = pdf.change()))
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.settings), style = MaterialTheme.typography.headlineMedium)

            Section(R.string.settings_camera)
            val cameras = listOf(CameraChoice.Scribe, CameraChoice.Google)
            Segmented(listOf(R.string.camera_scribe, R.string.camera_google), cameras.indexOf(settings.camera)) {
                onChange(settings.copy(camera = cameras[it]))
            }
            Hint(if (settings.camera == CameraChoice.Scribe) R.string.camera_scribe_hint else R.string.camera_google_hint)

            Section(R.string.appearance)
            val themes = listOf(ThemeChoice.System, ThemeChoice.Light, ThemeChoice.Dark)
            Segmented(listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark), themes.indexOf(settings.theme)) {
                onChange(settings.copy(theme = themes[it]))
            }

            Section(R.string.pdf_defaults)
            Hint(R.string.pdf_defaults_hint)
            Label(R.string.tab_size)
            PageSizeChoice(pdf.pageSize) { s -> setPdf { copy(pageSize = s) } }
            SwitchRow(R.string.margins, pdf.margins, { m -> setPdf { copy(margins = m) } })
            Label(R.string.color)
            ColorChoice(pdf.color) { m -> setPdf { copy(color = m) } }
            if (pdf.color == ColorMode.Original) {
                SwitchRow(R.string.enhance, pdf.adjust.enhance, { on -> setPdf { copy(adjust = adjust.copy(enhance = on)) } }, hint = R.string.enhance_hint)
            } else {
                DarknessSlider(pdf.darkness) { d -> setPdf { copy(darkness = d) } }
            }
            Label(R.string.quality)
            QualityChoice(pdf.quality) { q -> setPdf { copy(quality = q) } }

            Section(R.string.text_recognition)
            SwitchRow(R.string.searchable_text, pdf.searchable, { on -> setPdf { copy(searchable = on) } }, hint = R.string.searchable_text_hint)
            Label(R.string.ocr_languages)
            Hint(R.string.ocr_languages_hint)
            for (code in ocrInstalled) {
                val checked = code in ocrActive
                LanguageRow(code, checked, onDelete = if (code in OcrLanguages.BUNDLED) null else { { onDeleteLanguage(code) } }) { on ->
                    val next = if (on) ocrActive + code else ocrActive - code
                    // At least one language: Tesseract needs one.
                    if (next.isNotEmpty()) onChange(settings.copy(ocrLanguages = next))
                }
            }
            SwitchRow(
                R.string.allow_downloads,
                settings.allowDownloads,
                { on -> onChange(settings.copy(allowDownloads = on)) },
                hint = R.string.allow_downloads_hint,
            )
            if (settings.allowDownloads) {
                Label(R.string.more_languages)
                for (pack in OcrLanguages.PACKS.filter { it.code !in ocrInstalled }) {
                    DownloadRow(pack.code, pack.size, downloads[pack.code]) { onDownload(pack.code) }
                }
            }
        }
    }
}

/** A language's name, from Android, in the app's language ("ukr" → "Українська"). */
@Composable
fun languageName(code: String): String {
    val iso = OcrLanguages.AVAILABLE[code] ?: code
    val ui = LocalConfiguration.current.locales[0]
    return Locale.forLanguageTag(iso).getDisplayLanguage(ui).replaceFirstChar { it.titlecase(ui) }
}

/** An installed language with a checkbox, and a delete button if it was downloaded. */
@Composable
private fun LanguageRow(code: String, checked: Boolean, onDelete: (() -> Unit)?, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(40.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked, onCheckedChange = null, modifier = Modifier.padding(end = 12.dp))
            Text(languageName(code), style = MaterialTheme.typography.bodyLarge)
        }
        if (onDelete != null) {
            IconButton(onClick = onDelete) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete_language, languageName(code)))
            }
        }
    }
}

/** A language that can be downloaded: name, size, and a download button or its progress. */
@Composable
private fun DownloadRow(code: String, size: Long, progress: Float?, onDownload: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(languageName(code), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(start = 4.dp))
        Text(
            Formatter.formatShortFileSize(LocalContext.current, size),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            if (progress != null) {
                CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
            } else {
                IconButton(onClick = onDownload) {
                    Icon(painterResource(R.drawable.ic_download), stringResource(R.string.download_language, languageName(code)))
                }
            }
        }
    }
}

@Composable
private fun Section(label: Int) {
    HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(stringResource(label), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Label(label: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.labelLarge, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun Hint(text: Int) {
    Text(stringResource(text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
