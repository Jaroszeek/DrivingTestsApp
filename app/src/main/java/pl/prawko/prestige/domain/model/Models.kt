package pl.prawko.prestige.domain.model

import kotlinx.serialization.Serializable

enum class QuestionType { BASIC, SPECIALIST }

/** Pula nieskończonej trasy; MIXED łączy pytania podstawowe i specjalistyczne. */
enum class RoutePool(val types: List<QuestionType>) {
    BASIC(listOf(QuestionType.BASIC)),
    SPECIALIST(listOf(QuestionType.SPECIALIST)),
    MIXED(QuestionType.entries),
}

enum class MediaType { IMAGE, VIDEO }

/**
 * Jedno pytanie egzaminacyjne.
 * Dla BASIC [answers] jest null, a [correct] to "T" albo "N".
 * Dla SPECIALIST [answers] ma klucze "A", "B", "C".
 */
data class Question(
    val id: Int,
    val type: QuestionType,
    val text: String,
    val answers: Map<String, String>?,
    val correct: String,
    val points: Int,
    val categories: List<String>,
    val mediaUrl: String? = null,
    val mediaType: MediaType? = null,
    /** Dlaczego poprawna odpowiedź jest poprawna; pokazywane po odpowiedzi w trasie i w przeglądzie. */
    val explanation: String? = null,
) {
    val hasVideo get() = mediaType == MediaType.VIDEO && mediaUrl != null
}

enum class ExamVariant { FULL, BASIC_ONLY, SPEC_ONLY }

/** Rozkład wag: klucz to liczba punktów, wartość to liczba pytań o tej wadze. */
data class VariantConfig(
    val basic: Map<Int, Int>,
    val specialist: Map<Int, Int>,
    val passPoints: Int,
) {
    val questionCount get() = basic.values.sum() + specialist.values.sum()
    val maxPoints get() = basic.entries.sumOf { it.key * it.value } + specialist.entries.sumOf { it.key * it.value }
}

data class ExamConfig(
    val totalTimeSeconds: Int,
    val basicReadSeconds: Int,
    val basicAnswerSeconds: Int,
    val specialistSeconds: Int,
    val variants: Map<ExamVariant, VariantConfig>,
) {
    fun variant(v: ExamVariant): VariantConfig = variants[v] ?: DEFAULT.variants.getValue(v)

    companion object {
        private val BASIC = mapOf(3 to 10, 2 to 6, 1 to 4)
        private val SPECIALIST = mapOf(3 to 6, 2 to 4, 1 to 2)

        /** Wartości domyślne identyczne z przykładowym manifestem w CLAUDE.md. */
        val DEFAULT = ExamConfig(
            totalTimeSeconds = 1500,
            basicReadSeconds = 20,
            basicAnswerSeconds = 15,
            specialistSeconds = 50,
            variants = mapOf(
                ExamVariant.FULL to VariantConfig(BASIC, SPECIALIST, passPoints = 68),
                ExamVariant.BASIC_ONLY to VariantConfig(BASIC, emptyMap(), passPoints = 43),
                ExamVariant.SPEC_ONLY to VariantConfig(emptyMap(), SPECIALIST, passPoints = 26),
            ),
        )
    }
}

/** Wynik policzony przez ScoreCalculator. */
data class ExamScore(
    val points: Int,
    val maxPoints: Int,
    val passPoints: Int,
    val wrongIds: List<Int>,
) {
    val passed get() = points >= passPoints
}

/** Zapisany egzamin (do ekranu wyniku i statystyk). */
data class ExamResult(
    val id: Long,
    val variant: ExamVariant,
    val category: String,
    val points: Int,
    val maxPoints: Int,
    val passed: Boolean,
    val durationSeconds: Int,
    val wrongCount: Int,
    val finishedAt: Long,
)

/** Jedna pozycja przeglądu odpowiedzi. */
data class ReviewItem(
    val question: Question,
    val given: String?,
) {
    val isCorrect get() = given == question.correct
}

data class ExamStats(
    val examCount: Int,
    val passedCount: Int,
    val last: ExamResult?,
) {
    val passedPercent get() = if (examCount == 0) 0 else passedCount * 100 / examCount
}

/** Trwająca sesja egzaminu; trzymana w SavedStateHandle jako JSON. */
@Serializable
data class ExamSession(
    val variant: ExamVariant,
    val category: String,
    val questionIds: List<Int>,
    val index: Int = 0,
    val answers: Map<Int, String> = emptyMap(),
    val totalRemainingMs: Long,
    val startedAtMs: Long,
)

/** Statystyki jednej sesji nieskończonej trasy. Poprawna odpowiedź to +1 km. */
data class RouteSession(
    val km: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val answered: Int = 0,
) {
    val accuracyPercent get() = if (answered == 0) 0 else km * 100 / answered

    fun answer(correct: Boolean): RouteSession =
        if (correct) {
            val s = streak + 1
            copy(km = km + 1, streak = s, bestStreak = maxOf(bestStreak, s), answered = answered + 1)
        } else {
            copy(streak = 0, answered = answered + 1)
        }
}

data class AppSettings(
    val category: String = "B",
    val vibration: Boolean = true,
    val autoAdvance: Boolean = true,
    val routeTimer: Boolean = false,
    val debugLocalData: Boolean = false,
)

/** Informacje o lokalnej bazie pytań. */
data class DataInfo(
    val dataVersion: Int = 0,
    val minAppVersion: Int = 0,
    val offlinePackSizeMb: Int = 0,
    val lastSyncAt: Long = 0,
)
