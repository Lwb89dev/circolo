package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.scala40.ScalaAction
import io.github.lwb89dev.circolo.scala40.ScalaObservation
import io.github.lwb89dev.circolo.scala40.ScalaPhase

/**
 * Tre livelli distinti (Principiante, Occasionale, Esperto). Le varianti provate
 * per due livelli superiori non hanno battuto l'Esperto: finché non lo faranno,
 * l'app non li offre.
 */
object ScalaAgents {

    /** I livelli che l'app può proporre. */
    val LEVELS = 3

    fun of(difficulty: Difficulty): Agent<ScalaObservation, ScalaAction> = Agent { observation, _, random ->
        require(
            observation.turn == observation.seat &&
                (observation.phase == ScalaPhase.DRAW || observation.phase == ScalaPhase.PLAY),
        ) { "non è il turno di questo posto" }
        Player(observation, difficulty, random).decide()
    }
}
