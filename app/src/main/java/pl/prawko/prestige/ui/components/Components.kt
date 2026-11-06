package pl.prawko.prestige.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import pl.prawko.prestige.R
import pl.prawko.prestige.ui.theme.Alphas
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.PrestigeTheme
import pl.prawko.prestige.ui.theme.Shapes
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing

enum class AnswerState { Normal, Selected, Correct, Wrong }

/** Karta odpowiedzi. Dla TAK/NIE podaj tylko [label]; dla A/B/C także [text]. Wybrana ma limonkowe wypełnienie. */
@Composable
fun AnswerCard(
    label: String,
    text: String?,
    state: AnswerState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val tone = when (state) {
        AnswerState.Correct -> Palette.Success
        AnswerState.Wrong -> Palette.Danger
        else -> null
    }
    val fill by animateColorAsState(
        when (state) {
            AnswerState.Normal -> Palette.Surface
            AnswerState.Selected -> Palette.Accent
            else -> tone!!.copy(alpha = Alphas.ACCENT_WASH).compositeOver(Palette.Surface)
        },
        tween(200),
        label = "answerFill",
    )
    val content = if (state == AnswerState.Selected) Palette.OnAccent else Palette.TextPrimary
    val accent = when (state) {
        AnswerState.Normal -> Palette.TextSecondary
        AnswerState.Selected -> Palette.OnAccent
        else -> tone!!
    }
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .softShadow(Shapes.Medium, Sizes.CardShadow / 2)
            .clip(Shapes.Medium)
            .background(fill)
            .then(
                if (tone != null) Modifier.border(1.5.dp, tone, Shapes.Medium) else Modifier.specularEdge(Shapes.Medium),
            )
            // selectable zamiast clickable: TalkBack ogłasza, która odpowiedź jest zaznaczona.
            .selectable(
                selected = state == AnswerState.Selected,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .heightIn(min = 64.dp)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        contentAlignment = if (text == null) Alignment.Center else Alignment.CenterStart,
    ) {
        if (text == null) {
            Text(label, style = AppType.title, color = if (tone != null) tone else content)
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Box(
                    Modifier.size(Sizes.AnswerBadge).clip(CircleShape).background(accent.copy(alpha = Alphas.ACCENT_WASH)),
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = AppType.label, color = accent) }
                Text(text, style = AppType.body, color = content)
            }
        }
    }
}

// Kolor półprzezroczysty nałożony na kartę, żeby tło pod spodem (zorza) nie prześwitywało.
private fun Color.compositeOver(background: Color) = Color(
    red = red * alpha + background.red * (1 - alpha),
    green = green * alpha + background.green * (1 - alpha),
    blue = blue * alpha + background.blue * (1 - alpha),
)

/** Cienki pasek czasu, płynnie maleje; w ostatnich 5 s zmienia kolor na czerwony. */
@Composable
fun TimerBar(progress: Float, danger: Boolean, modifier: Modifier = Modifier) {
    val animated by animateFloatAsState(progress.coerceIn(0f, 1f), tween(120, easing = LinearEasing), label = "timer")
    val color by animateColorAsState(if (danger) Palette.Danger else Palette.Accent, tween(300), label = "timerColor")
    Box(
        modifier
            .fillMaxWidth()
            .height(Sizes.TimerBar)
            .clip(Shapes.Pill)
            .background(Palette.SurfaceRaised),
    ) {
        Box(Modifier.fillMaxWidth(animated).fillMaxHeight().clip(Shapes.Pill).background(color))
    }
}

/** Duży pierścień wyniku: łuk i liczba punktów rosną razem przy wejściu na ekran. */
@Composable
fun ResultRing(points: Int, maxPoints: Int, passed: Boolean, modifier: Modifier = Modifier, size: Dp = Sizes.ResultRing) {
    val t = remember { Animatable(0f) }
    LaunchedEffect(points, maxPoints) { t.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    val fraction = if (maxPoints == 0) 0f else points / maxPoints.toFloat()
    val color = if (passed) Palette.Accent else Palette.Danger
    GlassProgressRing(fraction * t.value, modifier.size(size), color = color) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text((points * t.value).toInt().toString(), style = AppType.numberXL, color = color)
            Text(stringResource(R.string.points_max, maxPoints), style = AppType.label, color = Palette.TextSecondary)
        }
    }
}

/** Pasek u góry ekranu: przycisk wstecz, tytuł i akcje po prawej. */
@Composable
fun TopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        modifier.fillMaxWidth().heightIn(min = Sizes.MinTouch),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (onBack != null) {
            GlassIconButton(R.drawable.ic_arrow_back, stringResource(R.string.back), onBack, style = GlassButtonStyle.Secondary)
        }
        Text(
            title,
            Modifier.weight(1f).padding(start = Spacing.xs).semantics { heading() },
            style = AppType.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        actions()
    }
}

/** Duży szeryfowy tytuł ekranu z opcjonalnym podtytułem. */
@Composable
fun ScreenTitle(title: String, modifier: Modifier = Modifier, subtitle: String? = null, small: Boolean = false) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(title, Modifier.semantics { heading() }, style = if (small) AppType.displaySmall else AppType.display)
        if (subtitle != null) Text(subtitle, style = AppType.body, color = Palette.TextSecondary)
    }
}

/** Liczba z podpisem pod spodem (statystyki w rzędzie). */
@Composable
fun StatCell(value: String, label: String, modifier: Modifier = Modifier, valueColor: Color = Palette.TextPrimary) {
    Column(modifier) {
        Text(value, style = AppType.label, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = AppType.labelSmall, color = Palette.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Rząd statystyk; przy dużej czcionce systemowej po dwie w wierszu, żeby podpisy się nie ucinały. */
@Composable
fun StatRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        modifier.fillMaxWidth().padding(top = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
        maxItemsInEachRow = if (LocalDensity.current.fontScale >= LARGE_FONT_SCALE) 2 else Int.MAX_VALUE,
        content = content,
    )
}

private const val LARGE_FONT_SCALE = 1.3f

/** Nagłówek karty: limonkowa ikona i tytuł, opcjonalnie coś na końcu wiersza. */
@Composable
fun CardHeader(@DrawableRes icon: Int, title: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Icon(painterResource(icon), null, Modifier.size(Sizes.IconSmall), tint = Palette.Accent)
        Text(title, Modifier.weight(1f), style = AppType.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
        trailing()
    }
}

/** Wyjaśnienie odpowiedzi (trasa po odpowiedzi, przegląd egzaminu). */
@Composable
fun ExplanationCard(text: String, modifier: Modifier = Modifier) {
    GlassCard(modifier.fillMaxWidth()) {
        CardHeader(R.drawable.ic_lightbulb, stringResource(R.string.explanation_title))
        Text(text, style = AppType.body, color = Palette.TextSecondary)
    }
}

/** Wolne miejsce pod treścią na pływający pasek nawigacji (0, gdy paska nie ma). */
val LocalNavBarClearance = compositionLocalOf { 0.dp }

/** Przewijana kolumna ekranu z marginesami i odstępami z design systemu. */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            // Treść przewija się pod pasek nawigacji, ale ostatnia karta da się wysunąć nad niego.
            .padding(bottom = LocalNavBarClearance.current)
            .padding(horizontal = Spacing.xl, vertical = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
        horizontalAlignment = horizontalAlignment,
        content = content,
    )
}

/** Przyciski obok siebie; przy dużej czcionce przechodzą do nowej linii. */
@Composable
fun ButtonRow(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    FlowRow(
        modifier.padding(top = Spacing.xs),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) { content() }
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
    Text(text, modifier.padding(start = Spacing.xs), style = AppType.label, color = Palette.TextSecondary)
}

@Composable
fun EmptyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier.fillMaxWidth().padding(Spacing.xxl),
        style = AppType.body,
        color = Palette.TextSecondary,
        textAlign = TextAlign.Center,
    )
}

// Podglądy komponentów (Android Studio: zakładka Split albo Design).

@Preview(backgroundColor = 0xFF0A0B0E, showBackground = true)
@Composable
private fun AnswerCardPreview() = PrestigeTheme {
    Column(Modifier.padding(Spacing.l), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            AnswerCard("TAK", null, AnswerState.Selected, {}, Modifier.weight(1f))
            AnswerCard("NIE", null, AnswerState.Normal, {}, Modifier.weight(1f))
        }
        AnswerCard("A", "Zatrzymać pojazd przed przejściem", AnswerState.Normal, {})
        AnswerCard("B", "Kontynuować jazdę", AnswerState.Correct, {})
        AnswerCard("C", "Zawrócić", AnswerState.Wrong, {})
        TimerBar(0.7f, danger = false)
    }
}

@Preview(backgroundColor = 0xFF0A0B0E, showBackground = true)
@Composable
private fun ResultRingPreview() = PrestigeTheme {
    ResultRing(points = 70, maxPoints = 74, passed = true, modifier = Modifier.padding(Spacing.l))
}
