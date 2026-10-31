package pl.prawko.prestige.domain.engine

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.QuestionType

@OptIn(ExperimentalCoroutinesApi::class)
class QuestionTimerTest {

    private fun TestScope.start(type: QuestionType, video: Boolean): Pair<QuestionTimer, MutableList<TimerPhase>> {
        val timer = QuestionTimer(ExamConfig.DEFAULT, now = { testScheduler.currentTime })
        val phases = mutableListOf<TimerPhase>()
        timer.run(type, video).onEach { phases += it }.launchIn(backgroundScope)
        runCurrent()
        return timer to phases
    }

    @Test
    fun `podstawowe bez mediow 20 s czytania i 15 s odpowiedzi`() = runTest {
        val (_, phases) = start(QuestionType.BASIC, video = false)
        assertTrue(phases.last() is TimerPhase.Reading)
        advanceTimeBy(20_001)
        assertTrue(phases.last() is TimerPhase.Answering)
        advanceTimeBy(14_900)
        assertTrue(phases.last() is TimerPhase.Answering)
        advanceTimeBy(200)
        assertEquals(TimerPhase.Finished, phases.last())
    }

    @Test
    fun `jestem gotowy skraca czytanie`() = runTest {
        val (timer, phases) = start(QuestionType.BASIC, video = false)
        advanceTimeBy(3_000)
        timer.ready()
        runCurrent()
        val answering = phases.last() as TimerPhase.Answering
        assertEquals(15_000, answering.totalMs)
        assertEquals(15_000, answering.remainingMs)
    }

    @Test
    fun `film czeka na start i koniec odtwarzania`() = runTest {
        val (timer, phases) = start(QuestionType.BASIC, video = true)
        assertTrue(phases.last() is TimerPhase.WaitingForVideo)
        timer.ready()
        runCurrent()
        assertEquals(TimerPhase.PlayingVideo, phases.last())
        advanceTimeBy(60_000) // film może trwać dowolnie długo
        assertEquals(TimerPhase.PlayingVideo, phases.last())
        timer.videoEnded()
        runCurrent()
        assertTrue(phases.last() is TimerPhase.Answering)
        advanceTimeBy(15_001)
        assertEquals(TimerPhase.Finished, phases.last())
    }

    @Test
    fun `film startuje sam po 20 s`() = runTest {
        val (_, phases) = start(QuestionType.BASIC, video = true)
        advanceTimeBy(20_001)
        assertEquals(TimerPhase.PlayingVideo, phases.last())
    }

    @Test
    fun `specjalistyczne 50 s bez czytania`() = runTest {
        val (timer, phases) = start(QuestionType.SPECIALIST, video = true)
        assertEquals(50_000, (phases.first() as TimerPhase.Answering).totalMs)
        timer.ready() // nie skraca czasu odpowiedzi
        advanceTimeBy(49_900)
        assertTrue(phases.last() is TimerPhase.Answering)
        advanceTimeBy(200)
        assertEquals(TimerPhase.Finished, phases.last())
    }

    @Test
    fun `stare zdarzenia nie wplywaja na nowe pytanie`() = runTest {
        val timer = QuestionTimer(ExamConfig.DEFAULT, now = { testScheduler.currentTime })
        timer.ready()
        val phases = mutableListOf<TimerPhase>()
        timer.run(QuestionType.BASIC, false).onEach { phases += it }.launchIn(backgroundScope)
        advanceTimeBy(1_000)
        assertTrue(phases.last() is TimerPhase.Reading)
    }
}
