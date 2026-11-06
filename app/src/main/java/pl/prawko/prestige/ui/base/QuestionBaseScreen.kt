package pl.prawko.prestige.ui.base

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.MediaType
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.ui.components.AnswerState
import pl.prawko.prestige.ui.components.EmptyText
import pl.prawko.prestige.ui.components.ExplanationCard
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.GlassSearchField
import pl.prawko.prestige.ui.components.GlassSegmentedControl
import pl.prawko.prestige.ui.components.LocalNavBarClearance
import pl.prawko.prestige.ui.components.MediaView
import pl.prawko.prestige.ui.components.QuestionBody
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.ScreenTitle
import pl.prawko.prestige.ui.components.TopBar
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Spacing
import javax.inject.Inject

data class BaseUiState(
    val loading: Boolean = true,
    val questions: List<Question> = emptyList(),
    /** null = wszystkie rodzaje pytań. */
    val filter: QuestionType? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class QuestionBaseViewModel @Inject constructor(
    questions: QuestionRepository,
    settings: SettingsRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow<QuestionType?>(null)
    private val all = settings.settings.map { it.category }.distinctUntilChanged()
        .mapLatest { category -> questions.questions(category).sortedBy { it.id } }

    val state = combine(all, query, filter) { list, q, f ->
        BaseUiState(loading = false, questions = list.filter { (f == null || it.type == f) && it.matches(q) }, filter = f)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), BaseUiState())

    fun search(text: String) { query.value = text }
    fun filter(type: QuestionType?) { filter.value = type }
}

/** Szukamy po numerze pytania albo w treści pytania i odpowiedzi. */
internal fun Question.matches(query: String): Boolean {
    val q = query.trim()
    if (q.isEmpty()) return true
    return id.toString() == q ||
        text.contains(q, ignoreCase = true) ||
        answers.orEmpty().values.any { it.contains(q, ignoreCase = true) }
}

private val Filters = listOf(null, QuestionType.BASIC, QuestionType.SPECIALIST)

/** Zakładka „Baza”: wszystkie pytania kategorii z wyszukiwaniem. */
@Composable
fun QuestionBaseScreen(onOpen: (Int) -> Unit, vm: QuestionBaseViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    // Tekst pola trzymamy tutaj: pole tekstowe musi dostawać zmiany od razu, bez opóźnienia z Flow.
    var query by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(query) { vm.search(query) }
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = Spacing.xl).padding(top = Spacing.l),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        ScreenTitle(
            stringResource(R.string.base_title),
            Modifier.padding(top = Spacing.xl),
            subtitle = if (state.loading) null else pluralStringResource(R.plurals.questions, state.questions.size, state.questions.size),
            small = true,
        )
        GlassSearchField(query, { query = it }, stringResource(R.string.base_search))
        GlassSegmentedControl(
            listOf(stringResource(R.string.base_filter_all), stringResource(R.string.type_basic), stringResource(R.string.type_specialist)),
            selectedIndex = Filters.indexOf(state.filter),
            onSelect = { vm.filter(Filters[it]) },
        )
        if (!state.loading && state.questions.isEmpty()) EmptyText(stringResource(R.string.base_empty))
        val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + LocalNavBarClearance.current + Spacing.l
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.m), contentPadding = PaddingValues(bottom = bottom)) {
            items(state.questions, key = { it.id }) { q ->
                GlassCard(Modifier.fillMaxWidth(), onClick = { onOpen(q.id) }, contentPadding = PaddingValues(Spacing.l)) {
                    Text(q.text, style = AppType.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(R.string.base_item_meta, q.id, stringResource(R.string.points_short, q.points)),
                        color = Palette.TextTertiary,
                        style = AppType.labelSmall,
                    )
                }
            }
        }
    }
}

@HiltViewModel
class QuestionDetailViewModel @Inject constructor(savedState: SavedStateHandle, questions: QuestionRepository) : ViewModel() {
    private val _question = MutableStateFlow<Question?>(null)
    val question = _question.asStateFlow()

    init {
        // Argument trasy Screen.QuestionDetail.
        val id = checkNotNull(savedState.get<Int>("id"))
        viewModelScope.launch { _question.value = questions.byIds(listOf(id)).firstOrNull() }
    }
}

/** Jedno pytanie z bazy: media, od razu podświetlona poprawna odpowiedź i wyjaśnienie. */
@Composable
fun QuestionDetailScreen(onBack: () -> Unit, vm: QuestionDetailViewModel = hiltViewModel()) {
    val loaded by vm.question.collectAsStateWithLifecycle()
    val q = loaded ?: return
    var playing by remember(q.id) { mutableStateOf(false) }
    ScreenColumn {
        TopBar(stringResource(R.string.base_question_title, q.id), onBack)
        QuestionBody(
            question = q,
            stateOf = { key -> if (key == q.correct) AnswerState.Correct else AnswerState.Normal },
            onAnswer = {},
            enabled = false,
            media = {
                // Jak w przeglądzie egzaminu: film można puszczać wielokrotnie.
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
        q.explanation?.let { ExplanationCard(it) }
    }
}
