package com.damvyn.scribe.ui.save

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonColors
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.damvyn.scribe.ui.theme.isLightTheme

/**
 * Design "B" (chosen 2026-12-10): one choice out of a few is a full-width row of rectangular
 * segments (8 dp corners); an on/off setting is a [SwitchRow]. Only the main buttons are pill-shaped.
 */
internal val SegmentShape = RoundedCornerShape(8.dp)

/** One of [labels] is chosen ([selected] is its index). The segments share the width equally. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Segmented(labels: List<Int>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        labels.forEachIndexed { index, label ->
            SegmentedButton(
                selected = index == selected,
                onClick = { onSelect(index) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size, SegmentShape),
                colors = segmentColors(),
                // No check mark: the fill shows the choice and leaves room for the label.
                icon = {},
                contentPadding = PaddingValues(horizontal = 6.dp),
            ) { Text(stringResource(label), maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/**
 * The chosen segment in the app's "selected" colours: solid teal with white text in the light
 * theme (it stands out by brightness, not only hue), dark teal in the dark theme.
 */
@Composable
internal fun segmentColors(): SegmentedButtonColors {
    val colors = MaterialTheme.colorScheme
    val light = isLightTheme()
    return SegmentedButtonDefaults.colors(
        activeContainerColor = if (light) colors.primary else colors.primaryContainer,
        activeContentColor = if (light) colors.onPrimary else colors.onPrimaryContainer,
        activeBorderColor = colors.outline,
        inactiveBorderColor = colors.outline,
    )
}

/** An on/off setting: label (and an optional hint under it) on the left, a switch on the right; the whole row toggles. */
@Composable
internal fun SwitchRow(label: Int, checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, hint: Int? = null) {
    Row(
        modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
            if (hint != null) {
                Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // The row handles the tap, so the switch itself only shows the state.
        Switch(checked = checked, onCheckedChange = null)
    }
}
