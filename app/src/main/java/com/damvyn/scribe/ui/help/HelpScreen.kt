package com.damvyn.scribe.ui.help

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.damvyn.scribe.R
import com.damvyn.scribe.ocr.OcrLanguages
import com.damvyn.scribe.ui.settings.languageName

/** Where to report problems. */
const val ISSUES_URL = "https://github.com/damvyn/scribe/issues"

/**
 * Help: how to use Scribe, its version, the permissions it has and why, the text recognition
 * languages installed, and where to report a problem. No back arrow: Android's back returns Home.
 */
@Composable
fun HelpScreen(ocrInstalled: List<String>, ocrActive: List<String>, downloadsAllowed: Boolean) {
    val context = LocalContext.current
    val version = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "?"
    }
    val cameraGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(stringResource(R.string.help), style = MaterialTheme.typography.headlineMedium)

            Section(R.string.help_how_title)
            listOf(R.string.help_step_add, R.string.help_step_edit, R.string.help_step_setup, R.string.help_step_save, R.string.help_step_text)
                .forEachIndexed { i, step -> Body("${i + 1}. " + stringResource(step)) }

            Section(R.string.help_about)
            Fact(R.string.help_version, version)
            Fact(R.string.help_android, Build.VERSION.RELEASE)

            Section(R.string.help_permissions)
            Permission(R.string.permission_camera, stringResource(if (cameraGranted) R.string.permission_granted else R.string.permission_not_granted), R.string.permission_camera_why)
            Permission(R.string.permission_internet, stringResource(if (downloadsAllowed) R.string.downloads_on else R.string.downloads_off), R.string.permission_internet_why)
            Permission(R.string.permission_photos, stringResource(R.string.permission_none), R.string.permission_photos_why)

            Section(R.string.text_recognition)
            for (code in ocrInstalled) {
                val pack = OcrLanguages.pack(code) ?: continue
                val kind = stringResource(if (code in OcrLanguages.BUNDLED) R.string.pack_bundled else R.string.pack_downloaded)
                val used = if (code in ocrActive) " · " + stringResource(R.string.pack_in_use) else ""
                Column {
                    Text(languageName(code), style = MaterialTheme.typography.bodyLarge)
                    Hint("$kind · ${Formatter.formatShortFileSize(context, pack.size)}$used")
                }
            }
            Hint(stringResource(R.string.help_packs_source))

            Section(R.string.help_report)
            Body(stringResource(R.string.help_report_text))
            Button(onClick = {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, ISSUES_URL.toUri())) }
            }) { Text(stringResource(R.string.help_report_button)) }
            Hint(ISSUES_URL)

            Section(R.string.help_licenses)
            Hint(stringResource(R.string.help_licenses_text))
        }
    }
}

@Composable
private fun Section(label: Int) {
    HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
    Text(stringResource(label), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
}

@Composable
private fun Body(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Fact(label: Int, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Permission(name: Int, state: String, why: Int) {
    Column {
        Fact(name, state)
        Hint(stringResource(why))
    }
}
