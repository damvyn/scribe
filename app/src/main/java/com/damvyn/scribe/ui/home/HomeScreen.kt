package com.damvyn.scribe.ui.home

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextOverflow
import com.damvyn.scribe.pdf.RecentPdf
import com.damvyn.scribe.pdf.formatSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import com.damvyn.scribe.ui.theme.ScribeTheme

@Composable
fun HomeScreen(
    recents: List<RecentPdf>,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    onOpenPdf: (RecentPdf) -> Unit,
    onSharePdf: (RecentPdf) -> Unit,
) {
    Scaffold(
        bottomBar = { CaptureBar(onCamera = onCamera, onGallery = onGallery) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
        ) {
            Text(
                stringResource(R.string.app_name),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(top = 16.dp, bottom = 20.dp),
            )
            Text(
                stringResource(R.string.recent_pdfs),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (recents.isEmpty()) {
                EmptyState(Modifier.weight(1f))
            } else {
                LazyColumn(
                    Modifier.weight(1f).padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(recents, key = { it.uri }) { pdf ->
                        RecentRow(pdf, onOpen = { onOpenPdf(pdf) }, onShare = { onSharePdf(pdf) })
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(72.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ic_document), null, Modifier.size(36.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun RecentRow(pdf: RecentPdf, onOpen: () -> Unit, onShare: () -> Unit) {
    val date = remember(pdf.savedAt) {
        DateUtils.getRelativeTimeSpanString(pdf.savedAt, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()
    }
    val pages = if (pdf.pages == 1) stringResource(R.string.pages_count_one) else stringResource(R.string.pages_count, pdf.pages)
    Surface(
        onClick = onOpen,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.ic_document), null, Modifier.size(22.dp)) }
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(pdf.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(pages, pdf.sizeBytes.takeIf { it > 0 }?.let(::formatSize), date).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            IconButton(onClick = onShare) {
                Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share_named, pdf.name), Modifier.size(20.dp))
            }
        }
    }
}

/** Gallery button on the left, big shutter button in the middle (the "Camera first" layout). */
@Composable
private fun CaptureBar(onCamera: () -> Unit, onGallery: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(top = 12.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            onClick = onGallery,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(R.drawable.ic_gallery),
                    contentDescription = stringResource(R.string.open_gallery),
                    modifier = Modifier.size(26.dp),
                )
            }
        }
        Spacer(Modifier.size(40.dp))
        Surface(
            onClick = onCamera,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(4.dp, MaterialTheme.colorScheme.primary),
            modifier = Modifier.size(84.dp),
        ) {
            Box(Modifier.padding(8.dp), contentAlignment = Alignment.Center) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(R.drawable.ic_camera),
                            contentDescription = stringResource(R.string.take_photo),
                            modifier = Modifier.size(30.dp),
                        )
                    }
                }
            }
        }
        // Empty slot the same width as the gallery button keeps the shutter centered.
        Spacer(Modifier.size(width = 96.dp, height = 56.dp))
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF121212, widthDp = 360, heightDp = 760)
@Composable
private fun HomeScreenPreview() {
    ScribeTheme { HomeScreen(emptyList(), onCamera = {}, onGallery = {}, onOpenPdf = {}, onSharePdf = {}) }
}
