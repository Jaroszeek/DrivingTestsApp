package pl.prawko.prestige.ui.exam

import android.os.SystemClock
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import pl.prawko.prestige.domain.engine.ExamGenerator
import pl.prawko.prestige.domain.engine.QuestionTimer
import pl.prawko.prestige.domain.engine.TimerPhase
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamSession
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.SettingsRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import pl.prawko.prestige.ui.Screen
import javax.inject.Inject

data class ExamUiState(
    val loading: Boolean = true,
    val emptyPool: Boolean = false,
    val question: Question? = null,
    val index: Int = 0,
    val total: Int = 0,
    val selected: String? = null,
    val mediaReady: Boolean = false,
    val mediaSkipped: Boolean = false,
    val phase: TimerPhase = TimerPhase.Idle,
    val totalRemainingMs: Long = 0,
    val askContinue: Boolean = false,
    val upcoming: List<Question> = emptyList(),
    val vibration: Boolean = true,
    val resultId: Long? = null,
    val aborted: Boolean = false,
)

@HiltViewModel
class ExamViewModel @Inject constructor(
    private val savedState: SavedStateHandle,
    private val repo: QuestionRepository,
    private val stats: StatsRepository,
    private val settings: SettingsRepository,
    private val generator: ExamGenerator,
    private val json: Json,
) : ViewModel() {
    private val variant = savedState.toRoute<Screen.Exam>().variant
    private val clock = { SystemClock.elapsedRealtime() }

    private val _state = MutableStateFlow(ExamUiState())
    val state = _state.asStateFlow()

    private var config = ExamConfig.DEFAULT
    private var timer = QuestionTimer(config, clock)
    private var questions: List<Question> = emptyList()
    private var session: ExamSession? = null
    private var questionJob: Job? = null
    private var totalJob: Job? = null
    private var paused = false
    private var finishing = false

    init {
        viewModelScope.launch { start() }
    }

    private suspend fun start() {
        config = repo.examConfig().first()
        timer = QuestionTimer(config, clock)
        val s = settings.settings.first()
        _state.update { it.copy(vibration = s.vibration) }

        // Powrót po śmierci procesu: odtwarzamy sesję i pytamy, czy kontynuować.
        val saved = savedState.get<String>(KEY)?.let { runCatching { json.decodeFromString<ExamSession>(it) }.getOrNull() }
        if (saved != null) {
            session = saved
            questions = repo.byIds(saved.questionIds)
            paused = true
            showQuestion()
            _state.update { it.copy(askContinue = true) }
            return
        }

        questions = generator.generate(repo.questions(s.category), s.category, config.variant(variant))
        if (questions.isEmpty()) {
            _state.update { it.copy(loading = false, emptyPool = true) }
            return
        }
        session = ExamSession(
            variant = variant,
            category = s.category,
            questionIds = questions.map { it.id },
            totalRemainingMs = config.totalTimeSeconds * 1000L,
            startedAtMs = System.currentTimeMillis(),
        )
        persist()
        showQuestion()
        startTotalTimer()
    }

    // Zdarzenia z ekranu

    fun onSelect(key: String) {
        if (!paused && !finishing && _state.value.phase != TimerPhase.Finished) _state.update { it.copy(selected = key) }
    }

    /** „Następne pytanie” zatwierdza wybór; bez zaznaczonej odpowiedzi nic nie robi (brak odpowiedzi liczy się tylko po upływie czasu). */
    fun onNext() { if (!paused && !finishing && _state.value.selected != null) submit() }

    /** „Jestem gotowy” albo „Start” przy filmie. */
    fun onReadyPressed() = timer.ready()

    fun onVideoEnded() = timer.videoEnded()

    /** Licznik pytania startuje dopiero po załadowaniu mediów (albo „Pomiń media”). */
    fun onMediaReady() {
        if (_state.value.mediaReady) return
        _state.update { it.copy(mediaReady = true) }
        if (!paused) startQuestionTimer()
    }

    /** „Pomiń media”: przed załadowaniem pytanie leci jak bez mediów, w trakcie filmu kończy film. */
    fun onMediaSkipped() {
        if (_state.value.mediaReady) return timer.videoEnded()
        _state.update { it.copy(mediaReady = true, mediaSkipped = true) }
        if (!paused) startQuestionTimer()
    }

    /** Wyjście z aplikacji w trakcie egzaminu: zatrzymujemy czas, po powrocie pytamy o kontynuację. */
    fun onLeave() {
        if (session == null || paused || finishing) return
        paused = true
        questionJob?.cancel()
        totalJob?.cancel()
        persist()
        _state.update { it.copy(askContinue = true, phase = TimerPhase.Idle, selected = null) }
    }

    fun onContinue() {
        paused = false
        _state.update { it.copy(askContinue = false) }
        startTotalTimer()
        if (_state.value.mediaReady) startQuestionTimer()
    }

    /** Przerwany egzamin nie trafia do statystyk. */
    fun onAbort() {
        finishing = true
        questionJob?.cancel()
        totalJob?.cancel()
        savedState.remove<String>(KEY)
        _state.update { it.copy(askContinue = false, aborted = true) }
    }

    // Logika

    private fun showQuestion() {
        val s = session ?: return
        val q = questions.getOrNull(s.index) ?: return finish()
        questionJob?.cancel()
        _state.update {
            it.copy(
                loading = false,
                question = q,
                index = s.index,
                total = questions.size,
                selected = null,
                mediaReady = q.mediaUrl == null,
                mediaSkipped = false,
                phase = TimerPhase.Idle,
                totalRemainingMs = s.totalRemainingMs,
                upcoming = questions.drop(s.index + 1).take(2),
            )
        }
        if (q.mediaUrl == null && !paused) startQuestionTimer()
    }

    private fun startQuestionTimer() {
        val q = _state.value.question ?: return
        val video = q.hasVideo && !_state.value.mediaSkipped
        questionJob?.cancel()
        questionJob = viewModelScope.launch {
            timer.run(q.type, video).collect { phase ->
                _state.update { it.copy(phase = phase) }
                if (phase == TimerPhase.Finished) submit() // czas minął: przechodzimy dalej
            }
        }
    }

    private fun recordSelection(s: ExamSession): ExamSession {
        val q = _state.value.question ?: return s
        val answer = _state.value.selected ?: return s
        return s.copy(answers = s.answers + (q.id to answer))
    }

    private fun submit() {
        val s = session ?: return
        val updated = recordSelection(s).copy(index = s.index + 1)
        session = updated
        persist()
        if (updated.index >= questions.size) finish() else showQuestion()
    }

    private fun startTotalTimer() {
        totalJob?.cancel()
        totalJob = viewModelScope.launch {
            val end = clock() + (session?.totalRemainingMs ?: return@launch)
            while (true) {
                val left = (end - clock()).coerceAtLeast(0)
                session = session?.copy(totalRemainingMs = left)
                _state.update { it.copy(totalRemainingMs = left) }
                if (left == 0L) break
                delay(minOf(250, left))
            }
            // Po upływie limitu pozostałe pytania liczą się jako błędne.
            session = session?.let(::recordSelection)
            finish()
        }
    }

    private fun finish() {
        if (finishing) return
        finishing = true
        questionJob?.cancel()
        totalJob?.cancel()
        val s = session ?: return
        viewModelScope.launch {
            val usedSeconds = ((config.totalTimeSeconds * 1000L - s.totalRemainingMs) / 1000).toInt()
            val id = stats.saveExam(variant, s.category, questions, s.answers, config.variant(variant).passPoints, usedSeconds)
            savedState.remove<String>(KEY)
            _state.update { it.copy(resultId = id) }
        }
    }

    private fun persist() {
        session?.let { savedState[KEY] = json.encodeToString(it) }
    }

    private companion object {
        const val KEY = "exam_session"
    }
}
