package io.github.lwb89dev.circolo.setteemezzo.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.BudgetClock
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.setteemezzo.SetteAction
import io.github.lwb89dev.circolo.setteemezzo.SetteObservation
import io.github.lwb89dev.circolo.setteemezzo.SetteValues

object SetteAgents {

    fun of(difficulty: Difficulty): Agent<SetteObservation, SetteAction> = Agent { observation, budget, random ->
        require(observation.legalActions().isNotEmpty()) { "it is not this seat's turn" }
        val banker = observation.isBanker
        val hit = when (difficulty) {
            // Stands at a threshold that changes from time to time, often too early or too late.
            Difficulty.BEGINNER -> observation.total() < listOf(6, 8, 10, 12)[random.nextInt(4)]
            // Fixed rule: draw below five.
            Difficulty.CASUAL -> observation.total() < 10
            // Counts cards to decide whether to draw; as banker follows the fixed rule.
            Difficulty.EXPERT ->
                if (banker) observation.total() < 10 else expected(observation, depth = 1, standAt = 10, budget.clock())
            // Looks further ahead, as banker too.
            Difficulty.MASTER -> expected(observation, depth = if (banker) 1 else 5, standAt = 10, budget.clock())
            // Like Master all the way, and imagines the banker reading its face-up cards.
            Difficulty.CHAMPION ->
                expected(observation, depth = 5, standAt = if (banker) 10 else bankerThreshold(observation), budget.clock())
        }
        if (hit) SetteAction.Hit(observation.seat) else SetteAction.Stand(observation.seat)
    }

    /** The banker stands when they think they beat what is visible of mine plus an average face-down card. */
    private fun bankerThreshold(observation: SetteObservation): Int =
        (SetteValues.total(observation.seats[observation.seat].open, observation.config.matta) + 7).coerceIn(9, 12)

    private fun expected(observation: SetteObservation, depth: Int, standAt: Int, clock: BudgetClock): Boolean {
        val (stand, hit) = ExpectedValue(observation, depth, standAt, clock).evaluate()
        return hit > stand
    }
}
