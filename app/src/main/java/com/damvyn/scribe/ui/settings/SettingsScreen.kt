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
import com.damvyn.scribe.pdf.PageSize
import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.pdf.Quality
import com.damvyn.scribe.settings.AppSettings
import com.damvyn.scribe.settings.CameraChoice
import com.damvyn.scribe.settings.ThemeChoice
import com.damvyn.scribe.ui.save.Choice
import com.damvyn.scribe.ui.save.Chips
import com.damvyn.scribe.ui.save.DarknessSlider
import com.damvyn.scribe.ui.save.EnhanceRow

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
            Chips {
                Choice(settings.camera == CameraChoice.Scribe, R.string.camera_scribe) { onChange(settings.copy(camera = CameraChoice.Scribe)) }
                Choice(settings.camera == CameraChoice.Google, R.string.camera_google) { onChange(settings.copy(camera = CameraChoice.Google)) }
            }
            Hint(if (settings.camera == CameraChoice.Scribe) R.string.camera_scribe_hint else R.string.camera_google_hint)

            Section(R.string.appearance)
            Chips {
                Choice(settings.theme == ThemeChoice.System, R.string.theme_system) { onChange(settings.copy(theme = ThemeChoice.System)) }
                Choice(settings.theme == ThemeChoice.Light, R.string.theme_light) { onChange(settings.copy(theme = ThemeChoice.Light)) }
                Choice(settings.theme == ThemeChoice.Dark, R.string.theme_dark) { onChange(settings.copy(theme = ThemeChoice.Dark)) }
            }

            Section(R.string.pdf_defaults)
            Hint(R.string.pdf_defaults_hint)
            Label(R.string.tab_page)
            Chips {
                Choice(pdf.pageSize == PageSize.A4, R.string.size_a4) { setPdf { copy(pageSize = PageSize.A4) } }
                Choice(pdf.pageSize == PageSize.Letter, R.string.size_letter) { setPdf { copy(pageSize = PageSize.Letter) } }
                Choice(pdf.pageSize == PageSize.FitToImage, R.string.size_fit) { setPdf { copy(pageSize = PageSize.FitToImage) } }
                Choice(pdf.margins, R.string.margins) { setPdf { copy(margins = !margins) } }
            }
            Label(R.string.color)
            Chips {
                Choice(pdf.color == ColorMode.Original, R.string.color_original) { setPdf { copy(color = ColorMode.Original) } }
                Choice(pdf.color == ColorMode.Grayscale, R.string.color_gray) { setPdf { copy(color = ColorMode.Grayscale) } }
                Choice(pdf.color == ColorMode.BlackWhite, R.string.color_bw) { setPdf { copy(color = ColorMode.BlackWhite) } }
            }
            if (pdf.color == ColorMode.Original) {
                EnhanceRow(pdf.adjust.enhance) { setPdf { copy(adjust = adjust.copy(enhance = !adjust.enhance)) } }
            } else {
                DarknessSlider(pdf.darkness) { d -> setPdf { copy(darkness = d) } }
            }
            Label(R.string.quality)
            Chips {
                Choice(pdf.quality == Quality.Small, R.string.quality_small) { setPdf { copy(quality = Quality.Small) } }
                Choice(pdf.quality == Quality.Balanced, R.string.quality_balanced) { setPdf { copy(quality = Quality.Balanced) } }
                Choice(pdf.quality == Quality.Best, R.string.quality_best) { setPdf { copy(quality = Quality.Best) } }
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
