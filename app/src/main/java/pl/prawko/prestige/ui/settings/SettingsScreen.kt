package pl.prawko.prestige.ui.settings

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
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
import pl.prawko.prestige.ui.components.ButtonRow
import pl.prawko.prestige.ui.components.CardHeader
import pl.prawko.prestige.ui.components.GlassButton
import pl.prawko.prestige.ui.components.GlassButtonStyle
import pl.prawko.prestige.ui.components.GlassCard
import pl.prawko.prestige.ui.components.GlassChip
import pl.prawko.prestige.ui.components.GlassDialog
import pl.prawko.prestige.ui.components.GlassSwitchRow
import pl.prawko.prestige.ui.components.ScreenColumn
import pl.prawko.prestige.ui.components.TopBar
import pl.prawko.prestige.ui.theme.AppType
import pl.prawko.prestige.ui.theme.Palette
import pl.prawko.prestige.ui.theme.Shapes
import pl.prawko.prestige.ui.theme.Sizes
import pl.prawko.prestige.ui.theme.Spacing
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
        GlassDialog(
            title = stringResource(R.string.settings_category_title, cat),
            text = stringResource(R.string.settings_category_text, state.settings.category),
            confirm = stringResource(R.string.confirm),
            dismiss = stringResource(R.string.cancel),
            onConfirm = { vm.changeCategory(cat); pendingCategory = null },
            onDismiss = { pendingCategory = null },
        )
    }
    if (confirmReset) {
        GlassDialog(
            title = stringResource(R.string.settings_reset_title),
            text = stringResource(R.string.settings_reset_text),
            confirm = stringResource(R.string.settings_reset_confirm),
            dismiss = stringResource(R.string.cancel),
            onConfirm = { vm.resetStats(); confirmReset = false },
            onDismiss = { confirmReset = false },
            destructive = true,
        )
    }
}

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
    ScreenColumn {
        TopBar(stringResource(R.string.settings), onBack)

        GlassCard(Modifier.fillMaxWidth()) {
            CardHeader(R.drawable.ic_exam, stringResource(R.string.settings_category))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                for (cat in state.categories) GlassChip(cat, cat == state.settings.category, { onCategory(cat) })
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            CardHeader(R.drawable.ic_sync, stringResource(R.string.settings_offline))
            Hint(stringResource(R.string.settings_offline_size, state.info.offlinePackSizeMb))
            val off = state.offline
            if (off != null && off.running) {
                ProgressBar(if (off.total == 0) 0f else off.done / off.total.toFloat())
                Hint(stringResource(R.string.settings_offline_progress, off.done, off.total))
                ButtonRow { GlassButton(stringResource(R.string.cancel), onCancelDownload, style = GlassButtonStyle.Secondary) }
            } else {
                if (off != null && off.total > 0 && off.done == off.total) {
                    Text(stringResource(R.string.settings_offline_done), color = Palette.Success, style = AppType.bodySmall)
                }
                ButtonRow { GlassButton(stringResource(R.string.settings_download), onDownload, style = GlassButtonStyle.Secondary) }
            }
            // Pamięć podręczna: ile zajmuje i przycisk do wyczyszczenia.
            Row(Modifier.padding(top = Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.settings_clear_cache), style = AppType.label)
                    Hint(stringResource(R.string.settings_cache_size, Formatter.formatShortFileSize(context, state.cacheBytes)))
                }
                GlassButton(stringResource(R.string.settings_clear), onClearCache, style = GlassButtonStyle.Ghost)
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            GlassSwitchRow(stringResource(R.string.settings_vibration), state.settings.vibration, onVibration, text = stringResource(R.string.settings_vibration_hint))
            GlassSwitchRow(
                stringResource(R.string.settings_auto_advance),
                state.settings.autoAdvance,
                onAutoAdvance,
                text = stringResource(R.string.settings_auto_advance_hint),
            )
            if (BuildConfig.DEBUG) {
                GlassSwitchRow(stringResource(R.string.settings_debug_local), state.settings.debugLocalData, onDebugLocal)
            }
        }

        GlassCard(Modifier.fillMaxWidth()) {
            CardHeader(R.drawable.ic_check, stringResource(R.string.settings_data))
            Hint(stringResource(R.string.settings_data_version, state.info.dataVersion))
            val last = if (state.info.lastSyncAt == 0L) stringResource(R.string.settings_never)
            else DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.forLanguageTag("pl")).format(Date(state.info.lastSyncAt))
            Hint(stringResource(R.string.settings_last_sync, last))
            val status = when (state.sync) {
                SyncStatus.Running -> R.string.settings_sync_running
                SyncStatus.Ok -> R.string.settings_sync_ok
                SyncStatus.Offline -> R.string.settings_sync_offline
                SyncStatus.Error -> R.string.settings_sync_error
                null -> null
            }
            if (status != null) {
                Text(
                    stringResource(status),
                    color = if (state.sync == SyncStatus.Error || state.sync == SyncStatus.Offline) Palette.Danger else Palette.Success,
                    style = AppType.bodySmall,
                )
            }
            ButtonRow {
                GlassButton(
                    stringResource(R.string.settings_sync_now),
                    onSync,
                    style = GlassButtonStyle.Secondary,
                    icon = R.drawable.ic_sync,
                    enabled = state.sync != SyncStatus.Running,
                )
            }
        }

        GlassButton(stringResource(R.string.settings_reset), onReset, Modifier.fillMaxWidth(), GlassButtonStyle.Danger)

        // Źródło pytań: wymóg licencji gov.pl (uznanie autorstwa) i zasad Sklepu Play.
        Text(
            stringResource(R.string.settings_app_version, BuildConfig.VERSION_NAME) + "\n" +
                stringResource(R.string.settings_source),
            Modifier.padding(horizontal = Spacing.xs),
            color = Palette.TextTertiary,
            style = AppType.labelSmall,
        )
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = Palette.TextSecondary, style = AppType.bodySmall)
}

@Composable
private fun ProgressBar(progress: Float) {
    Box(Modifier.fillMaxWidth().padding(vertical = Spacing.xs).height(Sizes.TimerBar).clip(Shapes.Pill).background(Palette.SurfaceRaised)) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).fillMaxHeight().clip(Shapes.Pill).background(Palette.Accent))
    }
}
