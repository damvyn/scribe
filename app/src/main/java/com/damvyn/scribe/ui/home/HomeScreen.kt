package com.damvyn.scribe.ui.home

import android.text.format.Formatter
import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.DpOffset
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.IconButton
import androidx.compose.runtime.remember
import androidx.compose.ui.text.style.TextOverflow
import com.damvyn.scribe.pdf.RecentPdf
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
import androidx.compose.ui.res.pluralStringResource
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
    onRenamePdf: (RecentPdf, newName: String) -> Unit,
    onDeletePdf: (RecentPdf) -> Unit,
    onRemovePdf: (RecentPdf) -> Unit,
    onSettings: () -> Unit,
    onHelp: () -> Unit = {},
) {
    // Which PDF a dialog is open for (by uri, so it survives rotation).
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    Scaffold(
        bottomBar = { CaptureBar(onCamera = onCamera, onGallery = onGallery) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onHelp) {
                    Icon(painterResource(R.drawable.ic_help), stringResource(R.string.help))
                }
                IconButton(onClick = onSettings) {
                    Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings))
                }
            }
            if (recents.isEmpty()) {
                EmptyState(Modifier.weight(1f))
            } else {
                Text(
                    stringResource(R.string.recent_pdfs),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LazyColumn(
                    Modifier.weight(1f).padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(recents, key = { it.uri }) { pdf ->
                        RecentRow(
                            pdf,
                            onOpen = { onOpenPdf(pdf) },
                            onShare = { onSharePdf(pdf) },
                            onRename = { renaming = pdf.uri },
                            onDelete = { deleting = pdf.uri },
                            onRemove = { onRemovePdf(pdf) },
                        )
                    }
                }
            }
        }
    }
    recents.find { it.uri == renaming }?.let { pdf ->
        RenameDialog(
            pdf,
            onRename = { onRenamePdf(pdf, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
    recents.find { it.uri == deleting }?.let { pdf ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_body, pdf.name)) },
            confirmButton = {
                TextButton(onClick = { onDeletePdf(pdf); deleting = null }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun EmptyState(modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            painterResource(if (com.damvyn.scribe.ui.theme.isLightTheme()) R.drawable.ic_scan_mark_light else R.drawable.ic_scan_mark),
            contentDescription = null,
            tint = androidx.compose.ui.graphics.Color.Unspecified, // keep the mark's own colors
            modifier = Modifier.size(88.dp),
        )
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
private fun RecentRow(
    pdf: RecentPdf,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onRemove: () -> Unit,
) {
    val now = System.currentTimeMillis()
    val justNow = stringResource(R.string.just_now)
    val date = remember(pdf.savedAt) {
        if (pdf.savedJustNow(now)) justNow
        else DateUtils.getRelativeTimeSpanString(pdf.savedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
    val pages = pluralStringResource(R.plurals.pages_count, pdf.pages, pdf.pages)
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    val optionsLabel = stringResource(R.string.pdf_options, pdf.name)
    Box {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                Modifier
                    .combinedClickable(
                        onClick = onOpen,
                        onLongClick = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            menuOpen = true
                        },
                        onLongClickLabel = optionsLabel,
                    )
                    .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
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
                        listOfNotNull(pages, pdf.sizeBytes.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }, date).joinToString(" · "),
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
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            offset = DpOffset(56.dp, 0.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            MenuItem(R.string.rename, R.drawable.ic_edit) { menuOpen = false; onRename() }
            MenuItem(R.string.remove_from_list, R.drawable.ic_remove_list) { menuOpen = false; onRemove() }
            MenuItem(R.string.delete, R.drawable.ic_delete, danger = true) { menuOpen = false; onDelete() }
        }
    }
}

@Composable
private fun MenuItem(label: Int, icon: Int, danger: Boolean = false, onClick: () -> Unit) {
    val color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    DropdownMenuItem(
        text = { Text(stringResource(label), color = color) },
        leadingIcon = { Icon(painterResource(icon), null, Modifier.size(20.dp), tint = color) },
        onClick = onClick,
    )
}

@Composable
private fun RenameDialog(pdf: RecentPdf, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    // Opens with the whole name selected and the keyboard up, so typing replaces it.
    var field by rememberSaveable(pdf.uri, stateSaver = TextFieldValue.Saver) {
        val base = pdf.name.removeSuffix(".pdf")
        mutableStateOf(TextFieldValue(base, selection = TextRange(0, base.length)))
    }
    val name = field.text
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_title)) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                modifier = Modifier.focusRequester(focus),
                singleLine = true,
                suffix = { Text(".pdf") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onRename(name) }),
            )
        },
        confirmButton = {
            TextButton(onClick = { onRename(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.rename)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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
    ScribeTheme { HomeScreen(emptyList(), onCamera = {}, onGallery = {}, onOpenPdf = {}, onSharePdf = {}, onRenamePdf = { _, _ -> }, onDeletePdf = {}, onRemovePdf = {}, onSettings = {}) }
}
