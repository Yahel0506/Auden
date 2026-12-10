package dev.auden.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GenreMixChoiceTest {
    private val weight = mapOf("rock" to 100, "alternative" to 90, "alternative rock" to 80, "pop" to 60, "reggaeton" to 50, "jazz" to 20)
    private val members = mapOf(
        "rock" to listOf("a", "b", "c"),
        "alternative" to listOf("a", "b", "c"),
        "alternative rock" to listOf("a", "b"),
        "pop" to listOf("d", "e"),
        "reggaeton" to listOf("f", "g"),
        "jazz" to listOf("h", "i"),
    )

    @Test
    fun everyGenreComesUpOnSomeDayAndSameSoundsCountOnce() {
        val orders = (1L..300L).map { GeneratedMixes.chooseGenres(weight, members, GeneratedMixes.rngFor(it)) }
        // rock, alternative and alternative rock are one sound: only one of them is ever in an order.
        assertTrue(orders.all { o -> o.count { it in setOf("rock", "alternative", "alternative rock") } == 1 })
        // The smallest genres are first on some days too: nothing is shut out by the most played.
        assertTrue(orders.map { it.first() }.toSet().containsAll(setOf("pop", "reggaeton", "jazz")))
    }

    @Test
    fun theGenreWithMoreMusicComesUpMoreOften() {
        val firsts = (1L..600L).map { GeneratedMixes.chooseGenres(weight, members, GeneratedMixes.rngFor(it)).first() }
        assertTrue(firsts.count { it in setOf("rock", "alternative", "alternative rock") } > firsts.count { it == "jazz" })
    }

    @Test
    fun noGenreWithASingleArtistIsChosen() {
        assertEquals(emptyList<String>(), GeneratedMixes.chooseGenres(mapOf("solo" to 10), mapOf("solo" to listOf("a")), GeneratedMixes.rngFor(1)))
    }

    @Test
    fun theMostPlayedArtistAlwaysStaysAndTheRestChangeWithTheDay() {
        val pool = ('a'..'l').map { it.toString() }
        val days = (1L..30L).map { GeneratedMixes.chooseArtists(pool, GeneratedMixes.rngFor(it)) }
        assertTrue(days.all { it.first() == "a" && it.size == 6 && it.distinct().size == 6 })
        assertTrue(days.toSet().size > 10)
    }
}
