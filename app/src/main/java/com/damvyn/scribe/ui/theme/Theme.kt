package com.damvyn.scribe.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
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

private val ScribeLightColors = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = OnAccentSoft,
    onPrimaryContainer = AccentSoft,
    secondary = LightAccent,
    onSecondary = Color.White,
    secondaryContainer = LightSurface2,
    onSecondaryContainer = LightText,
    tertiary = LightAccent,
    onTertiary = Color.White,
    tertiaryContainer = OnAccentSoft,
    onTertiaryContainer = AccentSoft,
    background = LightBackground,
    onBackground = LightText,
    surface = LightBackground,
    onSurface = LightText,
    surfaceVariant = LightSurface2,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainerLow = LightSurface1,
    surfaceContainer = LightSurface1,
    surfaceContainerHigh = LightSurface2,
    surfaceContainerHighest = LightSurface2,
    outline = LightTextSecondary,
    outlineVariant = LightSurface2,
    error = LightDanger,
    inverseSurface = Surface2,
    inverseOnSurface = TextPrimary,
    inversePrimary = Accent,
)

/** True inside the light theme (for the few places that draw differently on a light background). */
@Composable
fun isLightTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() > 0.5f

/** Dark by default ("Camera first"); light when chosen in Settings. No dynamic color. */
@Composable
fun ScribeTheme(dark: Boolean = true, content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) ScribeColors else ScribeLightColors,
        shapes = ScribeShapes,
        content = content,
    )
}
