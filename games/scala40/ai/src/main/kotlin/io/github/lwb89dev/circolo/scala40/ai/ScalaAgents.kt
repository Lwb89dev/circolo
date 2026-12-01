package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaPhase

/**
 * Three distinct levels (Beginner, Casual, Expert). The variants tried for two higher levels did not beat Expert:
 * until they do, the app does not offer them.
 */
object ScalaAgents {

    /** The levels the app can offer. */
    val LEVELS = 3

    fun of(difficulty: Difficulty): Agent<ScalaObservation, ScalaAction> = Agent { observation, _, random ->
        require(
            observation.turn == observation.seat &&
                (observation.phase == ScalaPhase.DRAW || observation.phase == ScalaPhase.PLAY),
        ) { "it is not this seat's turn" }
        Player(observation, difficulty, random).decide()
    }
}
