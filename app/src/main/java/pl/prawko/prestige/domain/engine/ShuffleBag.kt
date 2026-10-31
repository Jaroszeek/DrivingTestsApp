package pl.prawko.prestige.domain.engine

import kotlinx.serialization.Serializable
import kotlin.random.Random

/** Stan worka zapisywany w DataStore: kolejność pytań na okrążeniu i pozycja. */
@Serializable
data class BagState(val ids: List<Int>, val index: Int)

/**
 * Worek pytań: każde pytanie dokładnie raz na okrążenie, potem nowe tasowanie.
 * Pierwsze pytanie nowego worka nigdy nie jest ostatnim z poprzedniego.
 */
class ShuffleBag(
    pool: Collection<Int>,
    saved: BagState? = null,
    private val random: Random = Random.Default,
) {
    private val pool = pool.distinct()

    var state: BagState = saved?.takeIf { it.ids.toSet() == this.pool.toSet() && it.index in 0..it.ids.size }
        ?: BagState(this.pool.shuffled(random), 0)
        private set

    val lapSize get() = state.ids.size
    val remainingInLap get() = state.ids.size - state.index

    fun next(): Int {
        require(pool.isNotEmpty()) { "Pusta pula pytań" }
        if (state.index >= state.ids.size) reshuffle(last = state.ids.lastOrNull())
        val id = state.ids[state.index]
        state = state.copy(index = state.index + 1)
        return id
    }

    /** Kolejne [n] pytań z bieżącego okrążenia (do pobierania mediów z wyprzedzeniem). */
    fun peek(n: Int): List<Int> = state.ids.drop(state.index).take(n)

    private fun reshuffle(last: Int?) {
        val ids = pool.shuffled(random).toMutableList()
        if (ids.size > 1 && ids.first() == last) {
            val swap = random.nextInt(1, ids.size)
            ids[0] = ids[swap].also { ids[swap] = ids[0] }
        }
        state = BagState(ids, 0)
    }
}
