package com.damvyn.scribe.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ScribeColors = darkColorScheme(
    primary = Accent,
    onPrimary = OnAccent,
    primaryContainer = AccentSoft,
    onPrimaryContainer = OnAccentSoft,
    secondary = Accent,
    onSecondary = OnAccent,
    // Tonal buttons (e.g. Open on the Done screen): dark surface with light text.
    secondaryContainer = Surface2,
    onSecondaryContainer = TextPrimary,
    tertiary = Accent,
    onTertiary = OnAccent,
    tertiaryContainer = AccentSoft,
    onTertiaryContainer = OnAccentSoft,
    background = Background,
    onBackground = TextPrimary,
    surface = Background,
    onSurface = TextPrimary,
    surfaceVariant = Surface2,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLow = Surface1,
    surfaceContainer = Surface1,
    surfaceContainerHigh = Surface2,
    surfaceContainerHighest = Surface2,
    outline = TextSecondary,
    outlineVariant = Surface2,
    error = Danger,
    // Snackbars use the "inverse" colors: keep them dark with a teal action.
    inverseSurface = Surface2,
    inverseOnSurface = TextPrimary,
    inversePrimary = Accent,
)

private val ScribeShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

/** The app is dark-only by design, so there is no light scheme or dynamic color. */
@Composable
fun ScribeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = ScribeColors,
        shapes = ScribeShapes,
        content = content,
    )
}
