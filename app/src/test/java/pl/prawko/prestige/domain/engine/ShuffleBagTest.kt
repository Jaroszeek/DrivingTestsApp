package pl.prawko.prestige.domain.engine

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import kotlin.random.Random

class ShuffleBagTest {
    private val pool = (1..50).toList()

    @Test
    fun `kazde pytanie dokladnie raz na worek`() {
        val bag = ShuffleBag(pool, random = Random(1))
        repeat(3) {
            val lap = List(pool.size) { bag.next() }
            assertEquals(pool.toSet(), lap.toSet())
            assertEquals(pool.size, lap.size)
        }
    }

    @Test
    fun `brak powtorzenia na styku workow`() {
        repeat(200) { seed ->
            val bag = ShuffleBag(listOf(1, 2, 3), random = Random(seed))
            var last = -1
            repeat(30) {
                val id = bag.next()
                assertNotEquals(last, id)
                last = id
            }
        }
    }

    @Test
    fun `odtwarza stan po serializacji`() {
        val bag = ShuffleBag(pool, random = Random(2))
        repeat(17) { bag.next() }
        val json = Json.encodeToString(BagState.serializer(), bag.state)
        val restored = ShuffleBag(pool, Json.decodeFromString(BagState.serializer(), json), Random(99))
        assertEquals(pool.size - 17, restored.remainingInLap)
        repeat(pool.size - 17) { assertEquals(bag.next(), restored.next()) }
    }

    @Test
    fun `zmiana puli zaczyna nowy worek`() {
        val bag = ShuffleBag(pool, random = Random(3))
        repeat(5) { bag.next() }
        val restored = ShuffleBag(pool + 51, bag.state, Random(3))
        assertEquals(51, restored.remainingInLap)
    }

    @Test
    fun `peek nie przesuwa worka`() {
        val bag = ShuffleBag(pool, random = Random(4))
        val next = bag.peek(2)
        assertEquals(next, listOf(bag.next(), bag.next()))
    }
}
