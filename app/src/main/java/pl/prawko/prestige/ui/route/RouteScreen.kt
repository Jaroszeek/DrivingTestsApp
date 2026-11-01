package pl.prawko.prestige.ui.route

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.draw.clip
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.engine.TimerPhase
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.ui.Screen
import pl.prawko.prestige.ui.components.AnswerState
import pl.prawko.prestige.ui.components.EmptyText
import pl.prawko.prestige.ui.components.ExplanationCard
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassButtonStyle
import pl.prawko.prestige.ui.components.GlassDialog
import pl.prawko.prestige.ui.components.GlassIconButton
import pl.prawko.prestige.ui.components.KeepScreenOn
import pl.prawko.prestige.ui.components.MediaView
import pl.prawko.prestige.ui.components.PrefetchEffect
import pl.prawko.prestige.ui.components.QuestionBody
import pl.prawko.prestige.ui.exam.PhaseBar
import pl.prawko.prestige.ui.theme.Alphas
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Shapes
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing

@Composable
fun RouteScreen(onEnd: (Screen.RouteSummary) -> Unit, vm: RouteViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmEnd by remember { mutableStateOf(false) }
    val end = { if (state.session.answered == 0) onEnd(vm.summary()) else confirmEnd = true }

    KeepScreenOn()
    BackHandler(onBack = end)
    PrefetchEffect(state.upcoming)
    RouteContent(state, end, vm::onAnswer, vm::onNext, vm::onReadyPressed, vm::onMediaReady, vm::onVideoEnded, vm::onMediaSkipped)

    if (confirmEnd) {
        GlassDialog(
            title = stringResource(R.string.route_end_title),
            text = stringResource(R.string.route_end_text),
            confirm = stringResource(R.string.route_end_confirm),
            dismiss = stringResource(R.string.route_end_cancel),
            onConfirm = { confirmEnd = false; onEnd(vm.summary()) },
            onDismiss = { confirmEnd = false },
        )
    }
}

@Composable
fun RouteContent(
    state: RouteUiState,
    onEnd: () -> Unit,
    onAnswer: (String) -> Unit,
    onNext: () -> Unit,
    onReady: () -> Unit,
    onMediaReady: () -> Unit,
    onVideoEnded: () -> Unit,
    onMediaSkipped: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = Spacing.xl, vertical = Spacing.s)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            GlassIconButton(R.drawable.ic_close, stringResource(R.string.route_end), onEnd, style = GlassButtonStyle.Secondary)
            KmCounter(state.session.km, state.answeredCorrectly, Modifier.weight(1f))
            Streak(state.session.streak)
        }
        LapBar(if (state.lapSize == 0) 0f else state.lapDone / state.lapSize.toFloat(), Modifier.padding(top = Spacing.m))
        val q = state.question
        if (q == null) {
            if (state.emptyPool) EmptyText(stringResource(R.string.exam_empty_pool))
            return@Column
        }
        if (state.timerOn) {
            Column(Modifier.padding(top = Spacing.m)) { PhaseBar(state.phase, state.mediaReady) }
        }
        AnimatedContent(
            targetState = q,
            contentKey = { it.id },
            transitionSpec = {
                (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300)) { -it / 3 } + fadeOut(tween(300)))
            },
            modifier = Modifier.weight(1f).padding(top = Spacing.l),
            label = "routeQuestion",
        ) { question ->
            val current = question.id == q.id
            val scroll = rememberScrollState()
            // Wyjaśnienie tylko po złej odpowiedzi; dobra przechodzi dalej bez niego.
            val explanation = question.explanation?.takeIf { current && state.answer != null && !state.answeredCorrectly }
            // Po odpowiedzi przewijamy do wyjaśnienia, żeby było widać je bez szukania.
            LaunchedEffect(explanation) { if (explanation != null) scroll.animateScrollTo(scroll.maxValue) }
            Column(Modifier.verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(Spacing.l)) {
                QuestionBody(
                    question = question,
                    stateOf = { key -> answerState(key, question, if (current) state.answer else null) },
                    onAnswer = { key ->
                        if (state.vibration) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onAnswer(key)
                    },
                    enabled = current && state.answer == null,
                    media = { RouteMedia(question, state, current, onReady, onMediaReady, onVideoEnded, onMediaSkipped) },
                )
                if (explanation != null) ExplanationCard(explanation)
            }
        }
        // Stała wysokość, żeby pytanie nie skakało, gdy pojawia się werdykt.
        Box(Modifier.fillMaxWidth().heightIn(min = Sizes.ButtonHeight).padding(top = Spacing.m), contentAlignment = Alignment.Center) {
            if (state.answer != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                    Text(
                        stringResource(if (state.answeredCorrectly) R.string.route_correct else R.string.route_wrong),
                        Modifier.weight(1f),
                        color = if (state.answeredCorrectly) Palette.Success else Palette.Danger,
                        style = AppType.title,
                    )
                    GlassButton(stringResource(R.string.route_next), onNext)
                }
            }
        }
    }
}

/** Cienki pasek postępu bieżącego okrążenia worka. */
@Composable
private fun LapBar(progress: Float, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(Sizes.Hairline * 2).clip(Shapes.Pill).background(Palette.SurfaceRaised)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().background(Palette.Accent.copy(alpha = 0.6f)))
    }
}

private fun answerState(key: String, q: Question, answer: String?) = when {
    answer == null -> AnswerState.Normal
    key == q.correct -> AnswerState.Correct
    key == answer -> AnswerState.Wrong
    else -> AnswerState.Normal
}

@Composable
private fun RouteMedia(
    question: Question,
    state: RouteUiState,
    current: Boolean,
    onReady: () -> Unit,
    onMediaReady: () -> Unit,
    onVideoEnded: () -> Unit,
    onMediaSkipped: () -> Unit,
) {
    val url = question.mediaUrl ?: return
    val type = question.mediaType ?: return
    val phase = if (current) state.phase else TimerPhase.Idle
    val play = if (state.timerOn) {
        phase == TimerPhase.PlayingVideo || (question.type == QuestionType.SPECIALIST && phase is TimerPhase.Answering)
    } else current && state.videoPlaying
    MediaView(
        url = url,
        type = type,
        play = play,
        showStart = if (state.timerOn) phase is TimerPhase.WaitingForVideo else !play,
        onStart = onReady,
        onReady = { if (current) onMediaReady() },
        onEnded = { if (current) onVideoEnded() },
        onSkip = { if (current) onMediaSkipped() },
    )
}

/** Animowany licznik kilometrów. */
@Composable
private fun KmCounter(km: Int, plusOne: Boolean, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        AnimatedContent(
            targetState = km,
            transitionSpec = {
                (slideInVertically(tween(300)) { it } + fadeIn(tween(300))) togetherWith
                    (slideOutVertically(tween(300)) { -it } + fadeOut(tween(300)))
            },
            label = "km",
        ) { value ->
            Text(value.toString(), color = Palette.Accent, style = AppType.numberL)
        }
        Text(stringResource(R.string.km_unit), Modifier.padding(bottom = Spacing.xs), style = AppType.title)
        PlusKm(plusOne)
    }
}

/** Krótka animacja +1 km po poprawnej odpowiedzi. */
@Composable
private fun PlusKm(visible: Boolean) {
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(200)) + slideInVertically(tween(400)) { it },
        exit = fadeOut(tween(300)) + slideOutVertically(tween(300)) { -it },
    ) {
        Text(
            stringResource(R.string.route_plus_km),
            Modifier.padding(start = Spacing.s, bottom = Spacing.xs),
            color = Palette.Success,
            style = AppType.label,
        )
    }
}

/** Seria dobrych odpowiedzi; od 10 z płomieniem i w kolorze akcentu. */
@Composable
private fun Streak(streak: Int) {
    val hot = streak >= 10
    Row(
        Modifier
            .clip(Shapes.Pill)
            .background(if (hot) Palette.Accent.copy(alpha = Alphas.ACCENT_WASH) else Palette.SurfaceRaised)
            .padding(horizontal = Spacing.m, vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (hot) Icon(painterResource(R.drawable.ic_local_fire_department), null, Modifier.size(Sizes.IconSmall - Spacing.xs), tint = Palette.Accent)
        Text(stringResource(R.string.route_streak, streak), color = if (hot) Palette.Accent else Palette.TextSecondary, style = AppType.label)
    }
}
