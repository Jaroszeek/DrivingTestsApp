package pl.prawko.prestige.ui.theme

import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp

/** Odstępy w skali co 4 dp. */
object Spacing {
    val xxs = 2.dp
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
    val xxxl = 32.dp
    val huge = 48.dp
}

// ponytail: zwykłe zaokrąglenia zamiast „ciągłych” (squircle) z biblioteki kyant.shapes; dodaj ją, jeśli różnica będzie przeszkadzać.
object Shapes {
    val Pill = RoundedCornerShape(percent = 50)
    val Small = RoundedCornerShape(14.dp)
    val Medium = RoundedCornerShape(20.dp)
    val Card = RoundedCornerShape(28.dp)
}

object Sizes {
    val Hairline = 1.dp
    val MinTouch = 48.dp
    val Icon = 24.dp
    val IconSmall = 20.dp
    val ButtonHeight = 52.dp
    val ChipHeight = 36.dp
    val BadgeHeight = 22.dp
    val DialogMaxWidth = 360.dp
    val ResultRing = 220.dp
    val RingStroke = 12.dp
    val SmallRing = 88.dp
    val SmallRingStroke = 8.dp
    val TimerBar = 4.dp
    val AnswerBadge = 36.dp
    val NumberBadge = 32.dp
    val CardShadow = 20.dp
    val FloatingShadow = 32.dp
    val NavBarHeight = 64.dp
    val NavBarMaxWidth = 400.dp
    val NavBarMargin = 16.dp
    val NavBarGap = 12.dp
}

object Alphas {
    /** Akcent pod tekstem lub ikoną w kolorze akcentu (plakietki, tło wybranej odpowiedzi). */
    const val ACCENT_WASH = 0.16f
    const val DISABLED = 0.4f
}

object Motion {
    /** Sprężynujące wciśnięcie elementów. */
    val Press = spring<Float>(dampingRatio = 0.45f, stiffness = 600f)

    /** Krawędzie wskaźnika segmentów i kciuka przełącznika: przednia szybka, tylna się spóźnia. */
    val LiquidLeading = spring<Float>(dampingRatio = 0.62f, stiffness = 900f)
    val LiquidTrailing = spring<Float>(dampingRatio = 0.8f, stiffness = 260f)

    const val PRESSED_SCALE = 0.96f
    const val NAV_PRESSED_SCALE = 0.88f
    const val AURORA_PERIOD_MILLIS = 75_000L
}
