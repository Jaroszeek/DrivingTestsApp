package pl.prawko.prestige.domain.engine

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeoutOrNull
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.QuestionType

sealed interface TimerPhase {
    /** Faza z odliczaniem; UI rysuje z niej pasek czasu. */
    sealed interface Countdown : TimerPhase {
        val remainingMs: Long
        val totalMs: Long
    }

    data object Idle : TimerPhase
    data class Reading(override val remainingMs: Long, override val totalMs: Long) : Countdown
    data class WaitingForVideo(override val remainingMs: Long, override val totalMs: Long) : Countdown
    data object PlayingVideo : TimerPhase
    data class Answering(override val remainingMs: Long, override val totalMs: Long) : Countdown
    data object Finished : TimerPhase
}

/**
 * Maszyna stanów czasu jednego pytania.
 * Podstawowe: czytanie (albo czekanie na film) -> [film] -> odpowiedź -> koniec.
 * Specjalistyczne: od razu odpowiedź przez cały czas pytania -> koniec.
 * [now] to wstrzykiwany zegar w ms, dzięki czemu testy działają na wirtualnym czasie.
 */
class QuestionTimer(
    private val config: ExamConfig,
    private val now: () -> Long = { System.nanoTime() / 1_000_000 },
    private val tickMs: Long = 100,
) {
    // Liczniki zdarzeń zamiast kanału: StateFlow nie zgubi zdarzenia, które trafi w moment końca taktu.
    private val readyCount = MutableStateFlow(0)
    private val videoEndCount = MutableStateFlow(0)

    /** „Jestem gotowy” albo „Start” przy filmie: kończy czas na zapoznanie się. */
    fun ready() = readyCount.update { it + 1 }

    /** Film się skończył (albo nie da się go odtworzyć). */
    fun videoEnded() = videoEndCount.update { it + 1 }

    fun run(type: QuestionType, hasVideo: Boolean): Flow<TimerPhase> = flow {
        // Liczą się tylko zdarzenia, które przyszły po rozpoczęciu tego pytania.
        val readyBase = readyCount.value
        val videoBase = videoEndCount.value
        if (type == QuestionType.SPECIALIST) {
            countdown(config.specialistSeconds * 1000L, null, 0) { l, t -> TimerPhase.Answering(l, t) }
        } else {
            val readMs = config.basicReadSeconds * 1000L
            if (hasVideo) {
                countdown(readMs, readyCount, readyBase) { l, t -> TimerPhase.WaitingForVideo(l, t) }
                emit(TimerPhase.PlayingVideo)
                videoEndCount.first { it > videoBase }
            } else {
                countdown(readMs, readyCount, readyBase) { l, t -> TimerPhase.Reading(l, t) }
            }
            countdown(config.basicAnswerSeconds * 1000L, null, 0) { l, t -> TimerPhase.Answering(l, t) }
        }
        emit(TimerPhase.Finished)
    }

    /** Odlicza [totalMs]; kończy się wcześniej, gdy licznik [skip] przekroczy [base]. */
    private suspend fun FlowCollector<TimerPhase>.countdown(
        totalMs: Long,
        skip: StateFlow<Int>?,
        base: Int,
        phase: (Long, Long) -> TimerPhase,
    ) {
        val end = now() + totalMs
        while (true) {
            val left = end - now()
            if (left <= 0 || (skip != null && skip.value > base)) return
            emit(phase(left, totalMs))
            val wait = minOf(tickMs, left)
            if (skip == null) delay(wait) else withTimeoutOrNull(wait) { skip.first { it > base } }
        }
    }
}
