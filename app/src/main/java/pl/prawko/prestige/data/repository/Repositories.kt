package pl.prawko.prestige.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import pl.prawko.prestige.data.local.ExamAnswerEntity
import pl.prawko.prestige.data.local.ExamResultEntity
import pl.prawko.prestige.data.local.QuestionDao
import pl.prawko.prestige.data.local.QuestionProgressEntity
import pl.prawko.prestige.data.local.QuestionWithCategories
import pl.prawko.prestige.data.local.ResultDao
import pl.prawko.prestige.data.remote.ExamConfigDto
import pl.prawko.prestige.data.remote.toDomain
import pl.prawko.prestige.domain.engine.ScoreCalculator
import pl.prawko.prestige.domain.model.DataInfo
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamResult
import pl.prawko.prestige.domain.model.ExamStats
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.model.MediaType
import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.model.ReviewItem
import pl.prawko.prestige.domain.repository.QuestionRepository
import pl.prawko.prestige.domain.repository.StatsRepository
import javax.inject.Inject

class QuestionRepositoryImpl @Inject constructor(
    private val dao: QuestionDao,
    private val json: Json,
) : QuestionRepository {
    private val meta = dao.metaFlow()

    override fun hasData() = meta.map { it != null && it.dataVersion > 0 }
    override fun categories() = dao.categories()
    override fun count(category: String, type: QuestionType) = dao.count(category, type.name)

    override fun examConfig(): Flow<ExamConfig> = meta.map { m ->
        m?.examConfigJson?.let { runCatching { json.decodeFromString<ExamConfigDto>(it) }.getOrNull() }.toDomain()
    }

    override fun dataInfo() = meta.map { m ->
        if (m == null) DataInfo() else DataInfo(m.dataVersion, m.minAppVersion, m.offlinePackSizeMb, m.lastSyncAt)
    }

    override suspend fun questions(category: String) = dao.byCategory(category).map { it.toDomain(baseUrl()) }

    override suspend fun ids(category: String, type: QuestionType) = dao.ids(category, type.name)

    override suspend fun byIds(ids: List<Int>): List<Question> {
        val base = baseUrl()
        val found = dao.byIds(ids).associateBy { it.question.id }
        return ids.mapNotNull { found[it]?.toDomain(base) }
    }

    private suspend fun baseUrl() = dao.meta()?.mediaBaseUrl.orEmpty()
}

private fun QuestionWithCategories.toDomain(baseUrl: String): Question {
    val q = question
    val type = if (q.type == QuestionType.SPECIALIST.name) QuestionType.SPECIALIST else QuestionType.BASIC
    return Question(
        id = q.id,
        type = type,
        text = q.text,
        answers = if (type == QuestionType.SPECIALIST) {
            listOf("A" to q.answerA, "B" to q.answerB, "C" to q.answerC)
                .mapNotNull { (k, v) -> v?.let { k to it } }.toMap()
        } else null,
        correct = q.correct,
        points = q.points,
        categories = categories.map { it.category },
        mediaUrl = q.media?.takeIf { it.isNotBlank() }?.let { baseUrl + it },
        mediaType = MediaType.entries.firstOrNull { it.name == q.mediaType },
        explanation = q.explanation?.takeIf { it.isNotBlank() },
    )
}

class StatsRepositoryImpl @Inject constructor(
    private val dao: ResultDao,
    private val questions: QuestionRepository,
) : StatsRepository {

    override suspend fun saveExam(
        variant: ExamVariant,
        category: String,
        questions: List<Question>,
        answers: Map<Int, String>,
        passPoints: Int,
        durationSeconds: Int,
    ): Long {
        val score = ScoreCalculator.score(questions, answers, passPoints)
        val result = ExamResultEntity(
            variant = variant.name,
            category = category,
            points = score.points,
            maxPoints = score.maxPoints,
            passed = score.passed,
            durationSeconds = durationSeconds,
            wrongCount = score.wrongIds.size,
            finishedAt = System.currentTimeMillis(),
        )
        val rows = questions.mapIndexed { i, q -> ExamAnswerEntity(resultId = 0, position = i, questionId = q.id, given = answers[q.id]) }
        val id = dao.insert(result, rows)
        // Brak odpowiedzi liczy się jak zła, więc pytanie przestaje być zaliczone.
        dao.upsertProgress(questions.map { QuestionProgressEntity(it.id, answers[it.id] == it.correct) })
        return id
    }

    override suspend fun saveProgress(questionId: Int, correct: Boolean) =
        dao.upsertProgress(listOf(QuestionProgressEntity(questionId, correct)))

    override fun passedCount(category: String) = dao.passedCount(category)

    override fun stats() = dao.results().map { list ->
        ExamStats(examCount = list.size, passedCount = list.count { it.passed }, last = list.firstOrNull()?.toDomain())
    }

    override suspend fun result(id: Long) = dao.result(id)?.toDomain()

    override suspend fun review(id: Long): List<ReviewItem> {
        val answers = dao.answers(id)
        val byId = questions.byIds(answers.map { it.questionId }).associateBy { it.id }
        return answers.mapNotNull { a -> byId[a.questionId]?.let { ReviewItem(it, a.given) } }
    }

    override suspend fun reset() {
        dao.deleteAll()
        dao.deleteProgress()
    }
}

private fun ExamResultEntity.toDomain() = ExamResult(
    id = id,
    variant = ExamVariant.entries.firstOrNull { it.name == variant } ?: ExamVariant.FULL,
    category = category,
    points = points,
    maxPoints = maxPoints,
    passed = passed,
    durationSeconds = durationSeconds,
    wrongCount = wrongCount,
    finishedAt = finishedAt,
)
