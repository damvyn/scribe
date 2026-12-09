package com.damvyn.scribe.ui.save

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.R
import com.damvyn.scribe.pages.Page
import com.damvyn.scribe.pdf.Adjust
import com.damvyn.scribe.pdf.ColorMode
import com.damvyn.scribe.pdf.PdfOptions
import kotlin.math.roundToInt

/**
 * The Adjust tab: Enhance (Original colour), strength, brightness, contrast and sharpness, for
 * the active page only or for all pages. It scrolls inside a fixed height, so the preview above
 * stays large. Changes apply when the finger lifts, like the darkness slider.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AdjustPanel(
    options: PdfOptions,
    page: Page?,
    pageCount: Int,
    onAdjustPage: (Adjust) -> Unit,
    onAdjustAll: (Adjust) -> Unit,
) {
    // A page with its own adjustments opens on "This page"; any other on "All pages".
    var allPages by rememberSaveable(page?.id) { mutableStateOf(page?.adjust == null) }
    val current = if (allPages || page == null) options.adjust else page.adjust ?: options.adjust
    fun change(a: Adjust) = if (allPages || page == null) onAdjustAll(a) else onAdjustPage(a)

    Column(
        Modifier.fillMaxWidth().heightIn(max = 230.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (pageCount > 1) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                SegmentedButton(
                    selected = !allPages,
                    onClick = { allPages = false },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                    colors = segmentColors(),
                    icon = {},
                ) { Text(stringResource(R.string.apply_this_page), maxLines = 1) }
                SegmentedButton(
                    selected = allPages,
                    onClick = { allPages = true },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                    colors = segmentColors(),
                    icon = {},
                ) { Text(stringResource(R.string.apply_all_pages), maxLines = 1) }
            }
        }
        if (options.color == ColorMode.BlackWhite) {
            Text(
                stringResource(R.string.adjust_bw_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            return@Column
        }
        if (options.color == ColorMode.Original) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.enhance), style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(R.string.enhance_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = current.enhance, onCheckedChange = { change(current.copy(enhance = it)) })
            }
            if (current.enhance) {
                AdjustSlider(R.string.strength, current.strength, signed = false) { change(current.copy(strength = it)) }
            }
        }
        AdjustSlider(R.string.brightness, current.brightness, signed = true) { change(current.copy(brightness = it)) }
        AdjustSlider(R.string.contrast, current.contrast, signed = true) { change(current.copy(contrast = it)) }
        AdjustSlider(R.string.sharpness, current.sharpness, signed = false) { change(current.copy(sharpness = it)) }
        TextButton(onClick = { change(Adjust()) }, enabled = current != Adjust(), modifier = Modifier.align(Alignment.End)) {
            Text(stringResource(R.string.reset_adjustments))
        }
    }
}

/**
 * Label, slider and value on one row. [signed] sliders go from -1 to 1 (0 = unchanged), the others
 * from 0 to 1. Shown in percent; applied when the finger lifts.
 */
@Composable
private fun AdjustSlider(label: Int, value: Float, signed: Boolean, onChange: (Float) -> Unit) {
    var level by remember(value) { mutableFloatStateOf(value) }
    val name = stringResource(label)
    val percent = (level * 100).roundToInt()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, modifier = Modifier.width(96.dp))
        Slider(
            value = level,
            onValueChange = { level = it },
            onValueChangeFinished = { onChange(level) },
            valueRange = if (signed) -1f..1f else 0f..1f,
            modifier = Modifier.weight(1f).semantics { contentDescription = name },
        )
        Text(
            if (signed && percent != 0) stringResource(R.string.adjust_value, percent) else percent.toString(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(40.dp).padding(start = 8.dp),
        )
    }
}

/** The chosen segment in the app's teal "selected" colours, like the selected chips. */
@Composable
private fun segmentColors() = SegmentedButtonDefaults.colors(
    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
)