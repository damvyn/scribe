package com.damvyn.scribe.ui.save

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
    pageCount: Int,
    firstPage: String?,
    export: ExportState,
    onSave: (PdfOptions, fileName: String, target: android.net.Uri?) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val defaultName = remember { defaultPdfFileName(LocalDate.now()) }
    var name by rememberSaveable { mutableStateOf(defaultName.removeSuffix(".pdf")) }
    var pageSize by rememberSaveable { mutableStateOf(PageSize.A4) }
    var color by rememberSaveable { mutableStateOf(ColorMode.Original) }
    var quality by rememberSaveable { mutableStateOf(Quality.Balanced) }
    var margins by rememberSaveable { mutableStateOf(true) }
    val options = PdfOptions(pageSize, color, quality, margins)
    val fileName = sanitizePdfFileName(name, defaultName)
    val working = export as? ExportState.Working

    val chooseLocation = rememberLauncherForActivityResult(CreateDocument("application/pdf")) { uri ->
        if (uri != null) onSave(options, fileName, uri)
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
                    onClick = { onSave(options, fileName, null) },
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
                Preview(firstPage, options)
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.file_name)) },
                    suffix = { Text(".pdf") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                Section(stringResource(R.string.page_size)) {
                    Choice(pageSize == PageSize.A4, R.string.size_a4) { pageSize = PageSize.A4 }
                    Choice(pageSize == PageSize.Letter, R.string.size_letter) { pageSize = PageSize.Letter }
                    Choice(pageSize == PageSize.FitToImage, R.string.size_fit) { pageSize = PageSize.FitToImage }
                }
                Section(stringResource(R.string.color)) {
                    Choice(color == ColorMode.Original, R.string.color_original) { color = ColorMode.Original }
                    Choice(color == ColorMode.BlackWhite, R.string.color_bw) { color = ColorMode.BlackWhite }
                }
                Column {
                    Section(stringResource(R.string.quality)) {
                        Choice(quality == Quality.Small, R.string.quality_small) { quality = Quality.Small }
                        Choice(quality == Quality.Balanced, R.string.quality_balanced) { quality = Quality.Balanced }
                        Choice(quality == Quality.Best, R.string.quality_best) { quality = Quality.Best }
                    }
                    Text(
                        pluralStringResource(R.plurals.pages_count, pageCount, pageCount) + " · " +
                            stringResource(R.string.about_size, Formatter.formatShortFileSize(context, estimateBytes(pageCount, options))),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    Modifier.fillMaxWidth().clickable { margins = !margins },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.margins), Modifier.weight(1f))
                    Switch(checked = margins, onCheckedChange = { margins = it })
                }
                Column {
                    Label(stringResource(R.string.save_to))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_folder), null, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.downloads_folder), Modifier.weight(1f))
                        TextButton(onClick = { chooseLocation.launch(fileName) }, enabled = working == null) {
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
 * Page 1 as it will print: a white sheet in the chosen page size, with the image placed by the
 * same [placeImage] math the PDF uses (margins, landscape turn, Fit to image), in the chosen color.
 */
@Composable
private fun Preview(firstPage: String?, options: PdfOptions) {
    val context = LocalContext.current
    val exporter = remember { PdfExporter(context) }
    val color = options.color
    val image by produceState<ImageBitmap?>(null, firstPage, color) {
        value = null
        value = firstPage?.let { exporter.preview(it, color)?.asImageBitmap() }
    }
    Box(
        Modifier.fillMaxWidth().height(220.dp).clip(MaterialTheme.shapes.medium)
            .background(MaterialTheme.colorScheme.surfaceContainer),
        contentAlignment = Alignment.Center,
    ) {
        val img = image
        if (img == null) {
            CircularProgressIndicator(Modifier.size(28.dp))
        } else {
            val place = placeImage(options.pageSize, img.width, img.height, options.margins)
            val description = stringResource(R.string.preview)
            Canvas(
                Modifier
                    .padding(14.dp)
                    .aspectRatio(place.pageW / place.pageH, matchHeightConstraintsFirst = place.pageH >= place.pageW)
                    .semantics { contentDescription = description },
            ) {
                val scale = size.width / place.pageW
                drawRect(Color.White)
                drawImage(
                    img,
                    dstOffset = IntOffset((place.x * scale).roundToInt(), ((place.pageH - place.y - place.h) * scale).roundToInt()),
                    dstSize = IntSize((place.w * scale).roundToInt().coerceAtLeast(1), (place.h * scale).roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Medium,
                )
            }
        }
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
