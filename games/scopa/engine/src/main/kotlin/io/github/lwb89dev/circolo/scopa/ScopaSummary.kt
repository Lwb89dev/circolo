package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.engine.Outcome
import kotlinx.serialization.Serializable

/** Ciò che una squadra ha ottenuto in tutta la partita, per le statistiche. */
@Serializable
data class ScopaSummary(
    val rounds: Int = 0,
    val sweeps: Int = 0,
    val settebelli: Int = 0,
    val primiere: Int = 0,
    val cardPoints: Int = 0,
    val coinPoints: Int = 0,
) {
    operator fun plus(score: Pair<RoundScore, Int>): ScopaSummary {
        val (round, team) = score
        return ScopaSummary(
            rounds = rounds + 1,
            sweeps = sweeps + round.teams[team].sweeps,
            settebelli = settebelli + if (round.settebelloWinner == team) 1 else 0,
            primiere = primiere + if (round.primieraWinner == team) 1 else 0,
            cardPoints = cardPoints + if (round.cardsWinner == team) 1 else 0,
            coinPoints = coinPoints + if (round.coinsWinner == team) 1 else 0,
        )
    }

    companion object {
        /** Ricostruisce il riepilogo rigiocando il registro. */
        fun of(config: ScopaConfig, actions: List<ScopaAction>, team: Int): ScopaSummary {
            var state = ScopaRules.newGame(config)
            var summary = ScopaSummary()
            actions.forEach { action ->
                val outcome = ScopaRules.apply(state, action)
                if (outcome !is Outcome.Accepted) return summary
                state = outcome.state
                outcome.events.filterIsInstance<ScopaEvent.RoundScored>().forEach { summary += it.score to team }
            }
            return summary
        }
    }
}
