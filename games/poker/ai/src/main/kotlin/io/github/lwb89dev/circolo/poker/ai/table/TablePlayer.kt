package io.github.lwb89dev.circolo.poker.ai.table

import io.github.lwb89dev.circolo.poker.PokerAction
import io.github.lwb89dev.circolo.poker.PokerObservation
import io.github.lwb89dev.circolo.poker.PokerPhase
import io.github.lwb89dev.circolo.poker.PokerVariant
import java.util.concurrent.ConcurrentHashMap
import kotlin.random.Random

/**
 * Bets with the trained network, at any number of players. Returns `null` when there is nothing it can say: a card
 * change, or no network for the game.
 */
class TablePlayer(private val choose: (PokerVariant) -> Net? = ::bundled) {

    fun decide(observation: PokerObservation, random: Random, samples: Int): PokerAction? {
        if (observation.phase != PokerPhase.BETTING) return null
        val net = choose(observation.config.variant) ?: return null
        val look = Situation.look(observation, random, samples)
        val probabilities = Net.softmax(net.forward(look.features), look.legal)
        return Situation.action(observation, pick(probabilities, random))
    }

    /** The strategy is mixed: a move is drawn, leaving out the very rare ones, which are mostly training noise. */
    private fun pick(probabilities: FloatArray, random: Random): Int {
        val kept = FloatArray(probabilities.size) { if (probabilities[it] >= RARE) probabilities[it] else 0f }
        var target = random.nextFloat() * kept.sum()
        for (i in kept.indices) {
            target -= kept[i]
            if (target <= 0f && kept[i] > 0f) return i
        }
        return kept.indices.maxBy { kept[it] }
    }

    companion object {
        private const val RARE = 0.03f

        fun resource(variant: PokerVariant): String = "poker/${if (variant == PokerVariant.TEXAS) "texas" else "italiano"}-table.bin"

        private val loaded = ConcurrentHashMap<PokerVariant, Result<Net>>()

        /** The network bundled with the app, or `null` if missing or made for other inputs. */
        fun bundled(variant: PokerVariant): Net? = loaded.getOrPut(variant) {
            runCatching {
                val name = resource(variant)
                val stream = requireNotNull(TablePlayer::class.java.classLoader?.getResourceAsStream(name)) { name }
                stream.use(Net::read).also { net ->
                    require(net.inputs == Situation.inputs(variant) && net.outputs == Situation.actions(variant)) {
                        "$name was trained for something else"
                    }
                }
            }
        }.getOrNull()
    }
}
