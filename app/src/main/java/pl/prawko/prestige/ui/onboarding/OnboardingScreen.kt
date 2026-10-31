package pl.prawko.prestige.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import pl.prawko.prestige.BuildConfig
import pl.prawko.prestige.R
import pl.prawko.prestige.data.sync.SyncRepository
import pl.prawko.prestige.data.sync.SyncResult
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassButtonStyle
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Spacing

enum class OnboardingState { Syncing, Offline, Error, Done }

@HiltViewModel
class OnboardingViewModel @javax.inject.Inject constructor(
    private val sync: SyncRepository,
    private val settings: SettingsRepository,
) : ViewModel() {
    private val _state = MutableStateFlow(OnboardingState.Syncing)
    val state = _state.asStateFlow()

    init { retry() }

    fun retry() {
        _state.value = OnboardingState.Syncing
        viewModelScope.launch {
            _state.value = when (sync.sync()) {
                is SyncResult.Updated, SyncResult.UpToDate -> OnboardingState.Done
                SyncResult.Offline -> OnboardingState.Offline
                is SyncResult.Failed -> OnboardingState.Error
            }
        }
    }

    fun useSample() {
        viewModelScope.launch {
            settings.setDebugLocalData(true)
            retry()
        }
    }
}

@Composable
fun OnboardingScreen(onDone: () -> Unit, vm: OnboardingViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state) { if (state == OnboardingState.Done) onDone() }
    OnboardingContent(state, vm::retry, vm::useSample)
}

@Composable
fun OnboardingContent(state: OnboardingState, onRetry: () -> Unit, onUseSample: () -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = Spacing.xxl, vertical = Spacing.l),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.l, Alignment.CenterVertically),
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(140.dp))
        Text(stringResource(R.string.app_name), style = AppType.display, textAlign = TextAlign.Center)
        when (state) {
            OnboardingState.Syncing, OnboardingState.Done -> {
                CircularProgressIndicator(Modifier.size(32.dp), color = Palette.Accent, strokeWidth = 3.dp, trackColor = Palette.SurfaceRaised)
                Text(stringResource(R.string.onboarding_syncing), style = AppType.title)
                Hint(stringResource(R.string.onboarding_syncing_hint))
            }
            OnboardingState.Offline, OnboardingState.Error -> {
                val offline = state == OnboardingState.Offline
                Text(
                    stringResource(if (offline) R.string.onboarding_offline_title else R.string.onboarding_error_title),
                    style = AppType.headline,
                    textAlign = TextAlign.Center,
                )
                Hint(stringResource(if (offline) R.string.onboarding_offline_text else R.string.onboarding_error_text))
                GlassButton(
                    stringResource(R.string.onboarding_retry),
                    onRetry,
                    Modifier.fillMaxWidth().padding(top = Spacing.s),
                    icon = R.drawable.ic_sync,
                )
                if (BuildConfig.DEBUG) {
                    GlassButton(stringResource(R.string.debug_use_sample), onUseSample, Modifier.fillMaxWidth(), GlassButtonStyle.Secondary)
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Palette.TextSecondary, style = AppType.body, textAlign = TextAlign.Center)
}
