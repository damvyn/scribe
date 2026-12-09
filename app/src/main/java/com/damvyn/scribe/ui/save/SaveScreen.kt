package com.damvyn.scribe.ui.save

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import com.damvyn.scribe.pages.Page
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.damvyn.scribe.pdf.placeImage
import kotlin.math.roundToInt
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import com.damvyn.scribe.pdf.ColorMode
import com.damvyn.scribe.pdf.PageSize
import com.damvyn.scribe.pdf.PdfExporter
import com.damvyn.scribe.pdf.PdfOptions
import com.damvyn.scribe.pdf.Quality
import com.damvyn.scribe.pdf.defaultPdfFileName
import com.damvyn.scribe.pdf.estimateBytes
import com.damvyn.scribe.pdf.sanitizePdfFileName
import com.damvyn.scribe.ui.ExportState
import java.time.LocalDate

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SaveScreen(
    pages: List<Page>,
    options: PdfOptions,
    onOptionsChange: (PdfOptions) -> Unit,
    fileName: String?,
    onFileNameChange: (String) -> Unit,
    export: ExportState,
    onSave: (PdfOptions, fileName: String, target: android.net.Uri?) -> Unit,
    onOpenPage: (Long) -> Unit,
    onRotatePage: (Long) -> Unit,
    onBack: () -> Unit,
    previewPage: Int = 0,
    onPreviewPageChange: (Int) -> Unit = {},
) {
    val context = LocalContext.current
    val defaultName = remember { defaultPdfFileName(LocalDate.now()) }
    val name = fileName ?: defaultName.removeSuffix(".pdf")
    val pageCount = pages.size
    val pageSize = options.pageSize
    val color = options.color
    val quality = options.quality
    val margins = options.margins
    fun set(change: PdfOptions.() -> PdfOptions) = onOptionsChange(options.change())
    val pdfName = sanitizePdfFileName(name, defaultName)
    val working = export as? ExportState.Working

    val chooseLocation = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { uri ->
        if (uri != null) onSave(options, pdfName, uri)
    }

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack, enabled = working == null) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.back))
                    }
                    Text(stringResource(R.string.save_title), style = MaterialTheme.typography.titleLarge)
                }
            },
            bottomBar = {
                Button(
                    onClick = { onSave(options, pdfName, null) },
                    enabled = working == null,
                    shape = CircleShape,
                    contentPadding = PaddingValues(vertical = 16.dp),
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 20.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_check), null, Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.save_pdf), style = MaterialTheme.typography.titleSmall)
                }
            },
        ) { padding ->
            Column(
                Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                Previews(pages, options, onOpenPage, onRotatePage, previewPage, onPreviewPageChange)
                // Right under the preview, so the effect of a color or darkness change is visible.
                Column {
                    Section(stringResource(R.string.color)) {
                        Choice(color == ColorMode.Original, R.string.color_original) { set { copy(color = ColorMode.Original) } }
                        Choice(color == ColorMode.Grayscale, R.string.color_gray) { set { copy(color = ColorMode.Grayscale) } }
                        Choice(color == ColorMode.BlackWhite, R.string.color_bw) { set { copy(color = ColorMode.BlackWhite) } }
                    }
                    if (color != ColorMode.Original) {
                        DarknessSlider(options.darkness) { set { copy(darkness = it) } }
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = onFileNameChange,
                    label = { Text(stringResource(R.string.file_name)) },
                    suffix = { Text(".pdf") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                Section(stringResource(R.string.page_size)) {
                    Choice(pageSize == PageSize.A4, R.string.size_a4) { set { copy(pageSize = PageSize.A4) } }
                    Choice(pageSize == PageSize.Letter, R.string.size_letter) { set { copy(pageSize = PageSize.Letter) } }
                    Choice(pageSize == PageSize.FitToImage, R.string.size_fit) { set { copy(pageSize = PageSize.FitToImage) } }
                }
                Column {
                    Section(stringResource(R.string.quality)) {
                        Choice(quality == Quality.Small, R.string.quality_small) { set { copy(quality = Quality.Small) } }
                        Choice(quality == Quality.Balanced, R.string.quality_balanced) { set { copy(quality = Quality.Balanced) } }
                        Choice(quality == Quality.Best, R.string.quality_best) { set { copy(quality = Quality.Best) } }
                    }
                    Text(
                        pluralStringResource(R.plurals.pages_count, pageCount, pageCount) + " · " +
                            stringResource(R.string.about_size, Formatter.formatShortFileSize(context, estimateBytes(pageCount, options))),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clickable { set { copy(margins = !margins) } },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.margins), Modifier.weight(1f))
                    Switch(checked = margins, onCheckedChange = { on -> set { copy(margins = on) } })
                }
                Column {
                    Label(stringResource(R.string.save_to))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.downloads_folder), Modifier.weight(1f))
                        TextButton(onClick = { chooseLocation.launch(pdfName) }, enabled = working == null) {
                            Text(stringResource(R.string.choose_location))
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
        }
        if (working != null) Progress(working)
    }
}

/**
 * Every page as it will print, one at a time (swipe): a white sheet in the chosen page size, with
 * the image placed by the same [placeImage] math the PDF uses, in the chosen color and filter, at
 * the PDF's own resolution. Tap a page (or Edit edges) to re-crop it; Rotate turns it.
 */
@Composable
private fun Previews(
    pages: List<Page>,
    options: PdfOptions,
    onOpenPage: (Long) -> Unit,
    onRotatePage: (Long) -> Unit,
    initialPage: Int,
    onPageChange: (Int) -> Unit,
) {
    // Starts where the user was, e.g. after Edit edges, instead of back at page 1.
    val pagerState = rememberPagerState(initialPage = initialPage.coerceIn(0, maxOf(0, pages.size - 1))) { pages.size }
    LaunchedEffect(pagerState.currentPage) { onPageChange(pagerState.currentPage) }
    val current = pages.getOrNull(pagerState.currentPage)
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        HorizontalPager(
            state = pagerState,
            key = { pages[it].id },
            pageSpacing = 12.dp,
            modifier = Modifier.fillMaxWidth().height(340.dp),
        ) { index ->
            val page = pages[index]
            PagePreview(page, index, pages.size, options) { onOpenPage(page.id) }
        }
        Text(
            stringResource(R.string.page_of, pagerState.currentPage + 1, pages.size),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp, bottom = 4.dp),
        )
        if (current != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { onRotatePage(current.id) }, shape = CircleShape, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_rotate), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.rotate), maxLines = 1)
                }
                OutlinedButton(onClick = { onOpenPage(current.id) }, shape = CircleShape, modifier = Modifier.weight(1f)) {
                    Icon(painterResource(R.drawable.ic_crop), null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.edit_edges), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PagePreview(page: Page, index: Int, count: Int, options: PdfOptions, onClick: () -> Unit) {
    val context = LocalContext.current
    val exporter = remember { PdfExporter(context) }
    // Keep showing the last picture while a new one is made, so changing a setting doesn't flash.
    var image by remember(page.id) { mutableStateOf<ImageBitmap?>(null) }
    var loading by remember(page.id) { mutableStateOf(true) }
    LaunchedEffect(page.uri, page.rotation, options.color, options.darkness, options.dpi, options.pageSize) {
        loading = true
        exporter.preview(page, options)?.asImageBitmap()?.let { image = it }
        loading = false
    }
    Box(
        Modifier.fillMaxSize().clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        val img = image
        if (img != null) {
            val place = placeImage(options.pageSize, img.width, img.height, options.margins)
            val description = stringResource(R.string.page_of, index + 1, count)
            Canvas(
                Modifier
                    .padding(14.dp)
                    .aspectRatio(place.pageW / place.pageH, matchHeightConstraintsFirst = place.pageH >= place.pageW)
                    .clickable(onClick = onClick)
                    .semantics { contentDescription = description },
            ) {
                val scale = size.width / place.pageW
                drawRect(Color.White)
                drawImage(
                    img,
                    dstOffset = IntOffset((place.x * scale).roundToInt(), ((place.pageH - place.y - place.h) * scale).roundToInt()),
                    dstSize = IntSize((place.w * scale).roundToInt().coerceAtLeast(1), (place.h * scale).roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.High,
                )
            }
        }
        if (loading) CircularProgressIndicator(Modifier.size(28.dp))
    }
}

/** Lighter ↔ darker for Grayscale and Black & White; applied when the finger lifts. */
@Composable
private fun DarknessSlider(darkness: Float, onChange: (Float) -> Unit) {
    var level by remember(darkness) { mutableFloatStateOf(darkness) }
    val label = stringResource(R.string.darkness)
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column {
        Label(title)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = 6.dp),
    )
}

@Composable
private fun Choice(selected: Boolean, label: Int, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(stringResource(label)) },
        leadingIcon = if (selected) {
            { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(16.dp)) }
        } else {
            null
        },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
            selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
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
