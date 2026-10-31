package pl.prawko.prestige.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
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
import pl.prawko.prestige.BuildConfig
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamStats
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import pl.prawko.prestige.ui.components.ButtonRow
import pl.prawko.prestige.ui.components.CardHeader
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassButtonStyle
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.GlassIconButton
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.ScreenTitle
import pl.prawko.prestige.ui.components.StatCell
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.PrestigeTheme
import pl.prawko.prestige.ui.theme.Spacing
import java.time.LocalTime
import javax.inject.Inject

data class HomeUiState(
    val category: String = "B",
    val stats: ExamStats = ExamStats(0, 0, null),
    val routeRecord: Int = 0,
    val updateRequired: Boolean = false,
    val config: ExamConfig = ExamConfig.DEFAULT,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    settings: SettingsRepository,
    stats: StatsRepository,
    questions: QuestionRepository,
) : ViewModel() {
    val state = settings.settings.flatMapLatest { s ->
        combine(
            stats.stats(),
            settings.record(QuestionType.BASIC, s.category),
            settings.record(QuestionType.SPECIALIST, s.category),
            questions.dataInfo(),
            questions.examConfig(),
        ) { st, basic, spec, info, config ->
            HomeUiState(s.category, st, maxOf(basic, spec), info.minAppVersion > BuildConfig.VERSION_CODE, config)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())
}

@Composable
fun HomeScreen(
    onExam: (ExamVariant) -> Unit,
    onExamSetup: () -> Unit,
    onRoute: () -> Unit,
    onSettings: () -> Unit,
    vm: HomeViewModel = hiltViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    HomeContent(state, onExam, onExamSetup, onRoute, onSettings)
}

@Composable
fun HomeContent(
    state: HomeUiState,
    onExam: (ExamVariant) -> Unit,
    onExamSetup: () -> Unit,
    onRoute: () -> Unit,
    onSettings: () -> Unit,
) {
    ScreenColumn {
        // Powitanie zależne od pory dnia, jak w GymTrackerze.
        val evening = remember { LocalTime.now().hour !in 5..17 }
        Row(Modifier.padding(top = Spacing.xl), verticalAlignment = Alignment.Top) {
            ScreenTitle(
                stringResource(if (evening) R.string.home_greeting_evening else R.string.home_greeting_day),
                Modifier.weight(1f),
                subtitle = stringResource(R.string.home_subtitle, state.category),
            )
            GlassIconButton(R.drawable.ic_settings, stringResource(R.string.settings), onSettings)
        }
        if (state.updateRequired) {
            GlassCard(Modifier.fillMaxWidth()) {
                CardHeader(R.drawable.ic_sync, stringResource(R.string.update_title))
                Hint(stringResource(R.string.update_banner))
            }
        }
        ExamCard(state.config, onExam, onExamSetup)
        RouteCard(state.routeRecord, onRoute)
        StatsCard(state.stats)
    }
}

@Composable
private fun ExamCard(config: ExamConfig, onExam: (ExamVariant) -> Unit, onExamSetup: () -> Unit) {
    val full = config.variant(ExamVariant.FULL)
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(R.drawable.ic_exam, stringResource(R.string.home_exam_title))
        Text(stringResource(R.string.variant_full), style = AppType.headline)
        Text(
            stringResource(
                R.string.home_exam_meta,
                pluralStringResource(R.plurals.questions, full.questionCount, full.questionCount),
                config.totalTimeSeconds / 60,
                full.passPoints,
            ),
            color = Palette.TextSecondary,
            style = AppType.label,
        )
        ButtonRow {
            GlassButton(stringResource(R.string.start), { onExam(ExamVariant.FULL) }, icon = R.drawable.ic_play_arrow)
            GlassButton(stringResource(R.string.home_exam_other), onExamSetup, style = GlassButtonStyle.Secondary)
        }
    }
}

@Composable
private fun RouteCard(record: Int, onRoute: () -> Unit) {
    GlassCard(Modifier.fillMaxWidth(), onClick = onRoute) {
        CardHeader(R.drawable.ic_road, stringResource(R.string.home_route_title))
        // Liczba i jednostka na wspólnej linii bazowej.
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text("$record", Modifier.alignByBaseline(), color = Palette.Accent, style = AppType.numberXL)
            Text(stringResource(R.string.km_unit), Modifier.alignByBaseline(), style = AppType.title)
        }
        Hint(stringResource(if (record > 0) R.string.home_route_record else R.string.home_route_subtitle))
        ButtonRow { GlassButton(stringResource(R.string.route_start), onRoute, icon = R.drawable.ic_play_arrow) }
    }
}

@Composable
private fun StatsCard(stats: ExamStats) {
    GlassCard(Modifier.fillMaxWidth()) {
        CardHeader(R.drawable.ic_trophy, stringResource(R.string.home_stats_title))
        if (stats.examCount == 0) {
            Hint(stringResource(R.string.home_stats_empty))
        } else {
            Row(Modifier.padding(top = Spacing.xs), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                StatCell(stats.examCount.toString(), stringResource(R.string.stat_exams), Modifier.weight(1f))
                StatCell(stringResource(R.string.percent_value, stats.passedPercent), stringResource(R.string.stat_passed), Modifier.weight(1f))
                StatCell(
                    stats.last?.let { stringResource(R.string.points_of, it.points, it.maxPoints) } ?: "",
                    stringResource(R.string.stat_last),
                    Modifier.weight(1.3f),
                )
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Palette.TextSecondary, style = AppType.bodySmall)
}

@Preview(widthDp = 380, heightDp = 860)
@Composable
private fun HomePreview() = PrestigeTheme {
    Column {
        HomeContent(HomeUiState(stats = ExamStats(12, 9, null), routeRecord = 42), {}, {}, {}, {})
    }
}
