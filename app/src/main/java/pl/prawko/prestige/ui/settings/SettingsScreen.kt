package pl.prawko.prestige.ui.settings

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.work.WorkInfo
import androidx.work.WorkManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.prawko.prestige.BuildConfig
import pl.prawko.prestige.R
import pl.prawko.prestige.data.media.MediaCache
import pl.prawko.prestige.data.media.OfflineWorker
import pl.prawko.prestige.data.sync.SyncRepository
import pl.prawko.prestige.data.sync.SyncResult
import pl.prawko.prestige.domain.model.AppSettings
import pl.prawko.prestige.domain.model.DataInfo
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import pl.prawko.prestige.ui.components.ConfirmDialog
import pl.prawko.prestige.ui.components.GoldCard
import pl.prawko.prestige.ui.components.ScreenHeader
import pl.prawko.prestige.ui.components.SectionLabel
import pl.prawko.prestige.ui.route.goldSwitch
import pl.prawko.prestige.ui.theme.Gap
import pl.prawko.prestige.ui.theme.Gold
import pl.prawko.prestige.ui.theme.GoldLight
import pl.prawko.prestige.ui.theme.ScreenPadding
import pl.prawko.prestige.ui.theme.SurfaceHigh
import pl.prawko.prestige.ui.theme.TextPrimary
import pl.prawko.prestige.ui.theme.TextSecondary
import pl.prawko.prestige.ui.theme.Wrong
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import javax.inject.Inject

/** Postęp pobierania offline; null = nie trwa i nie zakończono w tej sesji WorkManagera. */
data class OfflineProgress(val running: Boolean, val done: Int, val total: Int)

enum class SyncStatus { Running, Ok, Offline, Error }

data class SettingsUiState(
    val settings: AppSettings = AppSettings(),
    val categories: List<String> = emptyList(),
    val info: DataInfo = DataInfo(),
    val offline: OfflineProgress? = null,
    val cacheBytes: Long = 0,
    val sync: SyncStatus? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    private val stats: StatsRepository,
    private val sync: SyncRepository,
    private val media: MediaCache,
    questions: QuestionRepository,
) : ViewModel() {
    private val cacheBytes = MutableStateFlow(0L)
    private val syncStatus = MutableStateFlow<SyncStatus?>(null)

    private val offline = WorkManager.getInstance(context).getWorkInfosForUniqueWorkFlow(OfflineWorker.NAME).map { infos ->
        val info = infos.firstOrNull() ?: return@map null
        val data = if (info.state.isFinished) info.outputData else info.progress
        OfflineProgress(
            running = info.state == WorkInfo.State.RUNNING || info.state == WorkInfo.State.ENQUEUED,
            done = data.getInt(OfflineWorker.KEY_DONE, 0),
            total = data.getInt(OfflineWorker.KEY_TOTAL, 0),
        ).takeIf { info.state != WorkInfo.State.CANCELLED }
    }.onEach { refreshCache() }

    val state = combine(
        settings.settings,
        questions.categories(),
        questions.dataInfo(),
        offline,
        combine(cacheBytes, syncStatus) { c, s -> c to s },
    ) { s, cats, info, off, (cache, syncSt) ->
        SettingsUiState(s, cats, info, off, cache, syncSt)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init { refreshCache() }

    private fun refreshCache() {
        viewModelScope.launch { cacheBytes.value = withContext(Dispatchers.IO) { media.sizeBytes() } }
    }

    /** Zmiana kategorii po potwierdzeniu: zerujemy worki trasy starej kategorii. */
    fun changeCategory(category: String) = viewModelScope.launch {
        val old = state.value.settings.category
        settings.clearBags(old)
        settings.setCategory(category)
    }

    fun setVibration(v: Boolean) = viewModelScope.launch { settings.setVibration(v) }
    fun setAutoAdvance(v: Boolean) = viewModelScope.launch { settings.setAutoAdvance(v) }
    fun setDebugLocal(v: Boolean) = viewModelScope.launch {
        settings.setDebugLocalData(v)
        syncNow()
    }

    fun download() = OfflineWorker.start(context)
    fun cancelDownload() = OfflineWorker.cancel(context)

    fun clearCache() = viewModelScope.launch {
        media.clear()
        refreshCache()
    }

    fun syncNow() {
        syncStatus.value = SyncStatus.Running
        viewModelScope.launch {
            syncStatus.value = when (sync.sync()) {
                is SyncResult.Updated, SyncResult.UpToDate -> SyncStatus.Ok
                SyncResult.Offline -> SyncStatus.Offline
                is SyncResult.Failed -> SyncStatus.Error
            }
        }
    }

    fun resetStats() = viewModelScope.launch {
        stats.reset()
        settings.clearRecords()
    }
}

@Composable
fun SettingsScreen(onBack: () -> Unit, vm: SettingsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    var pendingCategory by remember { mutableStateOf<String?>(null) }
    var confirmReset by remember { mutableStateOf(false) }

    SettingsContent(
        state = state,
        onBack = onBack,
        onCategory = { if (it != state.settings.category) pendingCategory = it },
        onDownload = vm::download,
        onCancelDownload = vm::cancelDownload,
        onClearCache = { vm.clearCache() },
        onVibration = { vm.setVibration(it) },
        onAutoAdvance = { vm.setAutoAdvance(it) },
        onSync = vm::syncNow,
        onReset = { confirmReset = true },
        onDebugLocal = { vm.setDebugLocal(it) },
    )

    pendingCategory?.let { cat ->
        ConfirmDialog(
            title = stringResource(R.string.settings_category_title, cat),
            text = stringResource(R.string.settings_category_text, state.settings.category),
            confirm = stringResource(R.string.confirm),
            dismiss = stringResource(R.string.cancel),
            onConfirm = { vm.changeCategory(cat); pendingCategory = null },
            onDismiss = { pendingCategory = null },
        )
    }
    if (confirmReset) {
        ConfirmDialog(
            title = stringResource(R.string.settings_reset_title),
            text = stringResource(R.string.settings_reset_text),
            confirm = stringResource(R.string.settings_reset_confirm),
            dismiss = stringResource(R.string.cancel),
            onConfirm = { vm.resetStats(); confirmReset = false },
            onDismiss = { confirmReset = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsContent(
    state: SettingsUiState,
    onBack: () -> Unit,
    onCategory: (String) -> Unit,
    onDownload: () -> Unit,
    onCancelDownload: () -> Unit,
    onClearCache: () -> Unit,
    onVibration: (Boolean) -> Unit,
    onAutoAdvance: (Boolean) -> Unit,
    onSync: () -> Unit,
    onReset: () -> Unit,
    onDebugLocal: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(Gap),
    ) {
        ScreenHeader(stringResource(R.string.settings), onBack)

        SectionLabel(stringResource(R.string.settings_category))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (cat in state.categories) {
                FilterChip(
                    selected = cat == state.settings.category,
                    onClick = { onCategory(cat) },
                    label = { Text(cat, style = MaterialTheme.typography.titleMedium) },
                    colors = FilterChipDefaults.filterChipColors(
                        containerColor = SurfaceHigh,
                        selectedContainerColor = Gold,
                        selectedLabelColor = pl.prawko.prestige.ui.theme.Background,
                        labelColor = TextPrimary,
                    ),
                )
            }
        }

        GoldCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_offline), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(stringResource(R.string.settings_offline_size, state.info.offlinePackSizeMb), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            val off = state.offline
            if (off != null && off.running) {
                LinearProgressIndicator(
                    progress = { if (off.total == 0) 0f else off.done / off.total.toFloat() },
                    color = Gold,
                    trackColor = SurfaceHigh,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.settings_offline_progress, off.done, off.total),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCancelDownload) { Text(stringResource(R.string.cancel), color = Gold) }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (off != null && off.total > 0 && off.done == off.total) {
                        Text(stringResource(R.string.settings_offline_done), style = MaterialTheme.typography.bodySmall, color = GoldLight, modifier = Modifier.weight(1f))
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    TextButton(onClick = onDownload) { Text(stringResource(R.string.settings_download), color = Gold) }
                }
            }
        }

        GoldCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_clear_cache), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Text(
                        stringResource(R.string.settings_cache_size, Formatter.formatShortFileSize(context, state.cacheBytes)),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                TextButton(onClick = onClearCache) { Text(stringResource(R.string.settings_clear), color = Gold) }
            }
        }

        GoldCard(Modifier.fillMaxWidth()) {
            SwitchRow(stringResource(R.string.settings_vibration), stringResource(R.string.settings_vibration_hint), state.settings.vibration, onVibration)
            SwitchRow(stringResource(R.string.settings_auto_advance), stringResource(R.string.settings_auto_advance_hint), state.settings.autoAdvance, onAutoAdvance)
            if (BuildConfig.DEBUG) {
                SwitchRow(stringResource(R.string.settings_debug_local), null, state.settings.debugLocalData, onDebugLocal)
            }
        }

        GoldCard(Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_data), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(stringResource(R.string.settings_data_version, state.info.dataVersion), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            val last = if (state.info.lastSyncAt == 0L) stringResource(R.string.settings_never)
            else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.forLanguageTag("pl")).format(Date(state.info.lastSyncAt))
            Text(stringResource(R.string.settings_last_sync, last), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Row(verticalAlignment = Alignment.CenterVertically) {
                val status = when (state.sync) {
                    SyncStatus.Running -> R.string.settings_sync_running
                    SyncStatus.Ok -> R.string.settings_sync_ok
                    SyncStatus.Offline -> R.string.settings_sync_offline
                    SyncStatus.Error -> R.string.settings_sync_error
                    null -> null
                }
                Text(
                    status?.let { stringResource(it) }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.sync == SyncStatus.Error || state.sync == SyncStatus.Offline) Wrong else GoldLight,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onSync, enabled = state.sync != SyncStatus.Running) {
                    Text(stringResource(R.string.settings_sync_now), color = Gold)
                }
            }
        }

        GoldCard(Modifier.fillMaxWidth(), onClick = onReset) {
            Text(stringResource(R.string.settings_reset), style = MaterialTheme.typography.titleMedium, color = Wrong)
        }

        // Źródło pytań: wymóg licencji gov.pl (uznanie autorstwa) i zasad Sklepu Play.
        Text(
            stringResource(R.string.settings_app_version, BuildConfig.VERSION_NAME) + "\n" +
                stringResource(R.string.settings_source),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(4.dp, 4.dp, 4.dp, 24.dp),
        )
    }
}

@Composable
private fun SwitchRow(title: String, hint: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = goldSwitch())
    }
}
