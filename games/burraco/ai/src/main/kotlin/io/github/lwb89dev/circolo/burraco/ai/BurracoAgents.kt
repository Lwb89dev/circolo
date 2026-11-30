package io.github.lwb89dev.circolo.burraco.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.burraco.BurracoAction
import io.github.lwb89dev.circolo.burraco.BurracoObservation
import io.github.lwb89dev.circolo.burraco.BurracoPhase

/**
 * Quattro livelli distinti (Principiante, Occasionale, Esperto, Maestro). Il
 * Campione gioca come il Maestro finché non se ne trova uno più forte.
 */
object BurracoAgents {

    /** I livelli che l'app può proporre. */
    const val LEVELS = 4

    fun of(difficulty: Difficulty): Agent<BurracoObservation, BurracoAction> =
        agent(difficulty) { players -> Weights.of(difficulty, players) }

    /**
     * Esperto con pesi diversi, per il benchmark: `wild=80;danger=20;...`.
     * Non fa parte dell'app.
     */
    fun experimental(spec: String): Agent<BurracoObservation, BurracoAction> {
        val values = spec.split(';').associate { it.substringBefore('=') to it.substringAfter('=').toDouble() }
        return agent(Difficulty.EXPERT) { players ->
            val base = Weights.of(Difficulty.EXPERT, players)
            Weights(
                wild = values["wild"] ?: base.wild,
                dirty = values["dirty"] ?: base.dirty,
                danger = values["danger"] ?: base.danger,
                always = values["always"] ?: base.always,
                take = values["take"] ?: base.take,
                junk = values["junk"] ?: base.junk,
                urgentPile = values["urgentPile"] ?: base.urgentPile,
                keep = values["keep"] ?: base.keep,
                points = values["points"] ?: base.points,
                pile = values["pile"] ?: base.pile,
                pozzetto = values["pozzetto"] ?: base.pozzetto,
                growth = values["growth"] ?: base.growth,
            )
        }
    }

    private fun agent(difficulty: Difficulty, weights: (players: Int) -> Weights) =
        Agent<BurracoObservation, BurracoAction> { observation, _, random ->
            require(
                observation.turn == observation.seat &&
                    (observation.phase == BurracoPhase.DRAW || observation.phase == BurracoPhase.PLAY),
            ) { "non è il turno di questo posto" }
            Player(observation, difficulty, random, weights(observation.config.players)).decide()
        }
}
