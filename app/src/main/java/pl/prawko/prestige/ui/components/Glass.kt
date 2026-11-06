package pl.prawko.prestige.ui.components

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import pl.prawko.prestige.R
import pl.prawko.prestige.ui.theme.Alphas
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Motion
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.PrestigeTheme
import pl.prawko.prestige.ui.theme.Shapes
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing
import pl.prawko.prestige.ui.theme.fitting
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

// Design system „liquid glass” przeniesiony z GymTrackera (bez rozmycia tła, które daje biblioteka backdrop).

/** Krawędź 1 px, jaśniejsza u góry, jakby światło padało z góry. */
fun Modifier.specularEdge(shape: Shape) = border(
    width = Sizes.Hairline,
    brush = Brush.verticalGradient(listOf(Palette.SpecularTop, Palette.SpecularBottom)),
    shape = shape,
)

/** Miękki, szeroki cień pod kartą. */
fun Modifier.softShadow(shape: Shape, radius: Dp) = dropShadow(
    shape = shape,
    shadow = Shadow(radius = radius, color = Palette.Shadow, offset = DpOffset(0.dp, radius / 4)),
)

private fun DrawScope.drawSheen() = drawRect(Brush.verticalGradient(0f to Palette.Sheen, 0.45f to Color.Transparent))

/** Sprężynujące zmniejszenie przy naciśnięciu; wartość czytaj w graphicsLayer. */
@Composable
fun rememberPressScale(interaction: InteractionSource, pressedScale: Float = Motion.PRESSED_SCALE): State<Float> {
    val pressed by interaction.collectIsPressedAsState()
    return animateFloatAsState(if (pressed) pressedScale else 1f, Motion.Press, label = "pressScale")
}

/** Tło całej aplikacji: prawie czarne, z 3 powoli dryfującymi plamami zorzy. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    // Gdy animacje systemowe są wyłączone, zorza stoi w miejscu.
    val reducedMotion = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) return@LaunchedEffect
        while (true) {
            val now = withFrameMillis { it }
            phase = (now % Motion.AURORA_PERIOD_MILLIS) / Motion.AURORA_PERIOD_MILLIS.toFloat()
            // ponytail: około 30 klatek na sekundę wystarcza, ruch na klatkę jest mniejszy niż piksel
            delay(33)
        }
    }
    Box(
        modifier.drawBehind {
            drawRect(Palette.Background)
            Blobs.forEachIndexed { i, blob ->
                drawBlob(blob, Palette.Aurora[i % Palette.Aurora.size].copy(alpha = Palette.AURORA_ALPHA), phase)
            }
        },
    )
}

// Środek plamy (ułamek szerokości i wysokości), promień (ułamek dłuższego boku), zasięg dryfu i prędkość.
private class Blob(val x: Float, val y: Float, val radius: Float, val drift: Float, val speed: Int)

private val Blobs = listOf(
    Blob(x = 0.15f, y = 0.08f, radius = 0.55f, drift = 0.08f, speed = 1),
    Blob(x = 0.95f, y = 0.35f, radius = 0.45f, drift = 0.10f, speed = 2),
    Blob(x = 0.30f, y = 0.85f, radius = 0.50f, drift = 0.07f, speed = 1),
)

private fun DrawScope.drawBlob(blob: Blob, color: Color, phase: Float) {
    val angle = 2 * PI.toFloat() * phase * blob.speed
    val longest = maxOf(size.width, size.height)
    val center = Offset(
        x = size.width * blob.x + longest * blob.drift * cos(angle),
        y = size.height * blob.y + longest * blob.drift * sin(angle),
    )
    val radius = longest * blob.radius
    drawCircle(Brush.radialGradient(listOf(color, Color.Transparent), center, radius), radius, center)
}

/** Matowa karta z treścią: nieprzezroczysta, więc tekst jest czytelny na tle zorzy. */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(Spacing.xl),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(Spacing.s),
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    Column(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .softShadow(Shapes.Card, Sizes.CardShadow)
            .clip(Shapes.Card)
            .background(Palette.Surface)
            .specularEdge(Shapes.Card)
            .then(
                if (onClick == null) Modifier
                else Modifier.clickable(interaction, indication = null, role = Role.Button, onClick = onClick),
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** Unosząca się powierzchnia (okna dialogowe): podniesiony kolor, połysk u góry i cień. */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = Shapes.Card,
    fill: Color = Palette.SurfaceRaised,
    shadow: Boolean = true,
    contentAlignment: Alignment = Alignment.TopStart,
    content: @Composable BoxScope.() -> Unit = {},
) {
    Box(
        modifier
            .then(if (shadow) Modifier.softShadow(shape, Sizes.FloatingShadow) else Modifier)
            .clip(shape)
            .background(fill)
            .drawWithContent {
                drawSheen()
                drawContent()
            }
            .specularEdge(shape),
        contentAlignment = contentAlignment,
        content = content,
    )
}

enum class GlassButtonStyle { Primary, Secondary, Ghost, Danger }

/** Przycisk w kształcie pigułki. Primary: limonka; Secondary: szkło; Ghost: sam tekst; Danger: szkło z czerwonym tekstem. */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlassButtonStyle = GlassButtonStyle.Primary,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    val content = when (style) {
        GlassButtonStyle.Primary -> Palette.OnAccent
        GlassButtonStyle.Secondary -> Palette.TextPrimary
        GlassButtonStyle.Ghost -> Palette.Accent
        GlassButtonStyle.Danger -> Palette.Danger
    }
    Pressable(onClick, enabled, style, modifier.defaultMinSize(minHeight = Sizes.ButtonHeight)) {
        Row(
            Modifier.padding(horizontal = Spacing.xxl, vertical = Spacing.m),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) Icon(painterResource(icon), null, Modifier.size(Sizes.IconSmall), tint = content)
            Text(text, color = content, style = AppType.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Okrągły przycisk z ikoną, pole dotyku 48 dp. */
@Composable
fun GlassIconButton(
    @DrawableRes icon: Int,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlassButtonStyle = GlassButtonStyle.Ghost,
    tint: Color = if (style == GlassButtonStyle.Primary) Palette.OnAccent else Palette.TextPrimary,
) {
    Pressable(onClick, enabled = true, style, modifier.size(Sizes.MinTouch)) {
        Icon(painterResource(icon), contentDescription, Modifier.size(Sizes.Icon), tint = tint)
    }
}

@Composable
private fun Pressable(
    onClick: () -> Unit,
    enabled: Boolean,
    style: GlassButtonStyle,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    val pressable = modifier
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            alpha = if (enabled) 1f else Alphas.DISABLED
        }
        .clickable(interaction, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
    if (style == GlassButtonStyle.Ghost) {
        Box(pressable, contentAlignment = Alignment.Center) { content() }
    } else {
        GlassSurface(
            modifier = pressable,
            shape = Shapes.Pill,
            fill = if (style == GlassButtonStyle.Primary) Palette.Accent else Palette.SurfaceRaised,
            shadow = style == GlassButtonStyle.Primary,
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

/** Chip wyboru: wybrany ma limonkowe wypełnienie. */
@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction)
    val fill by animateColorAsState(if (selected) Palette.Accent else Palette.SurfaceRaised, label = "chipFill")
    val content by animateColorAsState(if (selected) Palette.OnAccent else Palette.TextSecondary, label = "chipText")
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            // Chip jest niski, ale pole dotyku ma 48 dp.
            .defaultMinSize(minHeight = Sizes.MinTouch)
            .selectable(selected, interaction, indication = null, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            Modifier
                // Minimalna wysokość, żeby duża czcionka systemowa nie ucinała liter.
                .heightIn(min = Sizes.ChipHeight)
                .clip(Shapes.Pill)
                .background(fill)
                .specularEdge(Shapes.Pill)
                .padding(horizontal = Spacing.l, vertical = Spacing.s),
            color = content,
            style = AppType.label,
            maxLines = 1,
        )
    }
}

enum class BadgeTone { Neutral, Accent, Success, Danger }

/** Mała plakietka bez akcji, np. typ pytania albo liczba punktów. */
@Composable
fun GlassBadge(text: String, modifier: Modifier = Modifier, tone: BadgeTone = BadgeTone.Neutral) {
    val (fill, content) = when (tone) {
        BadgeTone.Neutral -> Palette.SurfaceRaised to Palette.TextSecondary
        BadgeTone.Accent -> Palette.Accent.copy(alpha = Alphas.ACCENT_WASH) to Palette.Accent
        BadgeTone.Success -> Palette.Success.copy(alpha = Alphas.ACCENT_WASH) to Palette.Success
        BadgeTone.Danger -> Palette.Danger.copy(alpha = Alphas.ACCENT_WASH) to Palette.Danger
    }
    Text(
        text,
        modifier
            .defaultMinSize(minHeight = Sizes.BadgeHeight)
            .clip(Shapes.Pill)
            .background(fill)
            .padding(horizontal = Spacing.s, vertical = Spacing.xxs),
        color = content,
        style = AppType.labelSmall,
        maxLines = 1,
    )
}

/**
 * Odcinek (wskaźnik segmentu, kciuk przełącznika), którego krawędzie jadą na osobnych sprężynach:
 * przednia szybko, tylna z opóźnieniem. W ruchu rozciąga się jak kropla, potem wraca do kształtu.
 */
@Stable
private class LiquidSpan(start: Float, end: Float) {
    private val startEdge = Animatable(start)
    private val endEdge = Animatable(end)
    val start get() = startEdge.value
    val end get() = endEdge.value

    /** Względne rozciągnięcie: 0 w spoczynku, rośnie w ruchu. */
    fun stretch(restLength: Float) = ((end - start) / restLength - 1f).coerceAtLeast(0f)

    suspend fun animateTo(start: Float, end: Float) = coroutineScope {
        val forward = start > startEdge.value
        launch { startEdge.animateTo(start, if (forward) Motion.LiquidTrailing else Motion.LiquidLeading) }
        launch { endEdge.animateTo(end, if (forward) Motion.LiquidLeading else Motion.LiquidTrailing) }
    }
}

/** Przełącznik kilku opcji z płynnie przesuwanym limonkowym wskaźnikiem. */
@Composable
fun GlassSegmentedControl(options: List<String>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val indicator = remember { LiquidSpan(selectedIndex.toFloat(), selectedIndex + 1f) }
    LaunchedEffect(selectedIndex) { indicator.animateTo(selectedIndex.toFloat(), selectedIndex + 1f) }
    Box(modifier.fillMaxWidth().height(Sizes.MinTouch), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(Sizes.ChipHeight + Spacing.xs)
                .clip(Shapes.Pill)
                .background(Palette.SurfaceRaised)
                .specularEdge(Shapes.Pill)
                .drawBehind {
                    val inset = 3.dp.toPx()
                    val unit = size.width / options.size
                    val height = size.height - inset * 2
                    drawRoundRect(
                        color = Palette.Accent,
                        topLeft = Offset(indicator.start * unit + inset, inset),
                        size = Size((indicator.end - indicator.start) * unit - inset * 2, height),
                        cornerRadius = CornerRadius(height / 2),
                    )
                },
        )
        Row(Modifier.fillMaxSize().selectableGroup()) {
            options.forEachIndexed { index, option ->
                val selected = index == selectedIndex
                val content by animateColorAsState(if (selected) Palette.OnAccent else Palette.TextSecondary, label = "segment")
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(selected, role = Role.Tab) {
                            if (!selected) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onSelect(index)
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(option, color = content, style = AppType.label, maxLines = 1, autoSize = AppType.label.fitting())
                }
            }
        }
    }
}

/** Przełącznik z kciukiem, który rozciąga się w ruchu. */
@Composable
fun GlassSwitch(checked: Boolean, modifier: Modifier = Modifier) {
    val position = if (checked) 1f else 0f
    val thumb = remember { LiquidSpan(position, position) }
    LaunchedEffect(checked) { thumb.animateTo(position, position) }
    val track by animateColorAsState(if (checked) Palette.Accent else Palette.SurfaceRaised, label = "switchTrack")
    val knob by animateColorAsState(if (checked) Palette.OnAccent else Palette.TextSecondary, label = "switchKnob")
    Box(
        modifier
            .size(52.dp, 32.dp)
            .drawBehind {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(track, cornerRadius = radius)
                drawRoundRect(Palette.Hairline, cornerRadius = radius, style = Stroke(Sizes.Hairline.toPx()))
                val inset = 4.dp.toPx()
                val diameter = size.height - inset * 2
                val travel = size.width - inset * 2 - diameter
                val left = inset + travel * minOf(thumb.start, thumb.end)
                val right = inset + travel * maxOf(thumb.start, thumb.end) + diameter
                drawRoundRect(knob, Offset(left, inset), Size(right - left, diameter), CornerRadius(diameter / 2))
            },
    )
}

/** Tytuł (i opcjonalne wyjaśnienie) z przełącznikiem; cały wiersz przełącza, TalkBack czyta go jako jeden przełącznik. */
@Composable
fun GlassSwitchRow(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, modifier: Modifier = Modifier, text: String? = null) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = Sizes.MinTouch)
            .toggleable(value = checked, role = Role.Switch) {
                haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onCheckedChange(it)
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(title, style = AppType.label)
            if (text != null) Text(text, color = Palette.TextSecondary, style = AppType.bodySmall)
        }
        GlassSwitch(checked)
    }
}

/** Pierścień postępu: przygaszony tor i łuk w kolorze [color]. */
@Composable
fun GlassProgressRing(
    progress: Float,
    modifier: Modifier = Modifier,
    color: Color = Palette.Accent,
    strokeWidth: Dp = Sizes.RingStroke,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val value = progress.coerceIn(0f, 1f)
    Box(
        modifier.drawBehind {
            val stroke = strokeWidth.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arc = Size(size.width - stroke, size.height - stroke)
            drawArc(color.copy(alpha = Alphas.ACCENT_WASH), 0f, 360f, false, topLeft, arc, style = Stroke(stroke))
            drawArc(color, -90f, 360f * value, false, topLeft, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/** Pozycja dolnego paska nawigacji. */
@Immutable
data class GlassNavItem(@param:StringRes val label: Int, @param:DrawableRes val icon: Int)

/**
 * Pływająca szklana „wyspa” z nawigacją, przeniesiona z GymTrackera (bez rozmycia tła).
 * Wskaźnik w kształcie kropli przy zmianie zakładki rozciąga się w stronę ruchu i sprężynuje z powrotem.
 */
@Composable
fun GlassNavBar(items: List<GlassNavItem>, selectedIndex: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val droplet = remember { LiquidSpan(selectedIndex.toFloat(), selectedIndex + 1f) }
    LaunchedEffect(selectedIndex) { droplet.animateTo(selectedIndex.toFloat(), selectedIndex + 1f) }
    GlassSurface(
        modifier
            .windowInsetsPadding(
                WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal),
            )
            .padding(horizontal = Sizes.NavBarMargin, vertical = Sizes.NavBarGap)
            .widthIn(max = Sizes.NavBarMaxWidth)
            .fillMaxWidth()
            .height(Sizes.NavBarHeight),
        shape = Shapes.Pill,
    ) {
        Row(Modifier.fillMaxSize().drawBehind { drawDroplet(droplet, items.size) }.selectableGroup()) {
            items.forEachIndexed { index, item ->
                NavItem(item, selected = index == selectedIndex, Modifier.weight(1f)) {
                    if (index != selectedIndex) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelect(index)
                }
            }
        }
    }
}

private const val DROPLET_SQUASH = 0.18f
private const val DROPLET_STROKE_ALPHA = 0.35f

private fun DrawScope.drawDroplet(droplet: LiquidSpan, count: Int) {
    val slot = size.width / count
    val inset = 6.dp.toPx()
    val left = droplet.start * slot + inset
    val right = droplet.end * slot - inset
    // Rozciągnięta kropla trochę się spłaszcza, jak ciecz.
    val height = (size.height - inset * 2) * (1f - DROPLET_SQUASH * droplet.stretch(1f).coerceAtMost(1f))
    val topLeft = Offset(left, (size.height - height) / 2)
    val dropletSize = Size(right - left, height)
    val radius = CornerRadius(height / 2)
    drawRoundRect(Palette.Accent.copy(alpha = Alphas.ACCENT_WASH), topLeft, dropletSize, radius)
    drawRoundRect(Palette.Accent.copy(alpha = DROPLET_STROKE_ALPHA), topLeft, dropletSize, radius, style = Stroke(Sizes.Hairline.toPx()))
}

@Composable
private fun NavItem(item: GlassNavItem, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberPressScale(interaction, Motion.NAV_PRESSED_SCALE)
    val tint by animateColorAsState(if (selected) Palette.TextPrimary else Palette.TextSecondary, label = "navTint")
    Column(
        modifier
            .fillMaxHeight()
            .selectable(selected, interaction, indication = null, role = Role.Tab, onClick = onClick)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(painterResource(item.icon), null, Modifier.size(Sizes.Icon), tint = tint)
        Text(
            stringResource(item.label),
            color = tint,
            style = AppType.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            autoSize = AppType.labelSmall.fitting(),
        )
    }
}

/** Pole wyszukiwania w kształcie pigułki, z ikoną lupy i przyciskiem czyszczenia. */
@Composable
fun GlassSearchField(value: String, onValueChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val focus = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        textStyle = AppType.body.copy(color = Palette.TextPrimary),
        singleLine = true,
        cursorBrush = SolidColor(Palette.Accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
        decorationBox = { field ->
            Row(
                Modifier
                    .heightIn(min = Sizes.MinTouch)
                    .clip(Shapes.Pill)
                    .background(Palette.SurfaceRaised)
                    .specularEdge(Shapes.Pill)
                    .padding(start = Spacing.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Icon(painterResource(R.drawable.ic_search), null, Modifier.size(Sizes.IconSmall), tint = Palette.TextSecondary)
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Text(placeholder, style = AppType.body, color = Palette.TextTertiary, maxLines = 1)
                    field()
                }
                if (value.isNotEmpty()) GlassIconButton(R.drawable.ic_close, stringResource(R.string.search_clear), { onValueChange("") })
            }
        },
    )
}

/**
 * Okno dialogowe na szklanej powierzchni. Przyciski jeden pod drugim, więc dłuższe etykiety się mieszczą.
 * [destructive]: potwierdzenie usuwa albo przerywa coś, więc dostaje czerwony tekst, a bezpieczna opcja limonkę.
 */
@Composable
fun GlassDialog(
    title: String,
    text: String,
    confirm: String,
    dismiss: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismissOnOutside: Boolean = true,
    destructive: Boolean = false,
) {
    Dialog(
        onDismissRequest = { if (dismissOnOutside) onDismiss() },
        properties = DialogProperties(dismissOnClickOutside = dismissOnOutside, dismissOnBackPress = dismissOnOutside),
    ) {
        GlassSurface(Modifier.widthIn(max = Sizes.DialogMaxWidth).fillMaxWidth()) {
            Column(Modifier.padding(Spacing.xxl), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                Text(title, Modifier.semantics { heading() }, style = AppType.headline)
                Text(text, color = Palette.TextSecondary, style = AppType.body)
                Column(Modifier.padding(top = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    if (destructive) {
                        GlassButton(dismiss, onDismiss, Modifier.fillMaxWidth())
                        GlassButton(confirm, onConfirm, Modifier.fillMaxWidth(), GlassButtonStyle.Danger)
                    } else {
                        GlassButton(confirm, onConfirm, Modifier.fillMaxWidth())
                        GlassButton(dismiss, onDismiss, Modifier.fillMaxWidth(), GlassButtonStyle.Secondary)
                    }
                }
            }
        }
    }
}

@Preview(widthDp = 380, heightDp = 640)
@Composable
private fun GlassPreview() = PrestigeTheme {
    Box(Modifier.fillMaxSize()) {
        AuroraBackground(Modifier.fillMaxSize())
        Column(Modifier.padding(Spacing.xl), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
            GlassCard {
                Text("Pełny egzamin", style = AppType.title)
                Text("32 pytania", color = Palette.TextSecondary, style = AppType.bodySmall)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                GlassButton("Start", {}, icon = R.drawable.ic_play_arrow)
                GlassButton("Inny wariant", {}, style = GlassButtonStyle.Secondary)
            }
            GlassSegmentedControl(listOf("Podstawowe", "Specjalistyczne"), 0, {})
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                GlassChip("B", selected = true, onClick = {})
                GlassChip("A", selected = false, onClick = {})
                GlassBadge("3 pkt", tone = BadgeTone.Accent)
            }
            GlassSwitchRow("Licznik czasu", checked = true, onCheckedChange = {}, text = "Te same czasy co na egzaminie")
        }
    }
}
