package pl.prawko.prestige.ui.route

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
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
import pl.prawko.prestige.ui.components.GoldCard
import pl.prawko.prestige.ui.components.PrimaryButton
import pl.prawko.prestige.ui.components.ScreenHeader
import pl.prawko.prestige.ui.theme.Background
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.SurfaceHigh
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary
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
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        ScreenHeader(stringResource(R.string.route_setup_title), onBack)
        for (type in QuestionType.entries) {
            val info = state.pools[type] ?: PoolInfo()
            val selected = state.selected == type
            GoldCard(
                Modifier.fillMaxWidth(),
                onClick = { onSelect(type) },
                borderColor = if (selected) Gold else Gold.copy(alpha = 0.2f),
                borderWidth = if (selected) 1.5.dp else 1.dp,
            ) {
                Text(
                    stringResource(if (type == QuestionType.BASIC) R.string.type_basic else R.string.type_specialist),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if (selected) GoldLight else TextPrimary,
                )
                Text(stringResource(R.string.route_pool_count, info.count), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Text(stringResource(R.string.route_record, info.record), style = MaterialTheme.typography.labelMedium, color = Gold)
                if (info.lapLeft > 0) {
                    Text(
                        stringResource(R.string.route_lap_left, info.lapLeft, info.lapSize),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        GoldCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.route_timer), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(stringResource(R.string.route_timer_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Switch(checked = state.timer, onCheckedChange = onTimer, colors = goldSwitch())
            }
        }
        Spacer(Modifier.padding(4.dp))
        PrimaryButton(
            stringResource(R.string.route_start),
            onStart,
            enabled = (state.pools[state.selected]?.count ?: 0) > 0,
            modifier = Modifier.padding(bottom = 16.dp),
        )
    }
}

@Composable
fun goldSwitch() = SwitchDefaults.colors(
    checkedThumbColor = Background,
    checkedTrackColor = Gold,
    uncheckedThumbColor = TextSecondary,
    uncheckedTrackColor = SurfaceHigh,
    uncheckedBorderColor = Gold.copy(alpha = 0.25f),
)
