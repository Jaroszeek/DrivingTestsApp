package pl.prawko.prestige.ui.exam

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.background
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import pl.prawko.prestige.ui.components.GoldCard
import pl.prawko.prestige.ui.components.MediaView
import pl.prawko.prestige.ui.components.PrimaryButton
import pl.prawko.prestige.ui.components.QuestionBody
import pl.prawko.prestige.ui.components.ScoreRing
import pl.prawko.prestige.ui.components.ScreenHeader
import pl.prawko.prestige.ui.components.SecondaryButton
import pl.prawko.prestige.ui.components.formatTime
import pl.prawko.prestige.ui.theme.Correct
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary
import pl.prawko.prestige.ui.theme.Wrong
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
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        Spacer(Modifier.height(12.dp))
        ScoreRing(result.points, result.maxPoints, result.passed)
        Text(
            stringResource(if (result.passed) R.string.result_passed else R.string.result_failed),
            style = MaterialTheme.typography.displayMedium,
            color = if (result.passed) GoldLight else Wrong,
        )
        GoldCard(Modifier.fillMaxWidth()) {
            ResultRow(stringResource(R.string.result_points), stringResource(R.string.points_of, result.points, result.maxPoints))
            ResultRow(stringResource(R.string.result_time), formatTime(result.durationSeconds * 1000L))
            ResultRow(stringResource(R.string.result_errors), result.wrongCount.toString())
        }
        Spacer(Modifier.height(4.dp))
        PrimaryButton(stringResource(R.string.result_review), onReview)
        SecondaryButton(stringResource(R.string.result_new_exam), onNewExam)
        SecondaryButton(stringResource(R.string.go_home), onHome)
    }
}

@Composable
private fun ResultRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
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
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = ScreenPadding)) {
        ScreenHeader(stringResource(R.string.review_title), onBack)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
            for ((value, label) in listOf(false to R.string.review_all, true to R.string.review_wrong)) {
                FilterChip(
                    selected = onlyWrong == value,
                    onClick = { onFilter(value) },
                    label = { Text(stringResource(label)) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = Gold.copy(alpha = 0.18f),
                        selectedLabelColor = GoldLight,
                        labelColor = TextSecondary,
                    ),
                )
            }
        }
        val shown = items.withIndex().filter { !onlyWrong || !it.value.isCorrect }
        if (shown.isEmpty()) EmptyText(stringResource(R.string.review_empty))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(shown, key = { _, it -> it.index }) { _, (index, item) ->
                GoldCard(
                    Modifier.fillMaxWidth(),
                    onClick = { onOpen(index) },
                    contentPadding = PaddingValues(16.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Spacer(Modifier.size(10.dp).clip(CircleShape).background(if (item.isCorrect) Correct else Wrong))
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.headlineSmall,
                            color = GoldLight,
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                        Text(
                            item.question.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            stringResource(R.string.points_short, item.question.points),
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewDetail(item: ReviewItem, number: Int, onBack: () -> Unit) {
    val q = item.question
    var playing by remember(q.id) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        ScreenHeader(stringResource(R.string.review_question, number), onBack)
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
        Text(
            stringResource(R.string.review_your_answer, given),
            style = MaterialTheme.typography.titleMedium,
            color = if (item.isCorrect) Correct else Wrong,
        )
        if (q.type == QuestionType.BASIC || !item.isCorrect) {
            val correct = when (q.correct) {
                "T" -> stringResource(R.string.answer_yes)
                "N" -> stringResource(R.string.answer_no)
                else -> q.correct
            }
            Text(stringResource(R.string.review_correct_answer, correct), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Spacer(Modifier.height(24.dp))
    }
}
