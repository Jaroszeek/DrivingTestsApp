package pl.prawko.prestige.data.sync

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import pl.prawko.prestige.data.local.MetaEntity
import pl.prawko.prestige.data.local.QuestionCategoryEntity
import pl.prawko.prestige.data.local.QuestionDao
import pl.prawko.prestige.data.local.QuestionEntity
import pl.prawko.prestige.data.remote.DataApi
import pl.prawko.prestige.data.remote.ManifestDto
import pl.prawko.prestige.data.remote.QuestionDto
import java.io.IOException
import java.security.MessageDigest

sealed interface SyncResult {
    data class Updated(val dataVersion: Int) : SyncResult
    data object UpToDate : SyncResult
    data object Offline : SyncResult
    data class Failed(val reason: String) : SyncResult
}

/** Dane testowe zapakowane w APK (tylko wariant debug). */
class SampleData(val manifest: ByteArray, val questions: ByteArray, val mediaBaseUrl: String)

/** Zwraca dane testowe albo null, gdy są wyłączone lub ich nie ma. */
fun interface SampleDataSource {
    suspend fun load(): SampleData?
}

class SyncRepository(
    private val api: DataApi,
    private val dao: QuestionDao,
    private val json: Json,
    private val sample: SampleDataSource,
    private val manifestUrl: String,
    private val now: () -> Long = System::currentTimeMillis,
) {
    // Worker i ekran onboardingu mogą wystartować jednocześnie.
    private val mutex = Mutex()

    suspend fun sync(): SyncResult = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                doSync()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                SyncResult.Offline
            } catch (e: Exception) {
                SyncResult.Failed(e.message ?: e::class.simpleName.orEmpty())
            }
        }
    }

    private suspend fun doSync(): SyncResult {
        val local = dao.meta()
        val sampleData = sample.load()
        val manifest: ManifestDto
        val mediaBaseUrl: String
        val fetchQuestions: suspend () -> ByteArray
        if (sampleData != null) {
            manifest = json.decodeFromString(sampleData.manifest.decodeToString())
            mediaBaseUrl = sampleData.mediaBaseUrl
            fetchQuestions = { sampleData.questions }
        } else {
            manifest = api.manifest(manifestUrl)
            mediaBaseUrl = manifest.mediaBaseUrl
            fetchQuestions = { api.raw(manifest.questionsUrl).bytes() }
        }

        val meta = MetaEntity(
            dataVersion = local?.dataVersion ?: 0,
            minAppVersion = manifest.minAppVersion,
            mediaBaseUrl = mediaBaseUrl,
            offlinePackSizeMb = manifest.offlinePackSizeMb,
            examConfigJson = manifest.examConfig?.let { json.encodeToString(it) },
            lastSyncAt = now(),
        )
        // Przełączenie między danymi testowymi a prawdziwymi zawsze wymusza podmianę.
        val sourceChanged = local != null && local.mediaBaseUrl.startsWith(ASSET_PREFIX) != (sampleData != null)

        if (manifest.dataVersion > meta.dataVersion || sourceChanged) {
            val bytes = fetchQuestions()
            if (!sha256(bytes).equals(manifest.questionsSha256, ignoreCase = true)) {
                return SyncResult.Failed("SHA256 pliku pytań się nie zgadza")
            }
            val questions = json.decodeFromString<List<QuestionDto>>(bytes.decodeToString())
            dao.replaceAll(
                questions = questions.map { it.toEntity() },
                categories = questions.flatMap { q -> q.categories.distinct().map { QuestionCategoryEntity(q.id, it) } },
                meta = meta.copy(dataVersion = manifest.dataVersion),
            )
            return SyncResult.Updated(manifest.dataVersion)
        }
        if (local != null) dao.upsertMeta(meta)
        return SyncResult.UpToDate
    }

    companion object {
        const val ASSET_PREFIX = "file:///android_asset/"

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
    }
}

private fun QuestionDto.toEntity() = QuestionEntity(
    id = id,
    type = type,
    text = text,
    answerA = answers?.get("A"),
    answerB = answers?.get("B"),
    answerC = answers?.get("C"),
    correct = correct,
    points = points,
    media = media,
    mediaType = mediaType,
    explanation = explanation,
)
