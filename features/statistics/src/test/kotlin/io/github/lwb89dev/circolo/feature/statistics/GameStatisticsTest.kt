package io.github.lwb89dev.circolo.feature.statistics

import io.github.lwb89dev.circolo.persistence.ResultEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private fun result(
    outcome: String,
    score: Int,
    difficulty: Int = 1,
    deck: String = "napoletane",
    millis: Long = 60_000,
    details: String = """{"rounds":2,"sweeps":1,"settebelli":1,"primiere":1,"cardPoints":1,"coinPoints":0}""",
) = ResultEntity(
    gameId = "scopa", rulesId = "scopa-classica/1", finishedAt = score.toLong(), outcome = outcome, mode = "offline",
    difficulty = difficulty, deckId = deck, players = 2, score = score, opponentScore = 7,
    durationMillis = millis, detailsJson = details,
)

class GameStatisticsTest {

    @Test
    fun `senza partite non ci sono statistiche`() {
        assertNull(GameStatistics.of(emptyList()))
    }

    @Test
    fun `totali, medie e raggruppamenti`() {
        val stats = GameStatistics.of(
            listOf(
                result("win", 11, difficulty = 1),
                result("win", 13, difficulty = 3, millis = 120_000),
                result("loss", 6, difficulty = 3, deck = "romagnole"),
            ),
        )!!
        assertEquals(Tally(played = 3, won = 2, lost = 1), stats.overall)
        assertEquals(67, stats.overall.winRate)
        assertEquals(10.0, stats.averageScore, 1e-9)
        assertEquals(13, stats.bestScore)
        assertEquals(240_000L, stats.totalMillis)
        assertEquals(80_000L, stats.averageMillis)
        assertEquals(Tally(played = 2, won = 1, lost = 1), stats.byDifficulty[3])
        assertEquals(setOf("napoletane", "romagnole"), stats.byDeck.keys)
        assertEquals(0, stats.multiplayer.played)
        assertEquals(3, stats.scopa.sweeps)
        assertEquals(6, stats.scopa.rounds)
    }

    @Test
    fun `dettagli illeggibili non fanno perdere la partita dai conteggi`() {
        val stats = GameStatistics.of(listOf(result("win", 11, details = "{rotto"), result("loss", 4)))!!
        assertEquals(2, stats.overall.played)
        assertEquals(1, stats.scopa.sweeps)
    }
}
