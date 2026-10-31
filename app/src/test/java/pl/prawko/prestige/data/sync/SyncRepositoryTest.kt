package pl.prawko.prestige.data.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.prawko.prestige.data.local.MediaRow
import pl.prawko.prestige.data.local.MetaEntity
import pl.prawko.prestige.data.local.QuestionCategoryEntity
import pl.prawko.prestige.data.local.QuestionDao
import pl.prawko.prestige.data.local.QuestionEntity
import pl.prawko.prestige.data.local.QuestionWithCategories
import pl.prawko.prestige.data.remote.DataApi
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

class SyncRepositoryTest {
    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false }
    private lateinit var server: MockWebServer
    private lateinit var dao: FakeDao

    private val questionsJson = """[
        {"id":1,"type":"BASIC","text":"Czy?","answers":null,"correct":"T","points":3,"categories":["B","A"],"media":"1.mp4","mediaType":"VIDEO"},
        {"id":2,"type":"SPECIALIST","text":"Co?","answers":{"A":"a","B":"b","C":"c"},"correct":"B","points":2,"categories":["B"],"media":null,"mediaType":null}
    ]"""

    private fun manifest(version: Int, sha: String = SyncRepository.sha256(questionsJson.toByteArray())) = """{
        "dataVersion": $version, "minAppVersion": 3,
        "questionsUrl": "${server.url("/questions.json")}", "questionsSha256": "$sha",
        "mediaBaseUrl": "https://media.example/", "offlinePackSizeMb": 1800,
        "examConfig": {"totalTimeSeconds": 1500}
    }"""

    private fun repo(): SyncRepository {
        val api = Retrofit.Builder()
            .baseUrl(server.url("/"))
            .client(OkHttpClient())
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(DataApi::class.java)
        return SyncRepository(api, dao, json, { null }, server.url("/manifest.json").toString(), now = { 42L })
    }

    private fun enqueue(body: String) = server.enqueue(MockResponse.Builder().body(body).build())

    @Before
    fun setUp() {
        server = MockWebServer().apply { start() }
        dao = FakeDao()
    }

    @After
    fun tearDown() = server.close()

    @Test
    fun `nowa wersja pobiera pytania i podmienia baze`() = runTest {
        enqueue(manifest(1))
        enqueue(questionsJson)
        assertEquals(SyncResult.Updated(1), repo().sync())
        assertEquals(listOf(1, 2), dao.questions.map { it.id })
        assertEquals(3, dao.categories.size)
        assertEquals(1, dao.metaValue?.dataVersion)
        assertEquals(3, dao.metaValue?.minAppVersion)
        assertEquals("https://media.example/", dao.metaValue?.mediaBaseUrl)
        assertEquals("b", dao.questions[1].answerB)
    }

    @Test
    fun `ta sama wersja nie pobiera pytan ale odswieza meta`() = runTest {
        dao.metaValue = MetaEntity(0, 1, 0, "https://old/", 0, null, 0)
        enqueue(manifest(1))
        assertEquals(SyncResult.UpToDate, repo().sync())
        assertEquals(1, server.requestCount)
        assertTrue(dao.questions.isEmpty())
        assertEquals(3, dao.metaValue?.minAppVersion)
        assertEquals(42L, dao.metaValue?.lastSyncAt)
    }

    @Test
    fun `zly sha nie zmienia danych`() = runTest {
        enqueue(manifest(1, sha = "00ff"))
        enqueue(questionsJson)
        assertTrue(repo().sync() is SyncResult.Failed)
        assertTrue(dao.questions.isEmpty())
        assertEquals(null, dao.metaValue)
    }

    @Test
    fun `brak sieci zwraca Offline`() = runTest {
        val repo = repo()
        server.close()
        assertEquals(SyncResult.Offline, repo.sync())
    }

    /** Prosta atrapa DAO w pamięci. */
    class FakeDao : QuestionDao {
        var questions = listOf<QuestionEntity>()
        var categories = listOf<QuestionCategoryEntity>()
        var metaValue: MetaEntity? = null

        override suspend fun meta() = metaValue
        override suspend fun upsertMeta(meta: MetaEntity) { metaValue = meta }
        override suspend fun deleteQuestions() { questions = emptyList() }
        override suspend fun deleteCategories() { categories = emptyList() }
        override suspend fun insertQuestions(questions: List<QuestionEntity>) { this.questions += questions }
        override suspend fun insertCategories(categories: List<QuestionCategoryEntity>) { this.categories += categories }

        override suspend fun byCategory(category: String) = emptyList<QuestionWithCategories>()
        override suspend fun ids(category: String, type: String) = emptyList<Int>()
        override fun count(category: String, type: String): Flow<Int> = flowOf(0)
        override suspend fun byIds(ids: List<Int>) = emptyList<QuestionWithCategories>()
        override fun categories(): Flow<List<String>> = flowOf(emptyList())
        override suspend fun allMedia(category: String) = emptyList<MediaRow>()
        override fun metaFlow(): Flow<MetaEntity?> = MutableStateFlow(metaValue)
    }
}
