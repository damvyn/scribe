package com.damvyn.scribe.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.damvyn.scribe.R

/**
 * Shared files that weren't images: a dark card with rounded corners in the middle of the screen,
 * over the editor or Home. Dark in both themes, so it stands out over photos. A tap closes it.
 */
@Composable
fun ShareNoticeCard(notice: ShareNotice, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose) {
        // A tap anywhere closes it, the card included.
        Box(
            Modifier
                .fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = CardColor,
                contentColor = TextColor,
                shadowElevation = 8.dp,
                modifier = Modifier
                    .widthIn(max = 340.dp)
                    .padding(horizontal = 24.dp)
                    .clickable(onClickLabel = stringResource(R.string.close), role = Role.Button, onClick = onClose),
            ) {
                Column(
                    Modifier.padding(horizontal = 24.dp, vertical = 22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(painterResource(R.drawable.ic_broken_image), null, Modifier.size(32.dp), tint = AccentColor)
                    val text = if (notice.added == 0) {
                        pluralStringResource(R.plurals.share_none, notice.skipped, notice.skipped)
                    } else {
                        pluralStringResource(R.plurals.share_skipped, notice.skipped, notice.skipped)
                    }
                    Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
                    Text(
                        stringResource(R.string.tap_to_close),
                        style = MaterialTheme.typography.bodySmall,
                        color = HintColor,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

private val CardColor = Color(0xFF2A2A2A)
private val TextColor = Color(0xFFF5F5F5)
private val HintColor = Color(0xFFA1A1AA)
private val AccentColor = Color(0xFF2DD4BF)
