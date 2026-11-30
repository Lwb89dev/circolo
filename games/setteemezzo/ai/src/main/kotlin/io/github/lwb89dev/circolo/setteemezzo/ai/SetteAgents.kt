package io.github.lwb89dev.circolo.setteemezzo.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.BudgetClock
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteValues

object SetteAgents {

    fun of(difficulty: Difficulty): Agent<SetteObservation, SetteAction> = Agent { observation, budget, random ->
        require(observation.legalActions().isNotEmpty()) { "non è il turno di questo posto" }
        val banker = observation.isBanker
        val hit = when (difficulty) {
            // Si ferma a una soglia che cambia di volta in volta, spesso troppo presto o tardi.
            Difficulty.BEGINNER -> observation.total() < listOf(6, 8, 10, 12)[random.nextInt(4)]
            // Regola fissa: si pesca sotto il cinque.
            Difficulty.CASUAL -> observation.total() < 10
            // Conta le carte per decidere se pescare; da banco segue la regola fissa.
            Difficulty.EXPERT ->
                if (banker) observation.total() < 10 else expected(observation, depth = 1, standAt = 10, budget.clock())
            // Guarda più avanti, anche da banco.
            Difficulty.MASTER -> expected(observation, depth = if (banker) 1 else 5, standAt = 10, budget.clock())
            // Come il Maestro fino in fondo, e immagina il banco che legge le sue carte scoperte.
            Difficulty.CHAMPION ->
                expected(observation, depth = 5, standAt = if (banker) 10 else bankerThreshold(observation), budget.clock())
        }
        if (hit) SetteAction.Hit(observation.seat) else SetteAction.Stand(observation.seat)
    }

    /** Il banco si ferma quando crede di superare ciò che si vede di me più una carta coperta media. */
    private fun bankerThreshold(observation: SetteObservation): Int =
        (SetteValues.total(observation.seats[observation.seat].open, observation.config.matta) + 7).coerceIn(9, 12)

    private fun expected(observation: SetteObservation, depth: Int, standAt: Int, clock: BudgetClock): Boolean {
        val (stand, hit) = ExpectedValue(observation, depth, standAt, clock).evaluate()
        return hit > stand
    }
}
