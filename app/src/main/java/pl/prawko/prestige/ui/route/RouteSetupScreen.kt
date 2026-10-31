package pl.prawko.prestige.ui.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import pl.prawko.prestige.R
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.ui.components.CardHeader
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.GlassSegmentedControl
import pl.prawko.prestige.ui.components.GlassSwitchRow
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.TopBar
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Spacing
import javax.inject.Inject

data class PoolInfo(val count: Int = 0, val record: Int = 0, val lapLeft: Int = 0, val lapSize: Int = 0)

data class RouteSetupUiState(
    val pools: Map<QuestionType, PoolInfo> = emptyMap(),
    val selected: QuestionType = QuestionType.BASIC,
    val timer: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RouteSetupViewModel @Inject constructor(
    private val questions: QuestionRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val selected = MutableStateFlow(QuestionType.BASIC)

    private fun pool(type: QuestionType, category: String) = combine(
        questions.count(category, type),
        settings.record(type, category),
        settings.bagFlow(type, category),
    ) { count, record, bag ->
        // Okrążenie w trakcie: worek zaczęty, ale jeszcze nie skończony.
        val inProgress = bag != null && bag.index in 1 until bag.ids.size
        PoolInfo(count, record, if (inProgress) bag!!.ids.size - bag.index else 0, bag?.ids?.size ?: 0)
    }

    val state = settings.settings.flatMapLatest { s ->
        combine(pool(QuestionType.BASIC, s.category), pool(QuestionType.SPECIALIST, s.category), selected) { basic, spec, sel ->
            RouteSetupUiState(mapOf(QuestionType.BASIC to basic, QuestionType.SPECIALIST to spec), sel, s.routeTimer)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RouteSetupUiState())

    fun select(type: QuestionType) { selected.value = type }
    fun setTimer(enabled: Boolean) { viewModelScope.launch { settings.setRouteTimer(enabled) } }
}

@Composable
fun RouteSetupScreen(onBack: () -> Unit, onStart: (QuestionType, Boolean) -> Unit, vm: RouteSetupViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    RouteSetupContent(state, onBack, vm::select, vm::setTimer) { onStart(state.selected, state.timer) }
}

@Composable
fun RouteSetupContent(
    state: RouteSetupUiState,
    onBack: () -> Unit,
    onSelect: (QuestionType) -> Unit,
    onTimer: (Boolean) -> Unit,
    onStart: () -> Unit,
) {
    val info = state.pools[state.selected] ?: PoolInfo()
    ScreenColumn {
        TopBar(stringResource(R.string.route_setup_title), onBack)
        GlassSegmentedControl(
            listOf(stringResource(R.string.type_basic), stringResource(R.string.type_specialist)),
            selectedIndex = QuestionType.entries.indexOf(state.selected),
            onSelect = { onSelect(QuestionType.entries[it]) },
        )
        GlassCard(Modifier.fillMaxWidth()) {
            CardHeader(R.drawable.ic_trophy, stringResource(R.string.route_summary_record))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                Text("${info.record}", Modifier.alignByBaseline(), color = Palette.Accent, style = AppType.numberXL)
                Text(stringResource(R.string.km_unit), Modifier.alignByBaseline(), style = AppType.title)
            }
            Text(stringResource(R.string.route_pool_count, pluralStringResource(R.plurals.questions, info.count, info.count)), color = Palette.TextSecondary, style = AppType.bodySmall)
            if (info.lapLeft > 0) {
                Text(stringResource(R.string.route_lap_left, info.lapLeft, info.lapSize), color = Palette.TextSecondary, style = AppType.bodySmall)
            }
        }
        GlassCard(Modifier.fillMaxWidth()) {
            GlassSwitchRow(stringResource(R.string.route_timer), state.timer, onTimer, text = stringResource(R.string.route_timer_hint))
        }
        GlassButton(
            stringResource(R.string.route_start),
            onStart,
            Modifier.fillMaxWidth().padding(top = Spacing.s),
            icon = R.drawable.ic_play_arrow,
            enabled = info.count > 0,
        )
    }
}
