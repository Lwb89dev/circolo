package io.github.lwb89dev.circolo.tressette.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.ai.MonteCarlo
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.tressette.TressetteAction
import io.github.lwb89dev.circolo.tressette.TressetteObservation
import kotlin.random.Random

object TressetteAgents {

    fun of(difficulty: Difficulty): Agent<TressetteObservation, TressetteAction> = when (difficulty) {
        Difficulty.BEGINNER -> heuristic(signals = false) { situation, random -> beginnerChoice(situation, random) }
        Difficulty.CASUAL -> heuristic(signals = false) { situation, _ -> casualChoice(situation) }
        Difficulty.EXPERT -> heuristic(signals = true) { situation, _ -> expertChoice(situation) }
        Difficulty.MASTER -> search(worlds = 30, careful = true, exact = false, prior = 0.02)
        Difficulty.CHAMPION -> search(worlds = 200, careful = true, exact = true, prior = 0.006)
    }

    /** Varianti per il benchmark: `mc;mondi;attenta;peso`. */
    fun experimental(name: String): Agent<TressetteObservation, TressetteAction> {
        val parts = name.split(';')
        require(parts[0] == "mc") { "variante sconosciuta: $name" }
        return search(parts[1].toInt(), parts[2].toBoolean(), exact = true, prior = parts[3].toDouble())
    }

    private fun heuristic(
        signals: Boolean,
        choose: (Situation, Random) -> Card,
    ): Agent<TressetteObservation, TressetteAction> = Agent { observation, _, random ->
        val legal = observation.legalPlays()
        require(legal.isNotEmpty()) { "non è il turno di questo posto" }
        play(observation, legal, choose(situationOf(observation), random), signals)
    }

    private fun play(
        observation: TressetteObservation,
        legal: List<TressetteAction.Play>,
        card: Card,
        signals: Boolean,
    ): TressetteAction {
        val signal = if (signals && observation.current.isEmpty()) signalFor(card, observation.seat, legal) else null
        return TressetteAction.Play(observation.seat, card.id, signal)
    }

    private fun search(
        worlds: Int,
        careful: Boolean,
        exact: Boolean,
        prior: Double,
    ): Agent<TressetteObservation, TressetteAction> = Agent { observation, budget, random ->
        val legal = observation.legalPlays()
        require(legal.isNotEmpty()) { "non è il turno di questo posto" }
        val situation = situationOf(observation)
        val candidates = distinct(situation.playable)
        val chosen = if (candidates.size == 1) {
            candidates[0]
        } else {
            val determinizer = Determinizer(observation)
            val players = observation.config.players
            // Finale a carte quasi esaurite: si esplora tutto l'albero di ogni mondo.
            val endgame = exact && observation.stockSize == 0 && observation.hand.size <= if (players == 4) 4 else 6
            val actions: List<TressetteAction> = candidates.map { TressetteAction.Play(observation.seat, it.id) }
            val action = MonteCarlo.choose(
                model = TressetteWorld(careful, observation.voids()),
                seat = observation.seat,
                candidates = actions,
                worlds = budget.iterations(if (endgame) worlds / 2 else worlds),
                sample = determinizer::sample,
                clock = budget.clock(),
                random = random,
                exact = { endgame },
                prior = { candidate ->
                    val id = (candidate as TressetteAction.Play).card
                    prior * expertScore(situation, observation.hand.first { it.id == id })
                },
            ) as TressetteAction.Play
            observation.hand.first { it.id == action.card }
        }
        play(observation, legal, chosen, signals = true)
    }
}
