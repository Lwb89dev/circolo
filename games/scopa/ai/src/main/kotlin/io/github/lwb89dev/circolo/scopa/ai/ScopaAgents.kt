package io.github.lwb89dev.circolo.scopa.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.scopa.ScopaAction
import io.github.lwb89dev.circolo.scopa.ScopaObservation

object ScopaAgents {

    fun of(difficulty: Difficulty): Agent<ScopaObservation, ScopaAction.Play> = when (difficulty) {
        Difficulty.BEGINNER -> BeginnerAgent()
        Difficulty.CASUAL -> CasualAgent()
        Difficulty.EXPERT -> ExpertAgent()
        Difficulty.MASTER -> MonteCarloAgent(worlds = 24, careful = false, solveEndgame = false, prior = 0.8)
        Difficulty.CHAMPION -> MonteCarloAgent(worlds = 384, careful = true, solveEndgame = true, prior = 0.2)
    }

    /**
     * Alternative not offered to the user, kept in the benchmark as a comparison: in Scopa it did not beat the Monte
     * Carlo of the Champion level and it is slower.
     */
    fun experimental(name: String): Agent<ScopaObservation, ScopaAction.Play> = when (name) {
        "ismcts" -> IsmctsAgent(iterations = 3_000)
        else -> error("unknown variant: $name")
    }
}
