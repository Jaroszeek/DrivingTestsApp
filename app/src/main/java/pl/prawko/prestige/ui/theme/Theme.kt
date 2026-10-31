package pl.prawko.prestige.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

// Bez dynamicznych kolorów i bez jasnego motywu: zawsze stała paleta marki.
private val Colors = darkColorScheme(
    primary = Gold,
    onPrimary = Background,
    primaryContainer = SurfaceHigh,
    onPrimaryContainer = GoldLight,
    secondary = GoldLight,
    onSecondary = Background,
    background = Background,
    onBackground = TextPrimary,
    surface = Surface,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceHigh,
    onSurfaceVariant = TextSecondary,
    surfaceContainer = Surface,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHigh,
    outline = Gold.copy(alpha = 0.25f),
    outlineVariant = Gold.copy(alpha = 0.15f),
    error = Wrong,
    onError = TextPrimary,
)

@Composable
fun PrestigeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = Colors,
        typography = PrestigeTypography,
        shapes = PrestigeShapes,
        content = content,
    )
}
