package pl.prawko.prestige.ui.route

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import pl.prawko.prestige.domain.engine.BagState
import pl.prawko.prestige.domain.engine.testPool
import pl.prawko.prestige.domain.model.AppSettings
import pl.prawko.prestige.domain.model.DataInfo
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamResult
import pl.prawko.prestige.domain.model.ExamStats
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.model.ReviewItem
import pl.prawko.prestige.domain.model.RoutePool
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository

@OptIn(ExperimentalCoroutinesApi::class)
class RouteViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pool = testPool(perWeight = 3)
    private lateinit var settings: FakeSettings
    private lateinit var stats: FakeStats

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        settings = FakeSettings()
        stats = FakeStats()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(routePool: RoutePool = RoutePool.BASIC) = RouteViewModel(
        // Trasa z bezpiecznym typem: argumenty pod nazwami pól klasy Screen.Route.
        SavedStateHandle(mapOf("pool" to routePool.name, "timer" to false)),
        FakeQuestions(pool),
        settings,
        stats,
    )

    @Test
    fun `poprawna odpowiedz dodaje km i serie, bledna zeruje serie`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        vm.state.test {
            var s = awaitItem()
            val q = s.question!!
            vm.onAnswer(q.correct)
            s = awaitItem()
            assertEquals(1, s.session.km)
            assertEquals(1, s.session.streak)
            assertTrue(s.answeredCorrectly)

            vm.onNext()
            advanceUntilIdle()
            s = expectMostRecentItem()
            vm.onAnswer(if (s.question!!.correct == "T") "N" else "T")
            s = awaitItem()
            assertEquals(1, s.session.km)
            assertEquals(0, s.session.streak)
            assertEquals(1, s.session.bestStreak)
            assertEquals(2, s.session.answered)
            assertEquals(50, s.session.accuracyPercent)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test
    fun `nowy rekord trafia do DataStore i podsumowania`() = runTest(dispatcher) {
        settings.records[RoutePool.BASIC] = 1
        val vm = viewModel()
        advanceUntilIdle()
        repeat(2) {
            vm.onAnswer(vm.state.value.question!!.correct)
            advanceUntilIdle()
            vm.onNext()
            advanceUntilIdle()
        }
        assertEquals(2, settings.records[RoutePool.BASIC])
        val summary = vm.summary()
        assertEquals(2, summary.km)
        assertEquals(2, summary.record)
        assertTrue(summary.newRecord)
    }

    @Test
    fun `worek zapisuje stan po kazdym pytaniu`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(1, settings.bags[RoutePool.BASIC]?.index)
        vm.onAnswer("T")
        vm.onNext()
        advanceUntilIdle()
        assertEquals(2, settings.bags[RoutePool.BASIC]?.index)
    }

    @Test
    fun `mieszana pula bierze oba rodzaje i zapisuje postep`() = runTest(dispatcher) {
        val vm = viewModel(RoutePool.MIXED)
        advanceUntilIdle()
        assertEquals(pool.size, vm.state.value.lapSize)
        val q = vm.state.value.question!!
        vm.onAnswer(q.correct)
        advanceUntilIdle()
        assertEquals(mapOf(q.id to true), stats.progress)
    }

    private class FakeQuestions(private val pool: List<Question>) : QuestionRepository {
        override fun hasData() = flowOf(true)
        override fun categories() = flowOf(listOf("B"))
        override fun examConfig() = flowOf(ExamConfig.DEFAULT)
        override fun dataInfo() = flowOf(DataInfo())
        override fun count(category: String, type: QuestionType) = flowOf(pool.count { it.type == type })
        override suspend fun questions(category: String) = pool
        override suspend fun ids(category: String, type: QuestionType) = pool.filter { it.type == type }.map { it.id }
        override suspend fun byIds(ids: List<Int>) = ids.mapNotNull { id -> pool.firstOrNull { it.id == id } }
    }

    private class FakeSettings : SettingsRepository {
        val state = MutableStateFlow(AppSettings(autoAdvance = false))
        val bags = mutableMapOf<RoutePool, BagState>()
        val records = mutableMapOf<RoutePool, Int>()

        override val settings: Flow<AppSettings> = state
        override suspend fun setCategory(category: String) {}
        override suspend fun setVibration(enabled: Boolean) {}
        override suspend fun setAutoAdvance(enabled: Boolean) {}
        override suspend fun setRouteTimer(enabled: Boolean) {}
        override suspend fun setDebugLocalData(enabled: Boolean) {}
        override suspend fun bag(pool: RoutePool, category: String) = bags[pool]
        override fun bagFlow(pool: RoutePool, category: String) = state.map { bags[pool] }
        override suspend fun saveBag(pool: RoutePool, category: String, state: BagState) { bags[pool] = state }
        override suspend fun clearBags(category: String) = bags.clear()
        override fun record(pool: RoutePool, category: String) = flowOf(records[pool] ?: 0)
        override suspend fun saveRecord(pool: RoutePool, category: String, km: Int) {
            if (km > (records[pool] ?: 0)) records[pool] = km
        }
        override suspend fun clearRecords() = records.clear()
    }

    /** Statystyki egzaminów nie są tu potrzebne, liczy się tylko zapis postępu. */
    private class FakeStats : StatsRepository {
        val progress = mutableMapOf<Int, Boolean>()
        override suspend fun saveExam(
            variant: ExamVariant, category: String, questions: List<Question>,
            answers: Map<Int, String>, passPoints: Int, durationSeconds: Int,
        ) = 0L
        override fun stats() = flowOf(ExamStats(0, 0, null))
        override suspend fun result(id: Long): ExamResult? = null
        override suspend fun review(id: Long) = emptyList<ReviewItem>()
        override suspend fun saveProgress(questionId: Int, correct: Boolean) { progress[questionId] = correct }
        override fun passedCount(category: String) = flowOf(progress.values.count { it })
        override suspend fun reset() = progress.clear()
    }
}
