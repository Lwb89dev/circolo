package io.github.lwb89dev.circolo.chiamata.ai

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ChiamataPhase
import io.github.lwb89dev.circolo.cards.Card
import kotlin.random.Random

/**
 * Five levels. Beginner plays almost at random; Casual bids on the value of the hand and plays by simple rules;
 * Expert, Master and Champion size up the bid and the call and choose each card by simulating the hand in worlds
 * compatible with what they see, with more worlds at each level.
 */
object ChiamataAgents {

    fun of(difficulty: Difficulty): Agent<ChiamataObservation, ChiamataAction> = Agent { observation, budget, random ->
        require(
            observation.turn == observation.seat &&
                observation.phase in setOf(ChiamataPhase.BIDDING, ChiamataPhase.CALLING, ChiamataPhase.PLAYING),
        ) { "it is not this seat's turn" }
        when (observation.phase) {
            ChiamataPhase.BIDDING -> when (difficulty) {
                Difficulty.BEGINNER -> beginnerBid(observation, random)
                Difficulty.CASUAL -> heuristicBid(observation, random, eager = false)
                else -> simulatedBid(observation, budget, random, worlds = if (difficulty >= Difficulty.MASTER) 60 else 30)
            }
            ChiamataPhase.CALLING -> when (difficulty) {
                Difficulty.BEGINNER, Difficulty.CASUAL -> heuristicCall(observation)
                else -> simulatedCall(
                    observation, budget, random,
                    worlds = if (difficulty >= Difficulty.MASTER) 80 else 40,
                    alone = difficulty >= Difficulty.MASTER,
                )
            }
            else -> when (difficulty) {
                Difficulty.BEGINNER -> beginnerPlay(observation, random)
                Difficulty.CASUAL -> ChiamataAction.Play(observation.seat, heuristicPlay(observation).id)
                Difficulty.EXPERT -> searchedPlay(observation, budget, random, worlds = 40)
                Difficulty.MASTER -> searchedPlay(observation, budget, random, worlds = 120)
                Difficulty.CHAMPION -> searchedPlay(observation, budget, random, worlds = 300)
            }
        }
    }

    /** Almost never bids, unless there is no choice. */
    private fun beginnerBid(observation: ChiamataObservation, random: Random): ChiamataAction {
        val forced = observation.highBid == null && observation.passed.count { !it } == 1
        return if (forced || random.nextInt(100) < 8) {
            heuristicBid(observation, random, eager = true).let { if (it is ChiamataAction.Pass) lowest(observation) else it }
        } else {
            ChiamataAction.Pass(observation.seat)
        }
    }

    private fun lowest(observation: ChiamataObservation): ChiamataAction =
        ChiamataAction.Bid(observation.seat, io.github.lwb89dev.circolo.chiamata.ChiamataRules.lowestBid(asState(observation)))

    private fun beginnerPlay(observation: ChiamataObservation, random: Random): ChiamataAction {
        val hand = observation.hand
        // Now and then it plays the sensible card; otherwise any non-carico when available.
        return if (random.nextInt(100) < 30) {
            ChiamataAction.Play(observation.seat, heuristicPlay(observation).id)
        } else {
            val quiet = hand.filterNot(BriscolaValues::isCarico).ifEmpty { hand }
            ChiamataAction.Play(observation.seat, quiet[random.nextInt(quiet.size)].id)
        }
    }

    /** The sensible card from what the player knows of who is on their side. */
    private fun heuristicPlay(observation: ChiamataObservation): Card {
        val trump = requireNotNull(observation.trumpSuit)
        return choose(
            observation.hand, observation.current, trump, knownAllies(observation),
            observation.config.players, observation.unseen(),
        )
    }
}

/** The seats this player knows to be on their side. */
internal fun knownAllies(observation: ChiamataObservation): Set<Int> {
    val caller = observation.caller
    val partner = observation.revealedPartner
    return when {
        observation.isAlone -> emptySet()
        observation.isCaller -> setOfNotNull(partner)
        observation.isPartner -> setOfNotNull(caller)
        // An opponent: sure of the caller as an enemy, and of the others once the partner is known.
        partner != null -> (0 until observation.config.players).toSet() - setOfNotNull(caller, partner) - observation.seat
        else -> emptySet()
    }
}

/** Points of a card, for the benchmark and the tests. */
internal fun worth(card: Card): Int = BriscolaValues.points(card)
