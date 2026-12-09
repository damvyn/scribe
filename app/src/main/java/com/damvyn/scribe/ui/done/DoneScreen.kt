package com.damvyn.scribe.ui.done

import android.text.format.Formatter
import androidx.core.net.toUri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import com.damvyn.scribe.pdf.RecentPdf
import com.damvyn.scribe.ui.openPdf
import com.damvyn.scribe.ui.sharePdf

@Composable
fun DoneScreen(pdf: RecentPdf, inDownloads: Boolean, onBackToEdit: () -> Unit, onFinish: () -> Unit) {
    val context = LocalContext.current
    val uri = pdf.uri.toUri()
    // A Surface sets the light text color; without it, text drew in Material's default (dark) color.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().navigationBarsPadding().padding(24.dp)) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(88.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(44.dp)) }
                }
                Spacer(Modifier.height(24.dp))
                Text(stringResource(R.string.pdf_saved), style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(8.dp))
                Text(pdf.name, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                Spacer(Modifier.height(4.dp))
                val pages = pluralStringResource(R.plurals.pages_count, pdf.pages, pdf.pages)
                val details = buildList {
                    add(pages)
                    if (pdf.sizeBytes > 0) add(Formatter.formatShortFileSize(context, pdf.sizeBytes))
                    if (inDownloads) add(stringResource(R.string.downloads_folder))
                }.joinToString(" · ")
                Text(details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(
                    onClick = { openPdf(context, uri) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(painterResource(R.drawable.ic_open), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.open))
                }
                Button(
                    onClick = { sharePdf(context, uri) },
                    shape = CircleShape,
                    contentPadding = PaddingValues(vertical = 14.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(painterResource(R.drawable.ic_share), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.share))
                }
            }
            // The pages are kept until Finish, so a wrong page can be fixed and the PDF saved again.
            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(onClick = onBackToEdit, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.back_to_edit), textAlign = TextAlign.Center)
                }
                TextButton(onClick = onFinish, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.finish))
                }
            }
        }
    }
}
