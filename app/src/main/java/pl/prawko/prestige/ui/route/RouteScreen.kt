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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.engine.TimerPhase
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.ui.Screen
import pl.prawko.prestige.ui.components.AnswerState
import pl.prawko.prestige.ui.components.ConfirmDialog
import pl.prawko.prestige.ui.components.EmptyText
import pl.prawko.prestige.ui.components.KeepScreenOn
import pl.prawko.prestige.ui.components.MediaView
import pl.prawko.prestige.ui.components.PrefetchEffect
import pl.prawko.prestige.ui.components.PrimaryButton
import pl.prawko.prestige.ui.components.QuestionBody
import pl.prawko.prestige.ui.exam.PhaseBar
import pl.prawko.prestige.ui.theme.Correct
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.SurfaceHigh
import pl.prawko.prestige.ui.theme.TextSecondary
import pl.prawko.prestige.ui.theme.Wrong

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
        ConfirmDialog(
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
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = ScreenPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
            KmCounter(state.session.km, state.answeredCorrectly, Modifier.weight(1f))
            Streak(state.session.streak)
            IconButton(onClick = onEnd) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.route_end), tint = TextSecondary)
            }
        }
        // Postęp bieżącego okrążenia worka.
        LinearProgressIndicator(
            progress = { if (state.lapSize == 0) 0f else state.lapDone / state.lapSize.toFloat() },
            color = Gold.copy(alpha = 0.6f),
            trackColor = SurfaceHigh,
            drawStopIndicator = {},
            modifier = Modifier.fillMaxWidth().height(2.dp).padding(bottom = 0.dp),
        )
        val q = state.question
        if (q == null) {
            if (state.emptyPool) EmptyText(stringResource(R.string.exam_empty_pool))
            return@Column
        }
        if (state.timerOn) {
            Box(Modifier.padding(top = 12.dp)) { Column { PhaseBar(state.phase, state.mediaReady) } }
        }
        AnimatedContent(
            targetState = q,
            contentKey = { it.id },
            transitionSpec = {
                (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300)) { -it / 3 } + fadeOut(tween(300)))
            },
            modifier = Modifier.weight(1f).padding(top = Gap),
            label = "routeQuestion",
        ) { question ->
            val current = question.id == q.id
            Column(Modifier.verticalScroll(rememberScrollState())) {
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
            }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
            if (state.answer != null) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(if (state.answeredCorrectly) R.string.route_correct else R.string.route_wrong),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (state.answeredCorrectly) Correct else Wrong,
                    )
                    PrimaryButton(stringResource(R.string.route_next), onNext)
                }
            }
        }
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
    Row(modifier, verticalAlignment = Alignment.Bottom) {
        AnimatedContent(
            targetState = km,
            transitionSpec = {
                (slideInVertically(tween(300)) { it } + fadeIn(tween(300))) togetherWith
                    (slideOutVertically(tween(300)) { -it } + fadeOut(tween(300)))
            },
            label = "km",
        ) { value ->
            Text(value.toString(), style = MaterialTheme.typography.displayMedium, color = GoldLight)
        }
        Text(
            stringResource(R.string.km_unit),
            style = MaterialTheme.typography.headlineSmall,
            color = Gold,
            modifier = Modifier.padding(start = 6.dp, bottom = 8.dp),
        )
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
            style = MaterialTheme.typography.titleMedium,
            color = Correct,
            modifier = Modifier.padding(start = 12.dp, bottom = 10.dp),
        )
    }
}

@Composable
private fun Streak(streak: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(end = 4.dp)) {
        if (streak >= 10) Icon(painterResource(R.drawable.ic_flame), null, tint = Gold, modifier = Modifier.size(20.dp))
        Text(
            stringResource(R.string.route_streak, streak),
            style = MaterialTheme.typography.labelLarge,
            color = if (streak >= 10) GoldLight else TextSecondary,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}
