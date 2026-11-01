package pl.prawko.prestige.ui.exam

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.ExamResult
import pl.prawko.prestige.domain.model.MediaType
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.model.ReviewItem
import pl.prawko.prestige.domain.repository.StatsRepository
import pl.prawko.prestige.ui.components.AnswerState
import pl.prawko.prestige.ui.components.EmptyText
import pl.prawko.prestige.ui.components.ExplanationCard
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassButtonStyle
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.GlassSegmentedControl
import pl.prawko.prestige.ui.components.MediaView
import pl.prawko.prestige.ui.components.QuestionBody
import pl.prawko.prestige.ui.components.ResultRing
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.StatCell
import pl.prawko.prestige.ui.components.StatRow
import pl.prawko.prestige.ui.components.TopBar
import pl.prawko.prestige.ui.components.formatTime
import pl.prawko.prestige.ui.theme.Alphas
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing
import javax.inject.Inject

data class ResultUiState(val result: ExamResult? = null, val review: List<ReviewItem> = emptyList())

/** Wspólny dla ekranu wyniku i przeglądu (obie trasy mają argument resultId). */
@HiltViewModel
class ExamResultViewModel @Inject constructor(savedState: SavedStateHandle, stats: StatsRepository) : ViewModel() {
    private val _state = MutableStateFlow(ResultUiState())
    val state = _state.asStateFlow()

    init {
        val id = checkNotNull(savedState.get<Long>("resultId"))
        viewModelScope.launch { _state.value = ResultUiState(stats.result(id), stats.review(id)) }
    }
}

@Composable
fun ExamResultScreen(onReview: () -> Unit, onNewExam: () -> Unit, onHome: () -> Unit, vm: ExamResultViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    BackHandler(onBack = onHome)
    val result = state.result ?: return
    ExamResultContent(result, onReview, onNewExam, onHome)
}

@Composable
fun ExamResultContent(result: ExamResult, onReview: () -> Unit, onNewExam: () -> Unit, onHome: () -> Unit) {
    ScreenColumn(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            stringResource(if (result.passed) R.string.result_passed else R.string.result_failed),
            Modifier.padding(top = Spacing.xl),
            style = AppType.display,
        )
        Text(
            stringResource(R.string.result_subtitle, stringResource(result.variant.title), result.category),
            color = Palette.TextSecondary,
            style = AppType.body,
        )
        ResultRing(result.points, result.maxPoints, result.passed, Modifier.padding(vertical = Spacing.l))
        GlassCard(Modifier.fillMaxWidth()) {
            StatRow {
                StatCell(stringResource(R.string.points_of, result.points, result.maxPoints), stringResource(R.string.result_points), Modifier.weight(1.3f))
                StatCell(formatTime(result.durationSeconds * 1000L), stringResource(R.string.result_time), Modifier.weight(1f))
                StatCell(result.wrongCount.toString(), stringResource(R.string.result_errors), Modifier.weight(1f))
            }
        }
        Column(Modifier.fillMaxWidth().padding(top = Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            GlassButton(stringResource(R.string.result_review), onReview, Modifier.fillMaxWidth())
            GlassButton(stringResource(R.string.result_new_exam), onNewExam, Modifier.fillMaxWidth(), GlassButtonStyle.Secondary)
            GlassButton(stringResource(R.string.go_home), onHome, Modifier.fillMaxWidth(), GlassButtonStyle.Ghost)
        }
    }
}

@Composable
fun ExamReviewScreen(onBack: () -> Unit, vm: ExamResultViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var onlyWrong by remember { mutableStateOf(false) }
    var opened by remember { mutableStateOf<Int?>(null) }
    BackHandler { if (opened != null) opened = null else onBack() }

    val item = opened?.let { state.review.getOrNull(it) }
    if (item != null) {
        ReviewDetail(item, opened!! + 1, onBack = { opened = null })
    } else {
        ReviewList(state.review, onlyWrong, { onlyWrong = it }, { opened = it }, onBack)
    }
}

@Composable
private fun ReviewList(
    items: List<ReviewItem>,
    onlyWrong: Boolean,
    onFilter: (Boolean) -> Unit,
    onOpen: (Int) -> Unit,
    onBack: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = Spacing.xl).padding(top = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        TopBar(stringResource(R.string.review_title), onBack)
        GlassSegmentedControl(
            listOf(stringResource(R.string.review_all), stringResource(R.string.review_wrong)),
            selectedIndex = if (onlyWrong) 1 else 0,
            onSelect = { onFilter(it == 1) },
        )
        val shown = items.withIndex().filter { !onlyWrong || !it.value.isCorrect }
        if (shown.isEmpty()) EmptyText(stringResource(R.string.review_empty))
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + Spacing.xxl
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.m), contentPadding = PaddingValues(bottom = bottom)) {
            items(shown, key = { it.index }) { (index, item) ->
                GlassCard(Modifier.fillMaxWidth(), onClick = { onOpen(index) }, contentPadding = PaddingValues(Spacing.l)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        NumberBadge(index + 1, item.isCorrect)
                        Text(
                            item.question.text,
                            Modifier.weight(1f),
                            style = AppType.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(stringResource(R.string.points_short, item.question.points), color = Palette.TextTertiary, style = AppType.labelSmall)
                    }
                }
            }
        }
    }
}

/** Numer pytania w kółku: zielonym przy dobrej odpowiedzi, czerwonym przy złej. */
@Composable
private fun NumberBadge(number: Int, correct: Boolean) {
    val tone = if (correct) Palette.Success else Palette.Danger
    Box(
        Modifier.size(Sizes.NumberBadge).clip(CircleShape).background(tone.copy(alpha = Alphas.ACCENT_WASH)),
        contentAlignment = Alignment.Center,
    ) { Text("$number", color = tone, style = AppType.label, textAlign = TextAlign.Center) }
}

@Composable
private fun ReviewDetail(item: ReviewItem, number: Int, onBack: () -> Unit) {
    val q = item.question
    var playing by remember(q.id) { mutableStateOf(false) }
    ScreenColumn {
        TopBar(stringResource(R.string.review_question, number), onBack)
        QuestionBody(
            question = q,
            stateOf = { key ->
                when {
                    key == q.correct -> AnswerState.Correct
                    key == item.given -> AnswerState.Wrong
                    else -> AnswerState.Normal
                }
            },
            onAnswer = {},
            enabled = false,
            media = {
                // W przeglądzie film można odtwarzać wielokrotnie.
                MediaView(
                    url = q.mediaUrl.orEmpty(),
                    type = q.mediaType ?: MediaType.IMAGE,
                    play = playing,
                    showStart = !playing,
                    onStart = { playing = true },
                    onEnded = { playing = false },
                )
            },
        )
        val given = when (item.given) {
            null -> stringResource(R.string.review_no_answer)
            "T" -> stringResource(R.string.answer_yes)
            "N" -> stringResource(R.string.answer_no)
            else -> item.given
        }
        GlassCard(Modifier.fillMaxWidth()) {
            Text(
                stringResource(R.string.review_your_answer, given),
                color = if (item.isCorrect) Palette.Success else Palette.Danger,
                style = AppType.title,
            )
            if (q.type == QuestionType.BASIC || !item.isCorrect) {
                val correct = when (q.correct) {
                    "T" -> stringResource(R.string.answer_yes)
                    "N" -> stringResource(R.string.answer_no)
                    else -> q.correct
                }
                Text(stringResource(R.string.review_correct_answer, correct), color = Palette.TextSecondary, style = AppType.body)
            }
        }
        q.explanation?.let { ExplanationCard(it) }
    }
}
