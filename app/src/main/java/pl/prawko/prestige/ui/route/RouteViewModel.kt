package pl.prawko.prestige.ui.route

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pl.prawko.prestige.domain.engine.QuestionTimer
import pl.prawko.prestige.domain.engine.ShuffleBag
import pl.prawko.prestige.domain.engine.TimerPhase
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.RoutePool
import pl.prawko.prestige.domain.model.RouteSession
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import pl.prawko.prestige.ui.Screen
import javax.inject.Inject

data class RouteUiState(
    val loading: Boolean = true,
    val emptyPool: Boolean = false,
    val question: Question? = null,
    /** Odpowiedź użytkownika; po jej udzieleniu pytanie jest rozstrzygnięte. "" = brak odpowiedzi w czasie. */
    val answer: String? = null,
    val session: RouteSession = RouteSession(),
    val record: Int = 0,
    val lapDone: Int = 0,
    val lapSize: Int = 0,
    val timerOn: Boolean = false,
    val phase: TimerPhase = TimerPhase.Idle,
    val mediaReady: Boolean = false,
    val mediaSkipped: Boolean = false,
    val videoPlaying: Boolean = false,
    val upcoming: List<Question> = emptyList(),
    val vibration: Boolean = true,
) {
    val answeredCorrectly get() = answer != null && answer == question?.correct
}

@HiltViewModel
class RouteViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: QuestionRepository,
    private val settings: SettingsRepository,
    private val stats: StatsRepository,
) : ViewModel() {
    // Argumenty trasy Screen.Route czytane wprost z SavedStateHandle.
    private val pool = RoutePool.valueOf(checkNotNull(savedState.get<String>("pool")))
    private val timerOn = savedState.get<Boolean>("timer") ?: false
    private val _state = MutableStateFlow(RouteUiState(timerOn = timerOn))
    val state = _state.asStateFlow()

    private lateinit var bag: ShuffleBag
    private lateinit var timer: QuestionTimer
    private var category = ""
    private var autoAdvance = true
    private var recordAtStart = 0
    private var questionJob: Job? = null
    private var advanceJob: Job? = null

    init {
        viewModelScope.launch {
            val s = settings.settings.first()
            category = s.category
            autoAdvance = s.autoAdvance
            timer = QuestionTimer(repo.examConfig().first())
            // Pula mieszana to po prostu oba rodzaje pytań w jednym worku.
            val ids = pool.types.flatMap { repo.ids(category, it) }
            if (ids.isEmpty()) {
                _state.update { it.copy(loading = false, emptyPool = true) }
                return@launch
            }
            // Worek z DataStore: po zamknięciu aplikacji trasa ciągnie się od miejsca przerwania.
            bag = ShuffleBag(ids, settings.bag(pool, category))
            recordAtStart = settings.record(pool, category).first()
            _state.update { it.copy(record = recordAtStart, vibration = s.vibration) }
            next()
        }
    }

    private suspend fun next() {
        questionJob?.cancel()
        val id = bag.next()
        settings.saveBag(pool, category, bag.state)
        val q = repo.byIds(listOf(id)).firstOrNull() ?: return
        val upcoming = repo.byIds(bag.peek(2))
        _state.update {
            it.copy(
                loading = false,
                question = q,
                answer = null,
                phase = TimerPhase.Idle,
                mediaReady = q.mediaUrl == null,
                mediaSkipped = false,
                videoPlaying = false,
                lapDone = bag.state.index,
                lapSize = bag.lapSize,
                upcoming = upcoming,
            )
        }
        if (q.mediaUrl == null) startTimer()
    }

    fun onAnswer(key: String) {
        val st = _state.value
        val q = st.question ?: return
        if (st.answer != null) return
        questionJob?.cancel()
        val correct = key == q.correct
        val session = st.session.answer(correct)
        _state.update { it.copy(answer = key, session = session, record = maxOf(it.record, session.km)) }
        viewModelScope.launch { stats.saveProgress(q.id, correct) }
        // Rekord zapisujemy od razu, żeby nie zginął przy zamknięciu aplikacji.
        if (session.km > recordAtStart) viewModelScope.launch { settings.saveRecord(pool, category, session.km) }
        if (correct && autoAdvance) {
            advanceJob = viewModelScope.launch {
                delay(AUTO_ADVANCE_MS)
                next()
            }
        }
    }

    fun onNext() {
        if (_state.value.answer == null) return
        advanceJob?.cancel()
        viewModelScope.launch { next() }
    }

    fun onMediaReady() {
        if (_state.value.mediaReady) return
        _state.update { it.copy(mediaReady = true) }
        startTimer()
    }

    fun onMediaSkipped() {
        if (_state.value.mediaReady) return onVideoEnded()
        _state.update { it.copy(mediaReady = true, mediaSkipped = true) }
        startTimer()
    }

    /** „Start” filmu albo „Jestem gotowy”. Bez licznika czasu film można puszczać wielokrotnie. */
    fun onReadyPressed() {
        if (timerOn) timer.ready() else _state.update { it.copy(videoPlaying = true) }
    }

    fun onVideoEnded() {
        if (timerOn) timer.videoEnded() else _state.update { it.copy(videoPlaying = false) }
    }

    fun summary(): Screen.RouteSummary {
        val s = _state.value.session
        return Screen.RouteSummary(
            pool = pool.name,
            timer = timerOn,
            km = s.km,
            accuracy = s.accuracyPercent,
            bestStreak = s.bestStreak,
            record = maxOf(recordAtStart, s.km),
            newRecord = s.km > recordAtStart,
        )
    }

    private fun startTimer() {
        if (!timerOn) return
        val q = _state.value.question ?: return
        questionJob?.cancel()
        questionJob = viewModelScope.launch {
            timer.run(q.type, q.hasVideo && !_state.value.mediaSkipped).collect { phase ->
                _state.update { it.copy(phase = phase) }
                if (phase == TimerPhase.Finished) onAnswer(NO_ANSWER)
            }
        }
    }

    companion object {
        const val AUTO_ADVANCE_MS = 1_500L
        const val NO_ANSWER = ""
    }
}
