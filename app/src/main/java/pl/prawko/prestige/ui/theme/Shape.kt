package pl.prawko.prestige.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val CardShape = RoundedCornerShape(24.dp)
val ButtonShape = RoundedCornerShape(16.dp)
val MediaShape = RoundedCornerShape(20.dp)

/** Margines ekranu i odstęp między elementami. */
val ScreenPadding = 22.dp
val Gap = 14.dp

val PrestigeShapes = Shapes(
    small = ButtonShape,
    medium = MediaShape,
    large = CardShape,
)
