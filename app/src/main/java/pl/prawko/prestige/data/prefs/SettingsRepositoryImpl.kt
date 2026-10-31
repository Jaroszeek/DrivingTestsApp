package pl.prawko.prestige.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import pl.prawko.prestige.domain.engine.BagState
import pl.prawko.prestige.domain.model.AppSettings
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.repository.SettingsRepository
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore("settings")

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    @ApplicationContext context: Context,
    private val json: Json,
) : SettingsRepository {
    private val store = context.dataStore
    private val data: Flow<Preferences> = store.data.catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    private val category = stringPreferencesKey("category")
    private val vibration = booleanPreferencesKey("vibration")
    private val autoAdvance = booleanPreferencesKey("auto_advance")
    private val routeTimer = booleanPreferencesKey("route_timer")
    private val debugLocal = booleanPreferencesKey("debug_local_data")

    // Worek i rekord osobno dla każdej puli i kategorii, np. "bag_BASIC_B".
    private fun bagKey(pool: QuestionType, cat: String) = stringPreferencesKey("bag_${pool.name}_$cat")
    private fun recordKey(pool: QuestionType, cat: String) = intPreferencesKey("record_${pool.name}_$cat")

    override val settings = data.map { p ->
        val d = AppSettings()
        AppSettings(
            category = p[category] ?: d.category,
            vibration = p[vibration] ?: d.vibration,
            autoAdvance = p[autoAdvance] ?: d.autoAdvance,
            routeTimer = p[routeTimer] ?: d.routeTimer,
            debugLocalData = p[debugLocal] ?: d.debugLocalData,
        )
    }

    override suspend fun setCategory(category: String) { store.edit { it[this.category] = category } }
    override suspend fun setVibration(enabled: Boolean) { store.edit { it[vibration] = enabled } }
    override suspend fun setAutoAdvance(enabled: Boolean) { store.edit { it[autoAdvance] = enabled } }
    override suspend fun setRouteTimer(enabled: Boolean) { store.edit { it[routeTimer] = enabled } }
    override suspend fun setDebugLocalData(enabled: Boolean) { store.edit { it[debugLocal] = enabled } }

    override fun bagFlow(pool: QuestionType, category: String) = data.map { p ->
        p[bagKey(pool, category)]?.let { runCatching { json.decodeFromString<BagState>(it) }.getOrNull() }
    }

    override suspend fun bag(pool: QuestionType, category: String) = bagFlow(pool, category).first()

    override suspend fun saveBag(pool: QuestionType, category: String, state: BagState) {
        store.edit { it[bagKey(pool, category)] = json.encodeToString(state) }
    }

    override suspend fun clearBags(category: String) {
        store.edit { p -> QuestionType.entries.forEach { p.remove(bagKey(it, category)) } }
    }

    override fun record(pool: QuestionType, category: String) = data.map { it[recordKey(pool, category)] ?: 0 }

    override suspend fun saveRecord(pool: QuestionType, category: String, km: Int) {
        val key = recordKey(pool, category)
        store.edit { p -> if (km > (p[key] ?: 0)) p[key] = km }
    }

    override suspend fun clearRecords() {
        store.edit { p -> p.asMap().keys.filter { it.name.startsWith("record_") }.forEach { p.remove(it) } }
    }
}
