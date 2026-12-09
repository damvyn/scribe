package com.damvyn.scribe.ui.settings

import androidx.compose.foundation.layout.Arrangement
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
fun SettingsScreen(settings: AppSettings, onChange: (AppSettings) -> Unit) {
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
            Label(R.string.tab_page)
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
