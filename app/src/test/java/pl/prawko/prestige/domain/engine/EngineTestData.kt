package pl.prawko.prestige.domain.engine

import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType

/** Sztuczna pula: [perWeight] pytań każdego typu dla każdej wagi 1..3. */
fun testPool(perWeight: Int = 20, categories: List<String> = listOf("B")): List<Question> {
    var id = 0
    return QuestionType.entries.flatMap { type ->
        (1..3).flatMap { points ->
            List(perWeight) {
                Question(
                    id = ++id,
                    type = type,
                    text = "Pytanie $id",
                    answers = if (type == QuestionType.SPECIALIST) mapOf("A" to "a", "B" to "b", "C" to "c") else null,
                    correct = if (type == QuestionType.SPECIALIST) "A" else "T",
                    points = points,
                    categories = categories,
                )
            }
        }
    }
}
