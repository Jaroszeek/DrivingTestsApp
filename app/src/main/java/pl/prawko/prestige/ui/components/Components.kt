package pl.prawko.prestige.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import pl.prawko.prestige.R
import pl.prawko.prestige.ui.theme.Background
import pl.prawko.prestige.ui.theme.ButtonShape
import pl.prawko.prestige.ui.theme.CardShape
import pl.prawko.prestige.ui.theme.Correct
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.PrestigeTheme
import pl.prawko.prestige.ui.theme.Surface
import pl.prawko.prestige.ui.theme.SurfaceHigh
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary
import pl.prawko.prestige.ui.theme.Wrong

/** Sprężynujące zmniejszenie elementu przy naciśnięciu. */
@Composable
fun Modifier.pressScale(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.45f, stiffness = 500f),
        label = "pressScale",
    )
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** Karta luksusowa: gradient SurfaceHigh -> Surface i złota krawędź. */
@Composable
fun GoldCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    borderColor: Color = Gold.copy(alpha = 0.25f),
    borderWidth: Dp = 1.dp,
    background: Brush = Brush.verticalGradient(listOf(SurfaceHigh, Surface)),
    contentPadding: PaddingValues = PaddingValues(20.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .then(if (onClick != null) Modifier.pressScale(interaction) else Modifier)
            .clip(CardShape)
            .background(background)
            .border(borderWidth, borderColor, CardShape)
            .then(
                if (onClick != null) Modifier.clickable(interaction, ripple(color = Gold), onClick = onClick)
                else Modifier,
            )
            .padding(contentPadding),
        content = content,
    )
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        interactionSource = interaction,
        colors = ButtonDefaults.buttonColors(
            containerColor = Gold,
            contentColor = Background,
            disabledContainerColor = Gold.copy(alpha = 0.25f),
            disabledContentColor = Background.copy(alpha = 0.6f),
        ),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(interaction),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val interaction = remember { MutableInteractionSource() }
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = ButtonShape,
        interactionSource = interaction,
        border = BorderStroke(1.dp, Gold.copy(alpha = if (enabled) 0.8f else 0.3f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = Gold),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp).pressScale(interaction),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

enum class AnswerState { Normal, Selected, Correct, Wrong }

/**
 * Karta odpowiedzi. Dla TAK/NIE podaj tylko [label]; dla A/B/C także [text].
 */
@Composable
fun AnswerCard(
    label: String,
    text: String?,
    state: AnswerState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val accent = when (state) {
        AnswerState.Normal -> Gold.copy(alpha = 0.25f)
        AnswerState.Selected -> Gold
        AnswerState.Correct -> Correct
        AnswerState.Wrong -> Wrong
    }
    val border by animateColorAsState(accent, tween(200), label = "answerBorder")
    val tint by animateColorAsState(
        if (state == AnswerState.Normal) Color.Transparent else accent.copy(alpha = 0.12f),
        tween(200),
        label = "answerTint",
    )
    val interaction = remember { MutableInteractionSource() }
    val labelColor = when (state) {
        AnswerState.Normal -> GoldLight
        AnswerState.Selected -> GoldLight
        AnswerState.Correct -> Correct
        AnswerState.Wrong -> Wrong
    }
    Box(
        modifier = modifier
            .pressScale(interaction)
            .clip(CardShape)
            .background(Brush.verticalGradient(listOf(SurfaceHigh, Surface)))
            .background(tint)
            .border(if (state == AnswerState.Normal) 1.dp else 1.5.dp, border, CardShape)
            // selectable zamiast clickable: TalkBack ogłasza, która odpowiedź jest zaznaczona.
            .selectable(
                selected = state == AnswerState.Selected,
                interactionSource = interaction,
                indication = ripple(color = Gold),
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        contentAlignment = if (text == null) Alignment.Center else Alignment.CenterStart,
    ) {
        if (text == null) {
            Text(label, style = MaterialTheme.typography.headlineMedium, color = labelColor)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).border(1.dp, border, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = MaterialTheme.typography.titleMedium, color = labelColor) }
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    modifier = Modifier.padding(start = 14.dp),
                )
            }
        }
    }
}

/** Cienki pasek czasu, płynnie maleje; w ostatnich 5 s zmienia kolor na Wrong. */
@Composable
fun TimerBar(progress: Float, danger: Boolean, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(120, easing = LinearEasing), label = "timer")
    val color by animateColorAsState(if (danger) Wrong else Gold, tween(300), label = "timerColor")
    Box(
        modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(CircleShape)
            .background(SurfaceHigh),
    ) {
        Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(CircleShape).background(color))
    }
}

/** Duży pierścień wyniku z animowanym wypełnieniem. */
@Composable
fun ScoreRing(points: Int, maxPoints: Int, passed: Boolean, modifier: Modifier = Modifier, size: Dp = 220.dp) {
    // t rośnie od 0 do 1; z niego liczymy i łuk, i odliczaną liczbę punktów.
    val t = remember { Animatable(0f) }
    LaunchedEffect(points, maxPoints) { t.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    val fraction = if (maxPoints == 0) 0f else points / maxPoints.toFloat()
    val ringColor = if (passed) Gold else Wrong
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 10.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            drawArc(SurfaceHigh, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            drawArc(
                brush = Brush.sweepGradient(listOf(ringColor.copy(alpha = 0.6f), ringColor, GoldLight.takeIf { passed } ?: ringColor)),
                startAngle = -90f,
                sweepAngle = 360f * fraction * t.value,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = (points * t.value).toInt().toString(),
                style = MaterialTheme.typography.displayLarge.copy(fontSize = 72.sp, fontWeight = FontWeight.SemiBold),
                color = GoldLight,
            )
            Text("/ $maxPoints", style = MaterialTheme.typography.titleMedium, color = TextSecondary)
        }
    }
}

/** Nagłówek ekranu: przycisk wstecz i tytuł w Cormorant Garamond. */
@Composable
fun ScreenHeader(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable () -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) {
            IconButton(onClick = onBack) {
                Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = Gold)
            }
            Box(Modifier.width(4.dp))
        }
        Text(title, style = MaterialTheme.typography.headlineMedium, color = TextPrimary, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissOnOutside: Boolean = true,
) {
    AlertDialog(
        onDismissRequest = { if (dismissOnOutside) onDismiss() },
        containerColor = SurfaceHigh,
        shape = CardShape,
        title = { Text(title, style = MaterialTheme.typography.headlineSmall, color = TextPrimary) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = Gold, style = MaterialTheme.typography.labelLarge) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss, color = TextSecondary, style = MaterialTheme.typography.labelLarge) } },
    )
}

/** Ekran nie wygasa, dopóki ten element jest widoczny (odpowiednik FLAG_KEEP_SCREEN_ON). */
@Composable
fun KeepScreenOn() {
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
}

@Composable
fun formatTime(ms: Long): String {
    val total = ((ms + 999) / 1000).toInt()
    return stringResource(R.string.time_format, total / 60, total % 60)
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Gold, modifier = modifier)
}

@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = modifier.fillMaxWidth().padding(24.dp),
    )
}

// Podglądy komponentów (Android Studio: zakładka Split albo Design).

@Preview(backgroundColor = 0xFF0B0B0D, showBackground = true)
@Composable
private fun GoldCardPreview() = PrestigeTheme {
    GoldCard(Modifier.padding(16.dp), onClick = {}) {
        Text("Pełny egzamin", style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text("32 pytania", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
    }
}

@Preview(backgroundColor = 0xFF0B0B0D, showBackground = true)
@Composable
private fun ButtonsPreview() = PrestigeTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PrimaryButton("Następne pytanie", {})
        SecondaryButton("Jestem gotowy", {})
        PrimaryButton("Wyłączony", {}, enabled = false)
    }
}

@Preview(backgroundColor = 0xFF0B0B0D, showBackground = true)
@Composable
private fun AnswerCardPreview() = PrestigeTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AnswerCard("TAK", null, AnswerState.Selected, {}, Modifier.weight(1f))
            AnswerCard("NIE", null, AnswerState.Normal, {}, Modifier.weight(1f))
        }
        AnswerCard("A", "Zatrzymać pojazd przed przejściem", AnswerState.Normal, {})
        AnswerCard("B", "Kontynuować jazdę", AnswerState.Correct, {})
        AnswerCard("C", "Zawrócić", AnswerState.Wrong, {})
    }
}

@Preview(backgroundColor = 0xFF0B0B0D, showBackground = true)
@Composable
private fun TimerBarPreview() = PrestigeTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        TimerBar(0.7f, danger = false)
        TimerBar(0.2f, danger = true)
    }
}

@Preview(backgroundColor = 0xFF0B0B0D, showBackground = true)
@Composable
private fun ScoreRingPreview() = PrestigeTheme {
    ScoreRing(points = 70, maxPoints = 74, passed = true, modifier = Modifier.padding(16.dp))
}
