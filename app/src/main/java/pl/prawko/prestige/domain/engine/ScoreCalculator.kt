package pl.prawko.prestige.domain.engine

import pl.prawko.prestige.domain.model.ExamScore
import pl.prawko.prestige.domain.model.Question

object ScoreCalculator {
    /** [answers]: id pytania -> udzielona odpowiedź. Brak wpisu oznacza brak odpowiedzi, czyli błąd. */
    fun score(questions: List<Question>, answers: Map<Int, String?>, passPoints: Int): ExamScore {
        val wrong = questions.filter { answers[it.id] != it.correct }
        return ExamScore(
            points = questions.sumOf { it.points } - wrong.sumOf { it.points },
            maxPoints = questions.sumOf { it.points },
            passPoints = passPoints,
            wrongIds = wrong.map { it.id },
        )
    }
}
