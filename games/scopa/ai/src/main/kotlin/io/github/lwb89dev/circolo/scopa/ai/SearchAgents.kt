package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.InformationSetMcts
import io.github.lwb89dev.circolo.ai.ThinkingBudget
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaObservation
import kotlin.random.Random

/**
 * Monte Carlo su mondi compatibili: ogni mossa candidata è provata negli stessi
 * mondi (numeri casuali comuni) e si sceglie quella con l'esito medio migliore.
 *
 * @param worlds mondi simulati
 * @param careful politica di simulazione più attenta
 * @param solveEndgame nell'ultima distribuzione calcola il finale esatto per ogni mondo
 * @param prior peso dell'euristica del livello Esperto, utile a distinguere mosse equivalenti
 */
internal class MonteCarloAgent(
    private val worlds: Int,
    private val careful: Boolean,
    private val solveEndgame: Boolean,
    private val prior: Double,
) : Agent<ScopaObservation, ScopaAction.Play> {

    private val expert = ExpertAgent()

    override fun decide(observation: ScopaObservation, budget: ThinkingBudget, random: Random): ScopaAction.Play {
        val candidates = observation.candidates()
        if (candidates.size == 1) return candidates[0].action
        val clock = budget.clock()
        val determinizer = Determinizer(observation, inference = true)
        val knowledge = Knowledge(observation)
        val totals = DoubleArray(candidates.size) { prior * expert.score(knowledge, candidates[it]) }
        val team = observation.team
        // Finale esatto: a mazzo finito restano al massimo tre carte a testa.
        val exact = solveEndgame && observation.stockSize == 0
        // In due, a mazzo finito, le carte ignote sono tutte dell'avversario: un solo mondo.
        val count = when {
            exact && observation.config.players == 2 -> 1
            exact -> budget.iterations(worlds / 2)
            else -> budget.iterations(worlds)
        }
        val sums = DoubleArray(candidates.size)
        var done = 0
        while (done < count && !(done > 0 && clock.expired())) {
            val world = determinizer.sample(random)
            val seed = random.nextLong()
            candidates.forEachIndexed { index, candidate ->
                val next = world.play(candidate.action)
                sums[index] += if (exact) {
                    EndgameSolver.value(next, team)
                } else {
                    Playout.run(next, Random(seed), careful).utility(team)
                }
            }
            done++
        }
        return candidates.indices.maxBy { sums[it] / done + totals[it] }.let { candidates[it].action }
    }
}

/** Information Set MCTS: alternativa confrontata nel benchmark. */
internal class IsmctsAgent(private val iterations: Int) : Agent<ScopaObservation, ScopaAction.Play> {
    private val search = InformationSetMcts(ScopaSearchModel())

    override fun decide(observation: ScopaObservation, budget: ThinkingBudget, random: Random): ScopaAction.Play {
        val actions = observation.legalPlays()
        if (actions.size == 1) return actions[0]
        val determinizer = Determinizer(observation, inference = true)
        return search.search(actions, budget.iterations(iterations), budget.clock(), random) {
            determinizer.sample(it)
        }.first().action
    }
}
