package pl.prawko.prestige.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color

/**
 * Kolory aplikacji w stylu „liquid glass” z GymTrackera (paleta Volt, motyw ciemny).
 * Kolory bierzemy tylko stąd; w ekranach nie ma `Color(0x…)`.
 */
object Palette {
    val Background = Color(0xFF0A0B0E)
    val Surface = Color(0xFF14161B)
    val SurfaceRaised = Color(0xFF1D2027)

    /** Cienka linia oddzielająca i obrys elementów. */
    val Hairline = Color.White.copy(alpha = 0.10f)

    /** Krawędź karty: jaśniejsza u góry, jakby światło padało z góry. */
    val SpecularTop = Color.White.copy(alpha = 0.26f)
    val SpecularBottom = Color.White.copy(alpha = 0.04f)

    /** Delikatny połysk w górnej części karty. */
    val Sheen = Color.White.copy(alpha = 0.07f)
    val Shadow = Color.Black.copy(alpha = 0.45f)
    val Scrim = Color.Black.copy(alpha = 0.55f)

    val TextPrimary = Color(0xFFF2F4F7)
    val TextSecondary = Color(0xFFA8AEBA)
    val TextTertiary = Color(0xFF858C99)

    /** Limonkowy akcent: przyciski, wybór, pasek czasu, duże liczby. */
    val Accent = Color(0xFFC6F135)

    /** Tekst na akcencie: akcent jest jasny, więc tekst prawie czarny. */
    val OnAccent = Color(0xFF0A0B0E)

    val Success = Color(0xFF4ADE80)
    val Danger = Color(0xFFFF7A7A)

    /** Plamy zorzy w tle i ich przezroczystość. */
    val Aurora = listOf(Color(0xFFC6F135), Color(0xFF3DDC97), Color(0xFF7BD3F7))
    const val AURORA_ALPHA = 0.20f
}

// Tylko ciemny motyw i stała paleta, bez dynamicznych kolorów.
private val Colors = darkColorScheme(
    primary = Palette.Accent,
    onPrimary = Palette.OnAccent,
    background = Palette.Background,
    onBackground = Palette.TextPrimary,
    surface = Palette.Surface,
    onSurface = Palette.TextPrimary,
    surfaceVariant = Palette.SurfaceRaised,
    onSurfaceVariant = Palette.TextSecondary,
    surfaceContainer = Palette.Surface,
    surfaceContainerHigh = Palette.SurfaceRaised,
    surfaceContainerHighest = Palette.SurfaceRaised,
    outline = Palette.Hairline,
    outlineVariant = Palette.Hairline,
    error = Palette.Danger,
)

@Composable
fun PrestigeTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Colors, typography = MaterialTypography) {
        CompositionLocalProvider(
            // Karty nie są Surface z Material 3, więc kolor tekstu ustawiamy globalnie.
            LocalContentColor provides Palette.TextPrimary,
            LocalTextStyle provides AppType.body,
            content = content,
        )
    }
}
