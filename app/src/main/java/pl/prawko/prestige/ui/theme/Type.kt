package pl.prawko.prestige.ui.theme

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import pl.prawko.prestige.R

// Osobne pliki dla każdej grubości: oś wagi w czcionkach zmiennych potrafi się nie zastosować na telefonie.
private val Geist = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold),
)

private val InstrumentSerif = FontFamily(Font(R.font.instrument_serif_regular, FontWeight.Normal))

// "tnum": cyfry stałej szerokości, więc liczniki czasu i punktów nie skaczą.
private fun geist(weight: FontWeight, size: Int, line: Int, spacing: Float = 0f) = TextStyle(
    fontFamily = Geist,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = spacing.em,
    fontFeatureSettings = "tnum",
)

// Szeryfowy krój tylko do dużych tytułów ekranów; nigdy do liczb.
private fun serif(size: Int, line: Int) = TextStyle(
    fontFamily = InstrumentSerif,
    fontWeight = FontWeight.Normal,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = (-0.01f).em,
)

/**
 * Etykieta w stałym miejscu (segmenty) zmniejsza się przy dużej czcionce systemowej,
 * zamiast ucinać koniec słowa; nie schodzi poniżej 7 sp.
 */
fun TextStyle.fitting() = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = fontSize)

object AppType {
    val display = serif(44, 48)
    val displaySmall = serif(32, 36)
    val headline = geist(FontWeight.SemiBold, 24, 30, -0.01f)
    val title = geist(FontWeight.SemiBold, 18, 24)
    val body = geist(FontWeight.Normal, 16, 22)
    val bodySmall = geist(FontWeight.Normal, 14, 20)
    val label = geist(FontWeight.Medium, 14, 18)
    val labelSmall = geist(FontWeight.Medium, 12, 16, 0.01f)
    val numberXL = geist(FontWeight.SemiBold, 64, 68, -0.03f)
    val numberL = geist(FontWeight.SemiBold, 40, 44, -0.02f)
    val numberM = geist(FontWeight.Medium, 24, 28, -0.01f)
}

internal val MaterialTypography = Typography(
    displayLarge = AppType.display,
    displayMedium = AppType.displaySmall,
    displaySmall = AppType.displaySmall,
    headlineLarge = AppType.headline,
    headlineMedium = AppType.headline,
    headlineSmall = AppType.title,
    titleLarge = AppType.title,
    titleMedium = AppType.label,
    titleSmall = AppType.label,
    bodyLarge = AppType.body,
    bodyMedium = AppType.bodySmall,
    bodySmall = AppType.bodySmall,
    labelLarge = AppType.label,
    labelMedium = AppType.labelSmall,
    labelSmall = AppType.labelSmall,
)
