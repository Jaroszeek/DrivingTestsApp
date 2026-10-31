package pl.prawko.prestige.ui.onboarding

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import pl.prawko.prestige.ui.components.PrimaryButton
import pl.prawko.prestige.ui.components.SecondaryButton
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary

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
        Modifier.fillMaxSize().systemBarsPadding().padding(ScreenPadding),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Image(painterResource(R.drawable.ic_launcher_foreground), null, Modifier.size(140.dp))
        Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall, color = TextPrimary)
        when (state) {
            OnboardingState.Syncing, OnboardingState.Done -> {
                CircularProgressIndicator(color = Gold, strokeWidth = 2.dp, modifier = Modifier.size(36.dp))
                Text(stringResource(R.string.onboarding_syncing), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                Hint(stringResource(R.string.onboarding_syncing_hint))
            }
            OnboardingState.Offline, OnboardingState.Error -> {
                val offline = state == OnboardingState.Offline
                Text(
                    stringResource(if (offline) R.string.onboarding_offline_title else R.string.onboarding_error_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary,
                )
                Hint(stringResource(if (offline) R.string.onboarding_offline_text else R.string.onboarding_error_text))
                PrimaryButton(stringResource(R.string.onboarding_retry), onRetry, Modifier.padding(top = 8.dp))
                if (BuildConfig.DEBUG) SecondaryButton(stringResource(R.string.debug_use_sample), onUseSample)
            }
        }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, textAlign = TextAlign.Center)
}
