package io.github.lwb89dev.circolo.feature.statistics

import io.github.lwb89dev.circolo.persistence.ResultEntity
import io.github.lwb89dev.circolo.scopa.ScopaSummary
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

data class Tally(
    val played: Int = 0,
    val won: Int = 0,
    val lost: Int = 0,
    val drawn: Int = 0,
) {
    /** Percentuale di vittorie, `null` senza partite. */
    val winRate: Int? get() = if (played == 0) null else Math.round(100f * won / played)

    companion object {
        fun of(results: List<ResultEntity>) = Tally(
            played = results.size,
            won = results.count { it.outcome == "win" },
            lost = results.count { it.outcome == "loss" },
            drawn = results.count { it.outcome == "draw" },
        )
    }
}

data class GameStatistics(
    val overall: Tally,
    val averageScore: Double,
    val bestScore: Int,
    val averageMillis: Long,
    val totalMillis: Long,
    val byDifficulty: Map<Int, Tally>,
    val byDeck: Map<String, Tally>,
    val offline: Tally,
    val multiplayer: Tally,
    val scopa: ScopaSummary,
) {
    companion object {
        fun of(results: List<ResultEntity>): GameStatistics? {
            if (results.isEmpty()) return null
            val summaries = results.mapNotNull { result ->
                try {
                    Json.decodeFromString(ScopaSummary.serializer(), result.detailsJson)
                } catch (_: SerializationException) {
                    null
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
            return GameStatistics(
                overall = Tally.of(results),
                averageScore = results.map { it.score }.average(),
                bestScore = results.maxOf { it.score },
                averageMillis = results.map { it.durationMillis }.average().toLong(),
                totalMillis = results.sumOf { it.durationMillis },
                byDifficulty = results.groupBy { it.difficulty }.toSortedMap().mapValues { Tally.of(it.value) },
                byDeck = results.groupBy { it.deckId }.toSortedMap().mapValues { Tally.of(it.value) },
                offline = Tally.of(results.filter { it.mode == "offline" }),
                multiplayer = Tally.of(results.filter { it.mode == "multiplayer" }),
                scopa = ScopaSummary(
                    rounds = summaries.sumOf { it.rounds },
                    sweeps = summaries.sumOf { it.sweeps },
                    settebelli = summaries.sumOf { it.settebelli },
                    primiere = summaries.sumOf { it.primiere },
                    cardPoints = summaries.sumOf { it.cardPoints },
                    coinPoints = summaries.sumOf { it.coinPoints },
                ),
            )
        }
    }
}
