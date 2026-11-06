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
import pl.prawko.prestige.domain.model.RoutePool
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.ui.components.CardHeader
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.GlassSegmentedControl
import pl.prawko.prestige.ui.components.GlassSwitchRow
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.ScreenTitle
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Spacing
import javax.inject.Inject

data class PoolInfo(val count: Int = 0, val record: Int = 0, val lapLeft: Int = 0, val lapSize: Int = 0)

data class RouteSetupUiState(
    val pools: Map<RoutePool, PoolInfo> = emptyMap(),
    val selected: RoutePool = RoutePool.BASIC,
    val timer: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class RouteSetupViewModel @Inject constructor(
    private val questions: QuestionRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val selected = MutableStateFlow(RoutePool.BASIC)

    private fun pool(pool: RoutePool, category: String) = combine(
        combine(pool.types.map { questions.count(category, it) }) { it.sum() },
        settings.record(pool, category),
        settings.bagFlow(pool, category),
    ) { count, record, bag ->
        // Okrążenie w trakcie: worek zaczęty, ale jeszcze nie skończony.
        val inProgress = bag != null && bag.index in 1 until bag.ids.size
        PoolInfo(count, record, if (inProgress) bag!!.ids.size - bag.index else 0, bag?.ids?.size ?: 0)
    }

    val state = settings.settings.flatMapLatest { s ->
        combine(
            combine(RoutePool.entries.map { pool(it, s.category) }) { RoutePool.entries.zip(it).toMap() },
            selected,
        ) { pools, sel -> RouteSetupUiState(pools, sel, s.routeTimer) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RouteSetupUiState())

    fun select(pool: RoutePool) { selected.value = pool }
    fun setTimer(enabled: Boolean) { viewModelScope.launch { settings.setRouteTimer(enabled) } }
}

/** Zakładka „Trasa”: wybór puli i licznika czasu. */
@Composable
fun RouteSetupScreen(onStart: (RoutePool, Boolean) -> Unit, vm: RouteSetupViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    RouteSetupContent(state, vm::select, vm::setTimer) { onStart(state.selected, state.timer) }
}

@Composable
fun RouteSetupContent(
    state: RouteSetupUiState,
    onSelect: (RoutePool) -> Unit,
    onTimer: (Boolean) -> Unit,
    onStart: () -> Unit,
) {
    val info = state.pools[state.selected] ?: PoolInfo()
    ScreenColumn {
        ScreenTitle(stringResource(R.string.route_setup_title), Modifier.padding(top = Spacing.xl), small = true)
        GlassSegmentedControl(
            RoutePool.entries.map { stringResource(it.title) },
            selectedIndex = RoutePool.entries.indexOf(state.selected),
            onSelect = { onSelect(RoutePool.entries[it]) },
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

/** Nazwa puli do wyświetlenia. */
val RoutePool.title
    get() = when (this) {
        RoutePool.BASIC -> R.string.type_basic
        RoutePool.SPECIALIST -> R.string.type_specialist
        RoutePool.MIXED -> R.string.pool_mixed
    }
