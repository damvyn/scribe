package com.damvyn.scribe.ui.save

import android.net.Uri
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.damvyn.scribe.ui.theme.isLightTheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.Page
import com.damvyn.scribe.pdf.Adjust
import com.damvyn.scribe.pdf.ColorMode
import com.damvyn.scribe.pdf.PageSize
import com.damvyn.scribe.pdf.PdfExporter
import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.pdf.Quality
import com.damvyn.scribe.pdf.defaultPdfFileName
import com.damvyn.scribe.pdf.estimateBytes
import com.damvyn.scribe.pdf.placeImage
import com.damvyn.scribe.pdf.sanitizePdfFileName
import com.damvyn.scribe.ui.ExportState
import java.time.LocalDate
import kotlin.math.roundToInt

private enum class SaveTab(val label: Int) {
    Page(R.string.tab_page), Setup(R.string.tab_page_setup), Adjust(R.string.tab_adjust), File(R.string.tab_save),
}

/**
 * Save PDF: a large, zoomable preview of every page as it will print, settings in tabs below it
 * (every change shows in the preview), and Save PDF always visible.
 */
@Composable
fun SaveScreen(
    pages: List<Page>,
    options: PdfOptions,
    onOptionsChange: (PdfOptions) -> Unit,
    fileName: String?,
    onFileNameChange: (String) -> Unit,
    export: ExportState,
    onSave: (PdfOptions, fileName: String, target: Uri?) -> Unit,
    onOpenPage: (Long) -> Unit,
    onRotatePage: (Long) -> Unit,
    onAdjustPage: (Long, Adjust) -> Unit,
    onAdjustAll: (Adjust) -> Unit,
    processing: Set<Long>,
    onMovePage: (from: Int, to: Int) -> Unit,
    onRemovePage: (Long) -> Unit,
    onRetakePage: (Long, fromGallery: Boolean) -> Unit,
    onCamera: () -> Unit,
    onGallery: () -> Unit,
    previewPage: Int = 0,
    onPreviewPageChange: (Int) -> Unit = {},
    /** Pages whose text is still being recognised (searchable PDF). */
    textPending: Int = 0,
    /** The folder's name: the PDF's file name until the user types one. */
    draftName: String = "",
) {
    val defaultName = sanitizePdfFileName(draftName, defaultPdfFileName(LocalDate.now()))
    val name = fileName ?: defaultName.removeSuffix(".pdf")
    val pdfName = sanitizePdfFileName(name, defaultName)
    val working = export as? ExportState.Working
    var tab by rememberSaveable { mutableStateOf(SaveTab.Page) }
    fun set(change: PdfOptions.() -> PdfOptions) = onOptionsChange(options.change())

    val chooseLocation = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { uri ->
        if (uri != null) onSave(options, pdfName, uri)
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = previewPage.coerceIn(0, maxOf(0, pages.size - 1)))
    val stripState = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    // The active page: the one the user tapped (page 1 at first), kept by id so it stays active when
    // pages move. The counter, the outline and the page buttons all follow it; scrolling doesn't.
    var activeId by rememberSaveable { mutableLongStateOf(pages.getOrNull(previewPage)?.id ?: -1L) }
    val currentPage = pages.indexOfFirst { it.id == activeId }.coerceAtLeast(0)
    LaunchedEffect(pages, activeId) {
        if (pages.none { it.id == activeId }) pages.firstOrNull()?.let { activeId = it.id }
    }
    LaunchedEffect(currentPage) { onPreviewPageChange(currentPage) }
    // Keep the active page's thumbnail in view (after a tap in the preview, a move, a delete).
    LaunchedEffect(currentPage, pages.size, tab) {
        if (tab != SaveTab.Page || pages.isEmpty()) return@LaunchedEffect
        val item = currentPage + STRIP_ADD_TILES
        val info = stripState.layoutInfo
        val shown = info.visibleItemsInfo.any {
            it.index == item && it.offset.y >= 0 && it.offset.y + it.size.height <= info.viewportEndOffset
        }
        if (!shown) stripState.animateScrollToItem(item)
    }
    // select and remove are passed on as `::select` / `::remove`, which the Compose compiler
    // remembers from the first composition: they must read the pages and callbacks through State,
    // or they keep acting on the first list (a second delete did nothing).
    val latestPages by rememberUpdatedState(pages)
    val removePage by rememberUpdatedState(onRemovePage)
    // The page waiting for "Delete page N?" to be confirmed, by id.
    var confirmDeleteId by rememberSaveable { mutableStateOf<Long?>(null) }
    fun select(index: Int) {
        latestPages.getOrNull(index)?.let { activeId = it.id }
        scope.launch { listState.animateScrollToItem(index) }
    }
    /** The delete button: asks first. */
    fun remove(index: Int) {
        confirmDeleteId = latestPages.getOrNull(index)?.id
    }
    fun deleteConfirmed(id: Long) {
        val pages = latestPages
        val index = pages.indexOfFirst { it.id == id }
        if (index < 0) return
        // The next page (or the one before, for the last) becomes active.
        (pages.getOrNull(index + 1) ?: pages.getOrNull(index - 1))?.let { activeId = it.id }
        removePage(id)
    }

    val confirmIndex = confirmDeleteId?.let { id -> pages.indexOfFirst { it.id == id } } ?: -1
    confirmDeleteId?.takeIf { confirmIndex >= 0 }?.let { id ->
        val index = confirmIndex
        AlertDialog(
            onDismissRequest = { confirmDeleteId = null },
            title = { Text(stringResource(R.string.delete_page_title, index + 1)) },
            confirmButton = {
                TextButton(onClick = { confirmDeleteId = null; deleteConfirmed(id) }) {
                    Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteId = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (pages.isEmpty()) {
                    Text(
                        stringResource(R.string.need_one_page),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                } else {
                    DocumentPreview(
                        pages, options, listState,
                        onOpenPage = onOpenPage,
                        onRotatePage = onRotatePage,
                        onRetakePage = onRetakePage,
                        onRemovePage = ::remove,
                        currentPage = currentPage,
                        onTapPage = { index -> pages.getOrNull(index)?.let { activeId = it.id } },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                // Save, in the top right corner over the preview (the page counter is top left).
                Button(
                    onClick = { onSave(options, pdfName, null) },
                    enabled = working == null && pages.isNotEmpty(),
                    shape = CircleShape,
                    // A dark edge keeps the button apart from the white page under it, in both themes.
                    border = BorderStroke(2.dp, OverlayColor),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp),
                    modifier = Modifier.align(Alignment.TopEnd).padding(10.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.save), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                }
            }
            // Four tabs of equal width: they fit a 360 dp screen and never move.
            SecondaryTabRow(
                selectedTabIndex = tab.ordinal,
                containerColor = MaterialTheme.colorScheme.background,
                modifier = Modifier.padding(top = 6.dp),
            ) {
                SaveTab.entries.forEach { t ->
                    Tab(
                        selected = tab == t,
                        onClick = { tab = t },
                        selectedContentColor = MaterialTheme.colorScheme.primary,
                        unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ) {
                        Text(
                            stringResource(t.label),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 2.dp, vertical = 14.dp),
                        )
                    }
                }
            }
            // Every tab gets the same fixed height, so switching tabs or options never resizes the
            // preview or the tabs; a tab with more than fits scrolls inside it.
            // No bottom padding: the last visible row is cut by the edge, a hint that the tab scrolls.
            Box(Modifier.fillMaxWidth().height(TAB_PANEL_HEIGHT).padding(start = 16.dp, end = 16.dp, top = 10.dp)) {
                when (tab) {
                    // Every page as a thumbnail, after the Camera and Gallery tiles that add pages.
                    SaveTab.Page -> PageStrip(
                        pages = pages,
                        current = currentPage,
                        processing = processing,
                        state = stripState,
                        onSelect = ::select,
                        onMove = onMovePage,
                        onCamera = onCamera,
                        onGallery = onGallery,
                    )
                    SaveTab.Setup -> TabColumn {
                        SwitchRow(R.string.margins, options.margins, { m -> set { copy(margins = m) } })
                        PanelLabel(R.string.tab_size)
                        PageSizeChoice(options.pageSize) { s -> set { copy(pageSize = s) } }
                        PanelLabel(R.string.color)
                        ColorChoice(options.color) { m -> set { copy(color = m) } }
                        if (options.color != ColorMode.Original) {
                            DarknessSlider(options.darkness) { set { copy(darkness = it) } }
                        }
                    }
                    SaveTab.Adjust -> {
                        val page = pages.getOrNull(currentPage)
                        AdjustPanel(
                            options = options,
                            page = page,
                            pageCount = pages.size,
                            onAdjustPage = { a -> page?.let { onAdjustPage(it.id, a) } },
                            onAdjustAll = onAdjustAll,
                        )
                    }
                    SaveTab.File -> TabColumn {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = onFileNameChange,
                                label = { Text(stringResource(R.string.file_name)) },
                                suffix = { Text(".pdf") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                modifier = Modifier.weight(1f),
                            )
                            // Saves to Downloads › Scribe by default; this picks another place and saves there.
                            IconButton(onClick = { chooseLocation.launch(pdfName) }, enabled = working == null, modifier = Modifier.padding(start = 4.dp)) {
                                Icon(painterResource(R.drawable.ic_folder), stringResource(R.string.choose_location))
                            }
                        }
                        val size = Formatter.formatShortFileSize(LocalContext.current, estimateBytes(pages.map { it.adjust ?: options.adjust }, options))
                        Text(
                            stringResource(R.string.approximate_size, size),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 4.dp),
                        )
                        SwitchRow(R.string.searchable_text, options.searchable, { on -> set { copy(searchable = on) } }, hint = R.string.searchable_text_hint)
                        if (options.searchable && textPending > 0) {
                            Text(
                                pluralStringResource(R.plurals.text_pending, textPending, textPending),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                        PanelLabel(R.string.quality)
                        QualityChoice(options.quality) { q -> set { copy(quality = q) } }
                    }
                }
            }
        }
        if (working != null) Progress(working)
    }
}

/**
 * The pages as a document, one under the other, each exactly as it will print. Pinch zooms the
 * whole document around the fingers; while zoomed, scroll down as usual for the next pages and
 * drag sideways to move across. Double-tap zooms in on a spot, or back out. Each page has a small
 * header with its number, Rotate and Edit edges.
 */
@Composable
private fun DocumentPreview(
    pages: List<Page>,
    options: PdfOptions,
    listState: LazyListState,
    onOpenPage: (Long) -> Unit,
    onRotatePage: (Long) -> Unit,
    onRetakePage: (Long, fromGallery: Boolean) -> Unit,
    onRemovePage: (Int) -> Unit,
    currentPage: Int,
    onTapPage: (Int) -> Unit,
    modifier: Modifier,
) {
    var zoom by remember { mutableStateOf(Zoom()) }
    var pinching by remember { mutableStateOf(false) }
    val cache = remember { PreviewCache() }
    val density = LocalDensity.current
    // Edge to edge: every pixel of width goes to the page.
    BoxWithConstraints(modifier.background(MaterialTheme.colorScheme.surfaceContainer)) {
        val w = constraints.maxWidth.toFloat()
        val current by rememberUpdatedState(zoom)

        /**
         * Applies a new zoom keeping the spot at [y] (moved down by [panY]) in place. Pages and the
         * gaps between them scale together, so the whole document scales evenly: it is enough to re-anchor the first page shown.
         */
        fun zoomTo(next: Zoom, y: Float, panY: Float = 0f) {
            val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
            val factor = next.scale / current.scale
            zoom = next
            if (first != null) {
                listState.requestScrollToItem(first.index, scrollOffsetAfterZoom(factor, y, first.offset.toFloat(), panY))
            }
        }

        LazyColumn(
            state = listState,
            userScrollEnabled = !pinching,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { p ->
                            listState.layoutInfo.visibleItemsInfo
                                .firstOrNull { p.y.toInt() in it.offset until it.offset + it.size }
                                ?.let { onTapPage(it.index) }
                        },
                        onDoubleTap = { p -> zoomTo(current.toggle(p.x, w), p.y) },
                    )
                }
                .pointerInput(Unit) {
                    // Seen before the list scrolls: two fingers zoom (and the list must not scroll);
                    // one finger while zoomed also moves sideways, and the list scrolls up and down.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val fingers = event.changes.count { it.pressed }
                            if (fingers >= 2) {
                                pinching = true
                                val c = event.calculateCentroid(useCurrent = true)
                                if (c != Offset.Unspecified) {
                                    val pan = event.calculatePan()
                                    zoomTo(current.pinch(event.calculateZoom(), c.x, pan.x, w), c.y, pan.y)
                                }
                                event.changes.forEach { it.consume() }
                            } else if (current.zoomed) {
                                zoom = current.pan(event.calculatePan().x, w)
                            }
                        } while (event.changes.any { it.pressed })
                        pinching = false
                    }
                },
        ) {
            // Pages one under the other with a small gap, like a document. The gap is part of the
            // page item and grows with the zoom, so everything scales evenly (see zoomTo).
            itemsIndexed(pages, key = { _, page -> page.id }) { index, page ->
                val gap = if (index < pages.lastIndex) PAGE_GAP * zoom.scale else 0.dp
                Box(Modifier.fillMaxWidth().padding(bottom = gap), contentAlignment = Alignment.TopCenter) {
                    PageSheet(
                        page, index, pages.size, options, cache,
                        // Outline the active page (only useful with several pages).
                        active = pages.size > 1 && index == currentPage,
                        Modifier
                            .requiredWidth(with(density) { (w * zoom.scale).toDp() })
                            .offset { IntOffset(zoom.x.roundToInt(), 0) },
                    )
                }
            }
        }
        // Fixed controls over the preview. They act on the active (tapped) page.
        val page = pages.getOrNull(currentPage)
        if (page != null) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = OverlayColor,
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            ) {
                Text(
                    stringResource(R.string.page_counter, currentPage + 1, pages.size),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                )
            }
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OverlayButton(R.drawable.ic_rotate, R.string.rotate) { onRotatePage(page.id) }
                OverlayButton(R.drawable.ic_crop, R.string.edit_edges) { onOpenPage(page.id) }
                // Retake: a new photo from the camera or the gallery takes this page's place.
                Box {
                    var menu by remember { mutableStateOf(false) }
                    OverlayButton(R.drawable.ic_camera, R.string.retake) { menu = true }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.retake_camera)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_camera), null) },
                            onClick = { menu = false; onRetakePage(page.id, false) },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.retake_gallery)) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_gallery), null) },
                            onClick = { menu = false; onRetakePage(page.id, true) },
                        )
                    }
                }
                OverlayButton(R.drawable.ic_delete, R.string.delete_page) { onRemovePage(currentPage) }
            }
        }
    }
}

private val PAGE_GAP = 6.dp

/** Vivid blue: the teal accent was too pale to see against white paper. */
internal val ActiveOutline = Color(0xFF2979FF)

/** Dark and slightly see-through, so it reads on white paper without hiding it. */
private val OverlayColor = Color(0xCC1E1E1E)

@Composable
private fun OverlayButton(icon: Int, label: Int, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = CircleShape, color = OverlayColor, contentColor = Color.White, modifier = Modifier.size(44.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(painterResource(icon), stringResource(label), Modifier.size(22.dp)) }
    }
}

/**
 * The last few rendered pages, so scrolling back up doesn't render them again. Few, because each
 * is a full-resolution picture (up to about 20 MB).
 */
private class PreviewCache {
    private val map = object : LinkedHashMap<String, ImageBitmap>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 4
    }
    fun key(page: Page, o: PdfOptions): String {
        val a = page.adjust ?: o.adjust
        return "${page.uri}|${page.rotation}|${o.color}|$a|${o.darkness}|${o.dpi(a)}|${o.pageSize}"
    }
    operator fun get(key: String): ImageBitmap? = map[key]
    operator fun set(key: String, image: ImageBitmap) { map[key] = image }
}

/** One page: a white sheet in the chosen page size, the image placed by the PDF's own math. */
@Composable
private fun PageSheet(page: Page, index: Int, count: Int, options: PdfOptions, cache: PreviewCache, active: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val exporter = remember { PdfExporter(context) }
    val key = cache.key(page, options)
    // Keep showing the last picture while a new one is made, so changing a setting doesn't flash.
    var image by remember(page.id) { mutableStateOf(cache[key]) }
    var loading by remember(page.id) { mutableStateOf(image == null) }
    LaunchedEffect(key) {
        cache[key]?.let { image = it; loading = false; return@LaunchedEffect }
        loading = true
        exporter.preview(page, options)?.asImageBitmap()?.let { image = it; cache[key] = it }
        loading = false
    }
    val img = image
    // Until the first picture is ready, hold an A4-shaped space so the list doesn't jump.
    val place = if (img != null) placeImage(options.pageSize, img.width, img.height, options.margins) else null
    val ratio = place?.let { it.pageW / it.pageH } ?: (PageSize.A4.widthPt / PageSize.A4.heightPt)
    val description = stringResource(R.string.page_of, index + 1, count)
    Box(modifier.aspectRatio(ratio), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().semantics { contentDescription = description }) {
            drawRect(Color.White)
            if (img != null && place != null) {
                val scale = size.width / place.pageW
                drawImage(
                    img,
                    dstOffset = IntOffset((place.x * scale).roundToInt(), ((place.pageH - place.y - place.h) * scale).roundToInt()),
                    dstSize = IntSize((place.w * scale).roundToInt().coerceAtLeast(1), (place.h * scale).roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.High,
                )
            }
        }
        if (active) {
            Box(Modifier.fillMaxSize().border(5.dp, ActiveOutline))
        } else if (isLightTheme()) {
            // White pages on a near-white background need a thin edge to stay apart.
            Box(Modifier.fillMaxSize().border(1.dp, MaterialTheme.colorScheme.outlineVariant))
        }
        if (loading) CircularProgressIndicator(Modifier.size(28.dp))
    }
}

/**
 * Fixed height of the area under the tabs, the same for every tab. Small on purpose: in Adjust the
 * Brightness row is cut in half by the bottom edge, a hint to scroll up for more.
 */
private val TAB_PANEL_HEIGHT = 198.dp

/** A tab's settings, one under the other; scrolls if they don't fit [TAB_PANEL_HEIGHT]. */
@Composable
private fun TabColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
}

/** A small heading for a group of settings inside a tab. */
@Composable
private fun PanelLabel(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 2.dp),
    )
}

/** Lighter ↔ darker for Grayscale and B&W; applied when the finger lifts. */
@Composable
internal fun DarknessSlider(darkness: Float, onChange: (Float) -> Unit) {
    var level by remember(darkness) { mutableFloatStateOf(darkness) }
    val label = stringResource(R.string.darkness)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.lighter), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = level,
            onValueChange = { level = it },
            onValueChangeFinished = { onChange(level) },
            valueRange = -1f..1f,
            steps = 7,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp).semantics { contentDescription = label },
        )
        Text(stringResource(R.string.darker), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The page size choice, shared by the editor and Settings. */
@Composable
internal fun PageSizeChoice(size: PageSize, onChange: (PageSize) -> Unit) {
    val sizes = listOf(PageSize.A4, PageSize.Letter, PageSize.FitToImage)
    Segmented(listOf(R.string.size_a4, R.string.size_letter, R.string.size_fit), sizes.indexOf(size)) { onChange(sizes[it]) }
}

@Composable
internal fun ColorChoice(color: ColorMode, onChange: (ColorMode) -> Unit) {
    val modes = listOf(ColorMode.Original, ColorMode.Grayscale, ColorMode.BlackWhite)
    Segmented(listOf(R.string.color_original, R.string.color_gray, R.string.color_bw), modes.indexOf(color)) { onChange(modes[it]) }
}

@Composable
internal fun QualityChoice(quality: Quality, onChange: (Quality) -> Unit) {
    val levels = listOf(Quality.Small, Quality.Balanced, Quality.Best)
    Segmented(listOf(R.string.quality_small, R.string.quality_balanced, R.string.quality_best), levels.indexOf(quality)) { onChange(levels[it]) }
}
@Composable
private fun Progress(working: ExportState.Working) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).clickable(enabled = true, onClick = {}),
        contentAlignment = Alignment.Center,
    ) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp).width(240.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    stringResource(R.string.creating_pdf, minOf(working.done + 1, working.total), working.total),
                    style = MaterialTheme.typography.bodyLarge,
                )
                Spacer(Modifier.height(16.dp))
                LinearProgressIndicator(
                    progress = { working.done / working.total.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}
