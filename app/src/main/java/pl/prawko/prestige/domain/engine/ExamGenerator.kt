package pl.prawko.prestige.domain.engine

import pl.prawko.prestige.domain.model.Question
import pl.prawko.prestige.domain.model.QuestionType
import pl.prawko.prestige.domain.model.VariantConfig
import kotlin.random.Random

/**
 * Losuje pytania na egzamin: najpierw podstawowe, potem specjalistyczne, bez powtórzeń.
 * [warn] dostaje ostrzeżenia o niedoborze pytań (trafiają do logu, nie do UI).
 */
class ExamGenerator(
    private val random: Random = Random.Default,
    private val warn: (String) -> Unit = {},
) {
    fun generate(pool: List<Question>, category: String, variant: VariantConfig): List<Question> {
        val inCategory = pool.filter { category in it.categories }.distinctBy { it.id }
        return pick(inCategory.filter { it.type == QuestionType.BASIC }, variant.basic, "BASIC") +
            pick(inCategory.filter { it.type == QuestionType.SPECIALIST }, variant.specialist, "SPECIALIST")
    }

    private fun pick(pool: List<Question>, weights: Map<Int, Int>, label: String): List<Question> {
        if (weights.isEmpty()) return emptyList()
        val byWeight = pool.shuffled(random).groupBy { it.points }.mapValues { it.value.toMutableList() }
        val picked = mutableListOf<Question>()
        var missing = 0
        for ((points, count) in weights) {
            val available = byWeight[points] ?: mutableListOf()
            val taken = available.take(count)
            available.removeAll(taken)
            picked += taken
            if (taken.size < count) {
                missing += count - taken.size
                warn("$label: brakuje ${count - taken.size} pytań za $points pkt, dobieram z innych wag")
            }
        }
        // Niedobór uzupełniamy pytaniami z pozostałych wag tego samego typu.
        val leftovers = byWeight.values.flatten().shuffled(random)
        val extra = leftovers.take(missing)
        if (extra.size < missing) warn("$label: w puli zabrakło ${missing - extra.size} pytań")
        return (picked + extra).shuffled(random)
    }
}
