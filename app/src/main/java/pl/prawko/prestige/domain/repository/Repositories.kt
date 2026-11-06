package pl.prawko.prestige.domain.repository

import kotlinx.coroutines.flow.Flow
import pl.prawko.prestige.domain.engine.BagState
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

interface QuestionRepository {
    fun hasData(): Flow<Boolean>
    fun categories(): Flow<List<String>>
    fun examConfig(): Flow<ExamConfig>
    fun dataInfo(): Flow<DataInfo>
    fun count(category: String, type: QuestionType): Flow<Int>
    suspend fun questions(category: String): List<Question>
    suspend fun ids(category: String, type: QuestionType): List<Int>
    /** Zwraca pytania w kolejności podanych id (pomija nieistniejące). */
    suspend fun byIds(ids: List<Int>): List<Question>
}

interface StatsRepository {
    suspend fun saveExam(
        variant: ExamVariant,
        category: String,
        questions: List<Question>,
        answers: Map<Int, String>,
        passPoints: Int,
        durationSeconds: Int,
    ): Long
    fun stats(): Flow<ExamStats>
    suspend fun result(id: Long): ExamResult?
    suspend fun review(id: Long): List<ReviewItem>
    /** Zapisuje, czy ostatnia odpowiedź na pytanie (egzamin albo trasa) była dobra. */
    suspend fun saveProgress(questionId: Int, correct: Boolean)
    /** Ile pytań z kategorii ma dobrą ostatnią odpowiedź. */
    fun passedCount(category: String): Flow<Int>
    suspend fun reset()
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setCategory(category: String)
    suspend fun setVibration(enabled: Boolean)
    suspend fun setAutoAdvance(enabled: Boolean)
    suspend fun setRouteTimer(enabled: Boolean)
    suspend fun setDebugLocalData(enabled: Boolean)

    suspend fun bag(pool: RoutePool, category: String): BagState?
    fun bagFlow(pool: RoutePool, category: String): Flow<BagState?>
    suspend fun saveBag(pool: RoutePool, category: String, state: BagState)
    suspend fun clearBags(category: String)

    fun record(pool: RoutePool, category: String): Flow<Int>
    suspend fun saveRecord(pool: RoutePool, category: String, km: Int)
    suspend fun clearRecords()
}
