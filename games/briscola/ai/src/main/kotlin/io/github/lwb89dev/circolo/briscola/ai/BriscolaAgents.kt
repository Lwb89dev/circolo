package io.github.lwb89dev.circolo.briscola.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.MonteCarlo
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.cards.Card
import kotlin.random.Random

object BriscolaAgents {

    fun of(difficulty: Difficulty): Agent<BriscolaObservation, BriscolaAction> = when (difficulty) {
        Difficulty.BEGINNER -> heuristic { observation, random -> beginnerChoice(situationOf(observation), random) }
        Difficulty.CASUAL -> heuristic { observation, _ -> casualChoice(situationOf(observation)) }
        Difficulty.EXPERT -> heuristic { observation, _ -> expertChoice(situationOf(observation)) }
        Difficulty.MASTER -> search(worlds = 60, careful = true, exactEndgame = false, prior = 0.012)
        Difficulty.CHAMPION -> search(worlds = 800, careful = true, exactEndgame = true, prior = 0.004)
    }

    /** Varianti per il benchmark: `mc;mondi;attenta;peso` (il carattere `:` separa i contendenti). */
    fun experimental(name: String): Agent<BriscolaObservation, BriscolaAction> {
        val parts = name.split(';')
        require(parts[0] == "mc") { "variante sconosciuta: $name" }
        return search(parts[1].toInt(), parts[2].toBoolean(), exactEndgame = true, prior = parts[3].toDouble())
    }

    private fun heuristic(
        choose: (BriscolaObservation, Random) -> Card,
    ): Agent<BriscolaObservation, BriscolaAction> = Agent { observation, _, random ->
        require(observation.legalPlays().isNotEmpty()) { "non è il turno di questo posto" }
        BriscolaAction.Play(observation.seat, choose(observation, random).id)
    }

    private fun search(
        worlds: Int,
        careful: Boolean,
        exactEndgame: Boolean,
        prior: Double,
    ): Agent<BriscolaObservation, BriscolaAction> = Agent { observation, budget: ThinkingBudget, random ->
        val candidates: List<BriscolaAction> = observation.legalPlays()
        if (candidates.size == 1) return@Agent candidates[0]
        val situation = situationOf(observation)
        val determinizer = Determinizer(observation)
        // A mazzo finito restano al massimo tre carte a testa: si calcola tutto.
        val exact = exactEndgame && observation.stockSize == 0
        MonteCarlo.choose(
            model = BriscolaWorld(careful),
            seat = observation.seat,
            candidates = candidates,
            worlds = when {
                // In due, a mazzo finito, le carte dell'avversario sono tutte note: basta un mondo.
                exact && observation.config.players == 2 -> 1
                else -> budget.iterations(worlds)
            },
            sample = determinizer::sample,
            clock = budget.clock(),
            random = random,
            exact = { exact },
            prior = { action ->
                val id = (action as BriscolaAction.Play).card
                prior * expertScore(situation, observation.hand.first { it.id == id })
            },
        )
    }
}
