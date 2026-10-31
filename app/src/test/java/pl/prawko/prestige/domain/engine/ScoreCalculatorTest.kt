package pl.prawko.prestige.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.model.Question
import kotlin.random.Random

class ScoreCalculatorTest {
    private val config = ExamConfig.DEFAULT

    private fun exam(variant: ExamVariant) =
        ExamGenerator(Random(7)).generate(testPool(), "B", config.variant(variant))

    private fun allCorrect(q: List<Question>) = q.associate { it.id to it.correct }

    /** Odpowiada błędnie na pytania tak, by stracić dokładnie [lost] punktów. */
    private fun answersLosing(q: List<Question>, lost: Int): Map<Int, String?> {
        val answers = allCorrect(q).toMutableMap<Int, String?>()
        var left = lost
        for (question in q.sortedByDescending { it.points }) {
            if (question.points <= left) { answers[question.id] = "X"; left -= question.points }
        }
        check(left == 0)
        return answers
    }

    @Test
    fun `komplet poprawnych daje maksimum`() {
        val q = exam(ExamVariant.FULL)
        val s = ScoreCalculator.score(q, allCorrect(q), 68)
        assertEquals(74, s.points)
        assertEquals(74, s.maxPoints)
        assertTrue(s.passed)
        assertTrue(s.wrongIds.isEmpty())
    }

    @Test
    fun `progi zdawalnosci dla wszystkich wariantow`() {
        for ((variant, max, pass) in listOf(
            Triple(ExamVariant.FULL, 74, 68),
            Triple(ExamVariant.BASIC_ONLY, 46, 43),
            Triple(ExamVariant.SPEC_ONLY, 28, 26),
        )) {
            val q = exam(variant)
            val pp = config.variant(variant).passPoints
            assertEquals(pass, pp)
            val onEdge = ScoreCalculator.score(q, answersLosing(q, max - pass), pp)
            assertEquals(pass, onEdge.points)
            assertTrue("$variant na progu", onEdge.passed)
            val below = ScoreCalculator.score(q, answersLosing(q, max - pass + 1), pp)
            assertFalse("$variant pod progiem", below.passed)
        }
    }

    @Test
    fun `brak odpowiedzi to blad`() {
        val q = exam(ExamVariant.FULL)
        val answers = allCorrect(q) - q.first().id
        val s = ScoreCalculator.score(q, answers, 68)
        assertEquals(74 - q.first().points, s.points)
        assertEquals(listOf(q.first().id), s.wrongIds)
        assertEquals(0, ScoreCalculator.score(q, emptyMap(), 68).points)
    }
}
