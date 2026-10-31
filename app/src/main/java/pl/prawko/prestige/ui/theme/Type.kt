package pl.prawko.prestige.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.GoogleFont
import androidx.compose.ui.unit.sp
import pl.prawko.prestige.R
import androidx.compose.ui.text.googlefonts.Font as GoogleFontFont

private val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs,
)

/** Najpierw czcionka z Google Fonts, a gdy jej nie ma (np. brak Usług Google), plik z res/font. */
private fun family(name: String, localRes: Int, weights: List<FontWeight>) = FontFamily(
    weights.flatMap { w ->
        listOf(
            GoogleFontFont(GoogleFont(name), provider, w),
            Font(localRes, w, variationSettings = FontVariation.Settings(FontVariation.weight(w.weight))),
        )
    },
)

val Cormorant = family(
    "Cormorant Garamond",
    R.font.cormorant_garamond,
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold),
)

val Manrope = family(
    "Manrope",
    R.font.manrope,
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold),
)

// "lnum": cyfry równej wysokości. Domyślne cyfry Cormorant są nautyczne, „1” wygląda jak „I”, a „0” jak „o”.
private fun serif(size: Int, weight: FontWeight = FontWeight.SemiBold, line: Int = size + 6) =
    TextStyle(fontFamily = Cormorant, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, fontFeatureSettings = "lnum")

private fun sans(size: Int, weight: FontWeight = FontWeight.Normal, line: Int = size + 8, spacing: Double = 0.0) =
    TextStyle(fontFamily = Manrope, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp)

val PrestigeTypography = Typography(
    displayLarge = serif(64, line = 68),
    displayMedium = serif(48, line = 54),
    displaySmall = serif(38, line = 44),
    headlineLarge = serif(32),
    headlineMedium = serif(28),
    headlineSmall = serif(24),
    titleLarge = sans(20, FontWeight.SemiBold),
    titleMedium = sans(16, FontWeight.SemiBold),
    titleSmall = sans(14, FontWeight.SemiBold),
    bodyLarge = sans(17, line = 26),
    bodyMedium = sans(15, line = 22),
    bodySmall = sans(13, line = 18),
    labelLarge = sans(15, FontWeight.SemiBold, spacing = 0.4),
    labelMedium = sans(13, FontWeight.Medium, spacing = 0.4),
    labelSmall = sans(11, FontWeight.Medium, spacing = 0.8),
)
