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
import androidx.compose.foundation.layout.size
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
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.engine.TimerPhase
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.ui.components.AnswerState
import pl.prawko.prestige.ui.components.BadgeTone
import pl.prawko.prestige.ui.components.EmptyText
import pl.prawko.prestige.ui.components.GlassBadge
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassButtonStyle
import pl.prawko.prestige.ui.components.GlassDialog
import pl.prawko.prestige.ui.components.GlassIconButton
import pl.prawko.prestige.ui.components.KeepScreenOn
import pl.prawko.prestige.ui.components.MediaView
import pl.prawko.prestige.ui.components.PrefetchEffect
import pl.prawko.prestige.ui.components.QuestionBody
import pl.prawko.prestige.ui.components.TimerBar
import pl.prawko.prestige.ui.components.formatTime
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing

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
        GlassDialog(
            title = stringResource(R.string.exam_leave_title),
            text = stringResource(R.string.exam_leave_text),
            confirm = stringResource(R.string.exam_leave_confirm),
            dismiss = stringResource(R.string.exam_leave_cancel),
            onConfirm = { confirmLeave = false; vm.onAbort() },
            onDismiss = { confirmLeave = false },
            destructive = true,
        )
    }
    if (state.askContinue && !confirmLeave) {
        GlassDialog(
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
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = Spacing.xl, vertical = Spacing.s)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            GlassIconButton(R.drawable.ic_close, stringResource(R.string.close), onClose, style = GlassButtonStyle.Secondary)
            if (state.question != null) {
                Text(stringResource(R.string.question_counter, state.index + 1, state.total), Modifier.weight(1f), style = AppType.numberM)
                // Czas całego egzaminu; w ostatniej minucie na czerwono.
                val color = if (state.totalRemainingMs < 60_000) Palette.Danger else Palette.TextPrimary
                Icon(painterResource(R.drawable.ic_timer), null, Modifier.size(Sizes.IconSmall), tint = color)
                Text(formatTime(state.totalRemainingMs), color = color, style = AppType.title)
            }
        }
        val q = state.question
        if (q == null) {
            if (state.emptyPool) EmptyText(stringResource(R.string.exam_empty_pool))
            return@Column
        }
        Row(Modifier.padding(vertical = Spacing.m), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            GlassBadge(stringResource(if (q.type == QuestionType.BASIC) R.string.type_basic else R.string.type_specialist))
            GlassBadge(stringResource(R.string.points_short, q.points), tone = BadgeTone.Accent)
        }
        PhaseBar(state.phase, state.mediaReady)

        AnimatedContent(
            targetState = q,
            transitionSpec = {
                (slideInHorizontally(tween(300)) { it / 3 } + fadeIn(tween(300))) togetherWith
                    (slideOutHorizontally(tween(300)) { -it / 3 } + fadeOut(tween(300)))
            },
            contentKey = { it.id },
            modifier = Modifier.weight(1f).padding(top = Spacing.l),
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

        Column(Modifier.padding(top = Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            if (state.phase is TimerPhase.Reading) {
                GlassButton(stringResource(R.string.ready), onReady, Modifier.fillMaxWidth(), GlassButtonStyle.Secondary)
            }
            val last = state.index == state.total - 1
            GlassButton(
                text = stringResource(if (last) R.string.finish_exam else R.string.next_question),
                onClick = {
                    if (state.vibration) haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    onNext()
                },
                modifier = Modifier.fillMaxWidth(),
                // Bez zaznaczonej odpowiedzi nie da się przejść dalej.
                enabled = state.selected != null,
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
        Modifier.padding(top = Spacing.s),
        color = if (danger) Palette.Danger else Palette.TextSecondary,
        style = AppType.labelSmall,
    )
}
