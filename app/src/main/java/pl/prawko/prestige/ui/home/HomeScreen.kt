package pl.prawko.prestige.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import pl.prawko.prestige.domain.model.ExamStats
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import pl.prawko.prestige.ui.components.EmptyText
import pl.prawko.prestige.ui.components.GoldCard
import pl.prawko.prestige.ui.components.SectionLabel
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.Surface
import pl.prawko.prestige.ui.theme.SurfaceHigh
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary
import javax.inject.Inject

data class HomeUiState(
    val category: String = "B",
    val stats: ExamStats = ExamStats(0, 0, null),
    val routeRecord: Int = 0,
    val updateRequired: Boolean = false,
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
        ) { st, basic, spec, info ->
            HomeUiState(s.category, st, maxOf(basic, spec), info.minAppVersion > BuildConfig.VERSION_CODE)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())
}

@Composable
fun HomeScreen(onExam: () -> Unit, onRoute: () -> Unit, onSettings: () -> Unit, vm: HomeViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    HomeContent(state, onExam, onRoute, onSettings)
}

@Composable
fun HomeContent(state: HomeUiState, onExam: () -> Unit, onRoute: () -> Unit, onSettings: () -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ScreenPadding, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.home_greeting), style = MaterialTheme.typography.displaySmall, color = TextPrimary)
                Text(stringResource(R.string.home_subtitle, state.category), style = MaterialTheme.typography.labelMedium, color = Gold)
            }
            IconButton(onClick = onSettings) {
                Icon(painterResource(R.drawable.ic_settings), stringResource(R.string.settings), tint = Gold)
            }
        }
        if (state.updateRequired) {
            GoldCard(borderColor = Gold.copy(alpha = 0.6f), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
                Text(stringResource(R.string.update_banner), style = MaterialTheme.typography.bodySmall, color = GoldLight)
            }
        }
        ModeCard(R.drawable.ic_exam, stringResource(R.string.home_exam_title), stringResource(R.string.home_exam_subtitle), onExam)
        ModeCard(R.drawable.ic_road, stringResource(R.string.home_route_title), stringResource(R.string.home_route_subtitle), onRoute)

        SectionLabel(stringResource(R.string.home_stats_title), Modifier.padding(top = 8.dp))
        val s = state.stats
        if (s.examCount == 0 && state.routeRecord == 0) {
            GoldCard(Modifier.fillMaxWidth()) { EmptyText(stringResource(R.string.home_stats_empty)) }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                StatTile(stringResource(R.string.stat_exams), s.examCount.toString(), Modifier.weight(1f))
                StatTile(stringResource(R.string.stat_passed), stringResource(R.string.percent_value, s.passedPercent), Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Gap)) {
                StatTile(
                    stringResource(R.string.stat_last),
                    s.last?.let { "${it.points}/${it.maxPoints}" } ?: "0",
                    Modifier.weight(1f),
                )
                StatTile(stringResource(R.string.stat_route_record), stringResource(R.string.km_value, state.routeRecord), Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun ModeCard(@DrawableRes icon: Int, title: String, subtitle: String, onClick: () -> Unit) {
    GoldCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        borderColor = Gold.copy(alpha = 0.35f),
        background = Brush.linearGradient(listOf(SurfaceHigh, Surface, Gold.copy(alpha = 0.06f))),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(22.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).border(1.dp, Gold.copy(alpha = 0.4f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(icon), null, tint = Gold, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.padding(start = 16.dp)) {
                Text(title, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    GoldCard(modifier, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        Text(value, style = MaterialTheme.typography.headlineLarge, color = GoldLight)
        Text(label, style = MaterialTheme.typography.labelMedium, color = TextSecondary)
    }
}
