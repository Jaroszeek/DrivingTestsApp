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
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository

@OptIn(ExperimentalCoroutinesApi::class)
class RouteViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val pool = testPool(perWeight = 3).filter { it.type == QuestionType.BASIC }
    private lateinit var settings: FakeSettings

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
        settings = FakeSettings()
    }

    @After
    fun tearDown() = Dispatchers.resetMain()

    private fun viewModel() = RouteViewModel(
        // Trasa z bezpiecznym typem: argumenty pod nazwami pól klasy Screen.Route.
        SavedStateHandle(mapOf("pool" to QuestionType.BASIC.name, "timer" to false)),
        FakeQuestions(pool),
        settings,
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
        settings.records[QuestionType.BASIC] = 1
        val vm = viewModel()
        advanceUntilIdle()
        repeat(2) {
            vm.onAnswer(vm.state.value.question!!.correct)
            advanceUntilIdle()
            vm.onNext()
            advanceUntilIdle()
        }
        assertEquals(2, settings.records[QuestionType.BASIC])
        val summary = vm.summary()
        assertEquals(2, summary.km)
        assertEquals(2, summary.record)
        assertTrue(summary.newRecord)
    }

    @Test
    fun `worek zapisuje stan po kazdym pytaniu`() = runTest(dispatcher) {
        val vm = viewModel()
        advanceUntilIdle()
        assertEquals(1, settings.bags[QuestionType.BASIC]?.index)
        vm.onAnswer("T")
        vm.onNext()
        advanceUntilIdle()
        assertEquals(2, settings.bags[QuestionType.BASIC]?.index)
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
        val bags = mutableMapOf<QuestionType, BagState>()
        val records = mutableMapOf<QuestionType, Int>()

        override val settings: Flow<AppSettings> = state
        override suspend fun setCategory(category: String) {}
        override suspend fun setVibration(enabled: Boolean) {}
        override suspend fun setAutoAdvance(enabled: Boolean) {}
        override suspend fun setRouteTimer(enabled: Boolean) {}
        override suspend fun setDebugLocalData(enabled: Boolean) {}
        override suspend fun bag(pool: QuestionType, category: String) = bags[pool]
        override fun bagFlow(pool: QuestionType, category: String) = state.map { bags[pool] }
        override suspend fun saveBag(pool: QuestionType, category: String, state: BagState) { bags[pool] = state }
        override suspend fun clearBags(category: String) = bags.clear()
        override fun record(pool: QuestionType, category: String) = flowOf(records[pool] ?: 0)
        override suspend fun saveRecord(pool: QuestionType, category: String, km: Int) {
            if (km > (records[pool] ?: 0)) records[pool] = km
        }
        override suspend fun clearRecords() = records.clear()
    }
}
