package pl.prawko.prestige.domain.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import pl.prawko.prestige.domain.model.ExamConfig
import pl.prawko.prestige.domain.model.ExamVariant
import pl.prawko.prestige.domain.model.QuestionType
import kotlin.random.Random

class ExamGeneratorTest {
    private val config = ExamConfig.DEFAULT

    @Test
    fun `kazdy wariant ma poprawna liczbe pytan i rozklad wag`() {
        for (variant in ExamVariant.entries) {
            val v = config.variant(variant)
            val exam = ExamGenerator(Random(1)).generate(testPool(), "B", v)
            assertEquals(v.questionCount, exam.size)
            val basic = exam.filter { it.type == QuestionType.BASIC }.groupingBy { it.points }.eachCount()
            val spec = exam.filter { it.type == QuestionType.SPECIALIST }.groupingBy { it.points }.eachCount()
            assertEquals(v.basic, basic)
            assertEquals(v.specialist, spec)
            assertEquals(v.maxPoints, exam.sumOf { it.points })
        }
    }

    @Test
    fun `pelny egzamin ma 74 punkty i podstawowe przed specjalistycznymi`() {
        val exam = ExamGenerator(Random(2)).generate(testPool(), "B", config.variant(ExamVariant.FULL))
        assertEquals(74, exam.sumOf { it.points })
        assertTrue(exam.take(20).all { it.type == QuestionType.BASIC })
        assertTrue(exam.drop(20).all { it.type == QuestionType.SPECIALIST })
    }

    @Test
    fun `brak powtorzen`() {
        repeat(50) { seed ->
            val exam = ExamGenerator(Random(seed)).generate(testPool(), "B", config.variant(ExamVariant.FULL))
            assertEquals(exam.size, exam.map { it.id }.toSet().size)
        }
    }

    @Test
    fun `filtruje po kategorii`() {
        val pool = testPool(categories = listOf("A")) + testPool(categories = listOf("B")).map { it.copy(id = it.id + 1000) }
        val exam = ExamGenerator(Random(3)).generate(pool, "B", config.variant(ExamVariant.FULL))
        assertEquals(32, exam.size)
        assertTrue(exam.all { "B" in it.categories })
    }

    @Test
    fun `niedobor wagi uzupelnia pytaniami tego samego typu i ostrzega`() {
        // Tylko 2 podstawowe pytania za 3 pkt zamiast 10.
        val full = testPool()
        val keep = full.filter { it.type == QuestionType.BASIC && it.points == 3 }.take(2)
        val pool = full.filterNot { it.type == QuestionType.BASIC && it.points == 3 && it !in keep }
        val warnings = mutableListOf<String>()
        val exam = ExamGenerator(Random(4)) { warnings += it }.generate(pool, "B", config.variant(ExamVariant.FULL))
        assertEquals(32, exam.size)
        assertEquals(20, exam.count { it.type == QuestionType.BASIC })
        assertEquals(2, exam.count { it.type == QuestionType.BASIC && it.points == 3 })
        assertTrue(warnings.isNotEmpty())
    }

    @Test
    fun `za mala pula zwraca tyle ile jest`() {
        val pool = testPool(perWeight = 1)
        val warnings = mutableListOf<String>()
        val exam = ExamGenerator(Random(5)) { warnings += it }.generate(pool, "B", config.variant(ExamVariant.FULL))
        assertEquals(6, exam.size)
        assertTrue(warnings.isNotEmpty())
    }
}
