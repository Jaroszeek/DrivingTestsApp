package pl.prawko.prestige.data.local

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuestionDaoTest {
    private lateinit var db: AppDatabase
    private lateinit var dao: QuestionDao

    private fun q(id: Int, type: String = "BASIC") = QuestionEntity(id, type, "Pytanie $id", null, null, null, "T", 1, null, null)
    private fun meta(version: Int) = MetaEntity(0, version, 0, "https://m/", 0, null, 0)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java).build()
        dao = db.questionDao()
    }

    @After
    fun tearDown() = db.close()

    @Test
    fun podmianaZastepujeCalaBaze() = runBlocking {
        dao.replaceAll(listOf(q(1), q(2)), listOf(QuestionCategoryEntity(1, "B"), QuestionCategoryEntity(2, "A")), meta(1))
        dao.replaceAll(listOf(q(3, "SPECIALIST")), listOf(QuestionCategoryEntity(3, "B")), meta(2))

        assertEquals(listOf(3), dao.byCategory("B").map { it.question.id })
        assertTrue(dao.byCategory("A").isEmpty())
        assertEquals(listOf("B"), dao.categories().first())
        assertEquals(2, dao.meta()?.dataVersion)
        assertEquals(1, dao.count("B", "SPECIALIST").first())
    }

    @Test
    fun bladWTrakciePodmianyZostawiaStareDane() = runBlocking {
        dao.replaceAll(listOf(q(1)), listOf(QuestionCategoryEntity(1, "B")), meta(1))
        // Zdublowana kategoria łamie klucz główny w połowie transakcji.
        val broken = listOf(QuestionCategoryEntity(5, "B"), QuestionCategoryEntity(5, "B"))
        runCatching { dao.replaceAll(listOf(q(5)), broken, meta(2)) }

        assertEquals(listOf(1), dao.byCategory("B").map { it.question.id })
        assertEquals(1, dao.meta()?.dataVersion)
    }
}
