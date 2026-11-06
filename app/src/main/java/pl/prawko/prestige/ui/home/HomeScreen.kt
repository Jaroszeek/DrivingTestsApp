package pl.prawko.prestige.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.ExamStats
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.model.RoutePool
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import pl.prawko.prestige.ui.base.QuestionBaseScreen
import pl.prawko.prestige.ui.components.CardHeader
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.GlassIconButton
import pl.prawko.prestige.ui.components.GlassNavBar
import pl.prawko.prestige.ui.components.GlassNavItem
import pl.prawko.prestige.ui.components.GlassProgressRing
import pl.prawko.prestige.ui.components.LocalNavBarClearance
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.ScreenTitle
import pl.prawko.prestige.ui.components.StatCell
import pl.prawko.prestige.ui.components.StatRow
import pl.prawko.prestige.ui.exam.ExamSetupScreen
import pl.prawko.prestige.ui.route.RouteSetupScreen
import pl.prawko.prestige.ui.route.title
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.PrestigeTheme
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing
import javax.inject.Inject

private val Tabs = listOf(
    GlassNavItem(R.string.nav_exam, R.drawable.ic_exam),
    GlassNavItem(R.string.nav_route, R.drawable.ic_road),
    GlassNavItem(R.string.nav_stats, R.drawable.ic_monitoring),
    GlassNavItem(R.string.nav_base, R.drawable.ic_menu_book),
)

/** Ekran główny: cztery zakładki pod pływającym paskiem nawigacji. */
@Composable
fun HomeScreen(
    onExam: (ExamVariant) -> Unit,
    onRoute: (RoutePool, Boolean) -> Unit,
    onSettings: () -> Unit,
    onQuestion: (Int) -> Unit,
) {
    // Wybrana zakładka przetrwa wejście w egzamin albo trasę i powrót.
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // „Wstecz” na innej zakładce wraca najpierw do egzaminu, dopiero potem zamyka aplikację.
    BackHandler(enabled = tab != 0) { tab = 0 }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalNavBarClearance provides Sizes.NavBarHeight + Sizes.NavBarGap * 2) {
            Crossfade(tab, label = "tab") { t ->
                when (t) {
                    0 -> ExamSetupScreen(onExam)
                    1 -> RouteSetupScreen(onRoute)
                    2 -> StatsScreen(onSettings)
                    else -> QuestionBaseScreen(onQuestion)
                }
            }
        }
        GlassNavBar(Tabs, tab, { tab = it }, Modifier.align(Alignment.BottomCenter))
    }
}

data class StatsUiState(
    val category: String = "B",
    val exams: ExamStats = ExamStats(0, 0, null),
    /** Pytania z dobrą ostatnią odpowiedzią i wszystkie pytania kategorii. */
    val passed: Int = 0,
    val total: Int = 0,
    val records: Map<RoutePool, Int> = emptyMap(),
) {
    val passedPercent get() = if (total == 0) 0 else passed * 100 / total
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StatsViewModel @Inject constructor(
    settings: SettingsRepository,
    stats: StatsRepository,
    questions: QuestionRepository,
) : ViewModel() {
    val state = settings.settings.flatMapLatest { s ->
        combine(
            stats.stats(),
            stats.passedCount(s.category),
            combine(QuestionType.entries.map { questions.count(s.category, it) }) { it.sum() },
            combine(RoutePool.entries.map { settings.record(it, s.category) }) { RoutePool.entries.zip(it).toMap() },
        ) { exams, passed, total, records -> StatsUiState(s.category, exams, passed, total, records) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())
}

/** Zakładka „Statystyki”, z ustawieniami pod ikoną w rogu. */
@Composable
fun StatsScreen(onSettings: () -> Unit, vm: StatsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    StatsContent(state, onSettings)
}

@Composable
fun StatsContent(state: StatsUiState, onSettings: () -> Unit) {
    ScreenColumn {
        Row(Modifier.padding(top = Spacing.xl), verticalAlignment = Alignment.Top) {
            ScreenTitle(
                stringResource(R.string.stats_title),
                Modifier.weight(1f),
                subtitle = stringResource(R.string.home_subtitle, state.category),
                small = true,
            )
            GlassIconButton(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
        }
        PassedCard(state)
        ExamsCard(state.exams)
        GlassCard(Modifier.fillMaxWidth()) {
            CardHeader(R.drawable.ic_road, stringResource(R.string.stats_records_title))
            StatRow {
                for (pool in RoutePool.entries) {
                    StatCell(stringResource(R.string.km_value, state.records[pool] ?: 0), stringResource(pool.title), Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun PassedCard(state: StatsUiState) {
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(R.drawable.ic_check, stringResource(R.string.stats_passed_title))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.l)) {
            GlassProgressRing(state.passedPercent / 100f, Modifier.size(Sizes.SmallRing), strokeWidth = Sizes.SmallRingStroke) {
                Text(stringResource(R.string.percent_value, state.passedPercent), style = AppType.label)
            }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                // Liczba i „z 2135” na wspólnej linii bazowej.
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Text("${state.passed}", Modifier.alignByBaseline(), color = Palette.Accent, style = AppType.numberXL)
                    Text(stringResource(R.string.stats_passed_of, state.total), Modifier.alignByBaseline(), style = AppType.title)
                }
                Text(stringResource(R.string.stats_passed_hint), color = Palette.TextSecondary, style = AppType.bodySmall)
            }
        }
    }
}

@Composable
private fun ExamsCard(exams: ExamStats) {
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(R.drawable.ic_trophy, stringResource(R.string.stats_exams_title))
        if (exams.examCount == 0) {
            Text(stringResource(R.string.home_stats_empty), color = Palette.TextSecondary, style = AppType.bodySmall)
        } else {
            StatRow {
                StatCell(exams.examCount.toString(), stringResource(R.string.stat_exams), Modifier.weight(1f))
                StatCell(stringResource(R.string.percent_value, exams.passedPercent), stringResource(R.string.stat_passed), Modifier.weight(1f))
                StatCell(
                    exams.last?.let { stringResource(R.string.points_of, it.points, it.maxPoints) } ?: "",
                    stringResource(R.string.stat_last),
                    Modifier.weight(1.3f),
                )
            }
        }
    }
}

@Preview(widthDp = 380, heightDp = 860)
@Composable
private fun StatsPreview() = PrestigeTheme {
    StatsContent(
        StatsUiState(exams = ExamStats(12, 9, null), passed = 812, total = 2135, records = mapOf(RoutePool.BASIC to 42)),
        onSettings = {},
    )
}
