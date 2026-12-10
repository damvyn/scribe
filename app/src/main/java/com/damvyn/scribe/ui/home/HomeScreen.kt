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
import com.damvyn.scribe.pages.Draft
import androidx.compose.runtime.produceState
import androidx.compose.foundation.lazy.rememberLazyListState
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
    /** PDFs in progress, shown as folders above the PDFs. */
    drafts: List<Draft> = emptyList(),
    onOpenDraft: (Draft) -> Unit = {},
    onRenameDraft: (Draft, newName: String) -> Unit = { _, _ -> },
    onDeleteDraft: (Draft) -> Unit = {},
    /** The folder a PDF is in, for "Remove from list" ("Download/Scribe"), or null if unknown. */
    pdfFolder: suspend (RecentPdf) -> String? = { null },
) {
    // Which item a dialog is open for, by key ("pdf:<uri>" or "draft:<id>"), so it survives rotation.
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    var removing by rememberSaveable { mutableStateOf<String?>(null) }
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
            if (recents.isEmpty() && drafts.isEmpty()) {
                EmptyState(Modifier.weight(1f))
            } else {
                val listState = rememberLazyListState()
                // Folders load a moment after the PDFs, and a list keeps its first item in place:
                // without this, a new folder would appear above the top, out of sight.
                LaunchedEffect(drafts.firstOrNull()?.id) { listState.scrollToItem(0) }
                LazyColumn(
                    Modifier.weight(1f),
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (drafts.isNotEmpty()) {
                        item(key = "drafts") { ListHeader(R.string.drafts_header) }
                        items(drafts, key = { "draft:" + it.id }) { draft ->
                            DraftRow(
                                draft,
                                onOpen = { onOpenDraft(draft) },
                                onRename = { renaming = "draft:" + draft.id },
                                onDelete = { deleting = "draft:" + draft.id },
                            )
                        }
                    }
                    if (recents.isNotEmpty()) {
                        item(key = "pdfs") { ListHeader(R.string.recent_pdfs, top = if (drafts.isEmpty()) 0.dp else 12.dp) }
                        items(recents, key = { "pdf:" + it.uri }) { pdf ->
                            RecentRow(
                                pdf,
                                onOpen = { onOpenPdf(pdf) },
                                onShare = { onSharePdf(pdf) },
                                onRename = { renaming = "pdf:" + pdf.uri },
                                onDelete = { deleting = "pdf:" + pdf.uri },
                                onRemove = { removing = "pdf:" + pdf.uri },
                            )
                        }
                    }
                }
            }
        }
    }
    recents.find { "pdf:" + it.uri == renaming }?.let { pdf ->
        RenameDialog(
            key = renaming.orEmpty(),
            title = R.string.rename_title,
            initial = pdf.name.removeSuffix(".pdf"),
            suffix = ".pdf",
            onRename = { onRenamePdf(pdf, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
    drafts.find { "draft:" + it.id == renaming }?.let { draft ->
        RenameDialog(
            key = renaming.orEmpty(),
            title = R.string.rename_folder_title,
            initial = draft.name,
            suffix = null,
            onRename = { onRenameDraft(draft, it); renaming = null },
            onDismiss = { renaming = null },
        )
    }
    recents.find { "pdf:" + it.uri == deleting }?.let { pdf ->
        ConfirmDialog(
            title = stringResource(R.string.delete_title),
            body = stringResource(R.string.delete_body, pdf.name),
            confirm = R.string.delete,
            danger = true,
            onConfirm = { onDeletePdf(pdf); deleting = null },
            onDismiss = { deleting = null },
        )
    }
    drafts.find { "draft:" + it.id == deleting }?.let { draft ->
        ConfirmDialog(
            title = stringResource(R.string.delete_folder_title),
            body = pluralStringResource(R.plurals.delete_folder_body, draft.pages.size, draft.name, draft.pages.size),
            confirm = R.string.delete,
            danger = true,
            onConfirm = { onDeleteDraft(draft); deleting = null },
            onDismiss = { deleting = null },
        )
    }
    recents.find { "pdf:" + it.uri == removing }?.let { pdf ->
        val folder by produceState<String?>(null, pdf.uri) { value = pdfFolder(pdf) }
        val where = folder?.let { folderLabel(it) }
        ConfirmDialog(
            title = stringResource(R.string.remove_title),
            body = if (where != null) stringResource(R.string.remove_body, pdf.name, where) else stringResource(R.string.remove_body_unknown, pdf.name),
            confirm = R.string.remove,
            danger = false,
            onConfirm = { onRemovePdf(pdf); removing = null },
            onDismiss = { removing = null },
        )
    }
}

/** A folder path as the user knows it: Scribe's own folders by their names, others as "A › B". */
@Composable
private fun folderLabel(path: String): String = when (path) {
    "Download/Scribe" -> stringResource(R.string.downloads_folder)
    else -> path.replace("/", " › ")
}

@Composable
private fun ListHeader(label: Int, top: androidx.compose.ui.unit.Dp = 0.dp) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = top),
    )
}

@Composable
private fun ConfirmDialog(title: String, body: String, confirm: Int, danger: Boolean, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(body) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(confirm), color = if (danger) MaterialTheme.colorScheme.error else androidx.compose.ui.graphics.Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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

/** "3 pages · 5 minutes ago" ("Just now" in the first minute). */
@Composable
private fun pagesAndTime(pages: Int, at: Long, size: Long = 0): String {
    val now = System.currentTimeMillis()
    val justNow = stringResource(R.string.just_now)
    val date = remember(at) {
        if (now - at in 0 until 60_000) justNow
        else DateUtils.getRelativeTimeSpanString(at, now, DateUtils.MINUTE_IN_MILLIS).toString()
    }
    val count = pluralStringResource(R.plurals.pages_count, pages, pages)
    val context = LocalContext.current
    return listOfNotNull(count, size.takeIf { it > 0 }?.let { Formatter.formatShortFileSize(context, it) }, date).joinToString(" · ")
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
    ItemRow(
        icon = R.drawable.ic_document,
        title = pdf.name,
        subtitle = pagesAndTime(pdf.pages, pdf.savedAt, pdf.sizeBytes),
        onOpen = onOpen,
        trailing = {
            IconButton(onClick = onShare) {
                Icon(painterResource(R.drawable.ic_share), stringResource(R.string.share_named, pdf.name), Modifier.size(20.dp))
            }
        },
    ) { close ->
        MenuItem(R.string.rename, R.drawable.ic_edit) { close(); onRename() }
        MenuItem(R.string.remove_from_list, R.drawable.ic_remove_list) { close(); onRemove() }
        MenuItem(R.string.delete, R.drawable.ic_delete, danger = true) { close(); onDelete() }
    }
}

/** A PDF in progress: a folder with its pages, opened in the editor. */
@Composable
private fun DraftRow(draft: Draft, onOpen: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    ItemRow(
        icon = R.drawable.ic_folder,
        title = draft.name,
        subtitle = pagesAndTime(draft.pages.size, draft.updatedAt),
        onOpen = onOpen,
        trailing = { Spacer(Modifier.size(12.dp)) },
    ) { close ->
        MenuItem(R.string.rename, R.drawable.ic_edit) { close(); onRename() }
        MenuItem(R.string.delete, R.drawable.ic_delete, danger = true) { close(); onDelete() }
    }
}

/** A row on Home: icon, title and details; tap opens it, long-press shows [menu]. */
@Composable
private fun ItemRow(
    icon: Int,
    title: String,
    subtitle: String,
    onOpen: () -> Unit,
    trailing: @Composable () -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var menuOpen by remember { mutableStateOf(false) }
    val optionsLabel = stringResource(R.string.pdf_options, title)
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
                    Box(contentAlignment = Alignment.Center) { Icon(painterResource(icon), null, Modifier.size(22.dp)) }
                }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                trailing()
            }
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            offset = DpOffset(56.dp, 0.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            menu { menuOpen = false }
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
private fun RenameDialog(key: String, title: Int, initial: String, suffix: String?, onRename: (String) -> Unit, onDismiss: () -> Unit) {
    // Opens with the whole name selected and the keyboard up, so typing replaces it.
    var field by rememberSaveable(key, stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, selection = TextRange(0, initial.length)))
    }
    val name = field.text
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(title)) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                modifier = Modifier.focusRequester(focus),
                singleLine = true,
                suffix = suffix?.let { { Text(it) } },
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
