package pl.prawko.prestige.ui.exam

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.engine.TimerPhase
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.ui.components.AnswerState
import pl.prawko.prestige.ui.components.ConfirmDialog
import pl.prawko.prestige.ui.components.EmptyText
import pl.prawko.prestige.ui.components.KeepScreenOn
import pl.prawko.prestige.ui.components.MediaView
import pl.prawko.prestige.ui.components.PrefetchEffect
import pl.prawko.prestige.ui.components.PrimaryButton
import pl.prawko.prestige.ui.components.QuestionBody
import pl.prawko.prestige.ui.components.SecondaryButton
import pl.prawko.prestige.ui.components.TimerBar
import pl.prawko.prestige.ui.components.formatTime
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary
import pl.prawko.prestige.ui.theme.Wrong

@Composable
fun ExamScreen(onFinished: (Long) -> Unit, onExit: () -> Unit, vm: ExamViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var confirmLeave by remember { mutableStateOf(false) }

    KeepScreenOn()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { vm.onLeave() }
    LaunchedEffect(state.resultId) { state.resultId?.let(onFinished) }
    LaunchedEffect(state.aborted) { if (state.aborted) onExit() }
    BackHandler(enabled = !state.aborted) { if (state.emptyPool) onExit() else confirmLeave = true }
    PrefetchEffect(state.upcoming)

    ExamContent(
        state = state,
        onClose = { if (state.emptyPool) onExit() else confirmLeave = true },
        onSelect = vm::onSelect,
        onNext = vm::onNext,
        onReady = vm::onReadyPressed,
        onMediaReady = vm::onMediaReady,
        onVideoEnded = vm::onVideoEnded,
        onMediaSkipped = vm::onMediaSkipped,
    )

    if (confirmLeave) {
        ConfirmDialog(
            title = stringResource(R.string.exam_leave_title),
            text = stringResource(R.string.exam_leave_text),
            confirm = stringResource(R.string.exam_leave_confirm),
            dismiss = stringResource(R.string.exam_leave_cancel),
            onConfirm = { confirmLeave = false; vm.onAbort() },
            onDismiss = { confirmLeave = false },
        )
    }
    if (state.askContinue && !confirmLeave) {
        ConfirmDialog(
            title = stringResource(R.string.exam_continue_title),
            text = stringResource(R.string.exam_continue_text),
            confirm = stringResource(R.string.exam_continue),
            dismiss = stringResource(R.string.exam_abort),
            onConfirm = vm::onContinue,
            onDismiss = vm::onAbort,
            dismissOnOutside = false,
        )
    }
}

@Composable
fun ExamContent(
    state: ExamUiState,
    onClose: () -> Unit,
    onSelect: (String) -> Unit,
    onNext: () -> Unit,
    onReady: () -> Unit,
    onMediaReady: () -> Unit,
    onVideoEnded: () -> Unit,
    onMediaSkipped: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = ScreenPadding)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            IconButton(onClick = onClose) {
                Icon(painterResource(R.drawable.ic_close), stringResource(R.string.close), tint = TextSecondary)
            }
            if (state.question != null) {
                Text(
                    stringResource(R.string.question_counter, state.index + 1, state.total),
                    style = MaterialTheme.typography.headlineMedium,
                    color = GoldLight,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                if (state.question != null) {
                    Text(
                        formatTime(state.totalRemainingMs),
                        style = MaterialTheme.typography.titleLarge,
                        color = if (state.totalRemainingMs < 60_000) Wrong else TextPrimary,
                    )
                }
            }
        }
        val q = state.question
        if (q == null) {
            if (state.emptyPool) EmptyText(stringResource(R.string.exam_empty_pool))
            return@Column
        }
        Text(
            "${stringResource(if (q.type == QuestionType.BASIC) R.string.type_basic else R.string.type_specialist)} · " +
                stringResource(R.string.points_short, q.points),
            style = MaterialTheme.typography.labelMedium,
            color = Gold,
            modifier = Modifier.padding(start = 4.dp, bottom = 10.dp),
        )
        PhaseBar(state.phase, state.mediaReady)

        AnimatedContent(
            targetState = q,
            transitionSpec = {
                (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300)) { -it / 3 } + fadeOut(tween(300)))
            },
            contentKey = { it.id },
            modifier = Modifier.weight(1f).padding(top = Gap),
            label = "question",
        ) { question ->
            Column(Modifier.verticalScroll(rememberScrollState())) {
                QuestionBody(
                    question = question,
                    stateOf = { key -> if (state.selected == key && question.id == q.id) AnswerState.Selected else AnswerState.Normal },
                    onAnswer = onSelect,
                    enabled = state.phase != TimerPhase.Finished && !state.askContinue,
                    media = { ExamMedia(question, state, onReady, onMediaReady, onVideoEnded, onMediaSkipped) },
                )
            }
        }

        Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (state.phase is TimerPhase.Reading) SecondaryButton(stringResource(R.string.ready), onReady)
            val last = state.index == state.total - 1
            PrimaryButton(
                text = stringResource(if (last) R.string.finish_exam else R.string.next_question),
                onClick = {
                    if (state.vibration) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onNext()
                },
            )
        }
    }
}

@Composable
private fun ExamMedia(
    question: Question,
    state: ExamUiState,
    onReady: () -> Unit,
    onMediaReady: () -> Unit,
    onVideoEnded: () -> Unit,
    onMediaSkipped: () -> Unit,
) {
    val url = question.mediaUrl ?: return
    val type = question.mediaType ?: return
    val current = state.question?.id == question.id
    val phase = if (current) state.phase else TimerPhase.Idle
    MediaView(
        url = url,
        type = type,
        // Film specjalistyczny leci raz od razu; podstawowy po „Start” albo po 20 s.
        play = phase == TimerPhase.PlayingVideo || (question.type == QuestionType.SPECIALIST && phase is TimerPhase.Answering),
        showStart = phase is TimerPhase.WaitingForVideo,
        onStart = onReady,
        onReady = { if (current) onMediaReady() },
        onEnded = { if (current) onVideoEnded() },
        onSkip = { if (current) onMediaSkipped() },
    )
}

/** Pasek czasu pytania i opis bieżącej fazy. */
@Composable
fun PhaseBar(phase: TimerPhase, mediaReady: Boolean) {
    val progress = (phase as? TimerPhase.Countdown)?.let { it.remainingMs / it.totalMs.toFloat() } ?: 1f
    val danger = (phase as? TimerPhase.Countdown)?.let { it.remainingMs <= 5_000 } ?: false
    TimerBar(progress, danger)
    val seconds = ((phase as? TimerPhase.Countdown)?.remainingMs?.plus(999) ?: 0) / 1000
    val label = when (phase) {
        is TimerPhase.Reading -> stringResource(R.string.phase_reading, seconds.toInt())
        is TimerPhase.WaitingForVideo -> stringResource(R.string.phase_waiting_video, seconds.toInt())
        TimerPhase.PlayingVideo -> stringResource(R.string.phase_playing)
        is TimerPhase.Answering -> stringResource(R.string.phase_answering, seconds.toInt())
        TimerPhase.Idle -> if (!mediaReady) stringResource(R.string.phase_loading) else ""
        TimerPhase.Finished -> ""
    }
    Text(
        label,
        style = MaterialTheme.typography.labelMedium,
        color = if (danger) Wrong else TextSecondary,
        modifier = Modifier.padding(top = 6.dp),
    )
}
