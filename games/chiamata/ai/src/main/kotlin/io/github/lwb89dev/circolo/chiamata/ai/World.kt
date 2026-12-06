package io.github.lwb89dev.circolo.chiamata.ai

import io.github.lwb89dev.circolo.ai.WorldModel
import io.github.lwb89dev.circolo.chiamata.ChiamataAction
import io.github.lwb89dev.circolo.chiamata.ChiamataObservation
import io.github.lwb89dev.circolo.chiamata.ChiamataPhase
import io.github.lwb89dev.circolo.chiamata.ChiamataRules
import io.github.lwb89dev.circolo.chiamata.ChiamataState
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Outcome
import kotlin.math.sign
import kotlin.random.Random

/** The two sides of a hand in a hypothesised world: the caller with the partner against the other three. */
internal fun sideOf(state: ChiamataState): Set<Int> = setOf(requireNotNull(state.caller), requireNotNull(state.partner))

/** Who the mover plays with, in a world where everything is known. */
internal fun alliesOf(state: ChiamataState, seat: Int): Set<Int> {
    val side = sideOf(state)
    return if (seat in side) side - seat else (state.hands.indices.toSet() - side - seat)
}

/** Simulations go through the same rules as the real game, with everyone moving by the same policy. */
internal class ChiamataWorld(private val noise: Double) : WorldModel<ChiamataState, ChiamataAction> {

    override fun player(state: ChiamataState): Int = if (state.phase == ChiamataPhase.PLAYING) state.turn else -1

    override fun actions(state: ChiamataState): List<ChiamataAction> = ChiamataRules.legalActions(state)

    override fun next(state: ChiamataState, action: ChiamataAction): ChiamataState =
        when (val outcome = ChiamataRules.apply(state, action)) {
            is Outcome.Accepted -> outcome.state
            is Outcome.Rejected -> error("illegal move in simulation: ${outcome.violation.code}")
        }

    /** Making the bid counts most; the margin tells the rest apart. */
    override fun value(state: ChiamataState, seat: Int): Double {
        val result = requireNotNull(state.lastHand)
        val side = setOf(result.caller, result.partner)
        val margin = (result.points - result.bid) / TOTAL
        val ours = result.made.let { if (it) 1.0 else -1.0 } + margin
        return if (seat in side) ours else -ours
    }

    override fun sameSide(a: Int, b: Int): Boolean = a == b

    override fun policy(state: ChiamataState, random: Random): ChiamataAction {
        val seat = state.turn
        val hand = state.hands[seat]
        val card = when {
            hand.size > 1 && random.nextDouble() < noise -> hand[random.nextInt(hand.size)]
            else -> {
                val unseen = ArrayList<Card>()
                state.hands.forEachIndexed { other, cards -> if (other != seat) unseen.addAll(cards) }
                choose(hand, state.current, requireNotNull(state.called).suit!!, alliesOf(state, seat), state.config.players, unseen)
            }
        }
        return ChiamataAction.Play(seat, card.id)
    }

    private companion object {
        const val TOTAL = 120.0
    }
}

/** Builds the worlds compatible with what the player at [observation]'s seat knows, from the first card of the hand. */
internal class Determinizer(private val observation: ChiamataObservation) {

    private val unseen: List<Card> = observation.unseen()

    /** The hidden cards dealt at random to the other seats, according to how many they hold. */
    private fun hands(random: Random): List<List<Card>> {
        val cards = unseen.shuffled(random)
        var index = 0
        return List(observation.config.players) { seat ->
            if (seat == observation.seat) {
                observation.hand
            } else {
                cards.subList(index, index + observation.handSizes[seat]).also { index += observation.handSizes[seat] }
            }
        }
    }

    /** The state of a world dealt at random, with the called card [called] and the caller [caller]. */
    private fun stateOf(hands: List<List<Card>>, caller: Int, called: Card, bid: Int, turn: Int): ChiamataState {
        // The partner is whoever holds the called card; once it is out, it is known.
        val holder = hands.indexOfFirst { hand -> hand.any { it.id == called.id } }
        val partner = observation.revealedPartner ?: holder.takeIf { it >= 0 } ?: caller
        return ChiamataState(
            config = observation.config,
            phase = ChiamataPhase.PLAYING,
            handIndex = observation.handIndex,
            dealer = observation.dealer,
            turn = turn,
            hands = hands,
            highBid = bid,
            highBidder = caller,
            caller = caller,
            called = called,
            partner = partner,
            revealed = observation.revealedPartner != null,
            current = observation.current,
            tricks = observation.tricks,
            scores = observation.scores,
        )
    }

    /** A world to play on from the current position, for the hand in progress. */
    fun sample(random: Random): ChiamataState = stateOf(
        hands(random), requireNotNull(observation.caller), requireNotNull(observation.called),
        requireNotNull(observation.highBid), observation.turn,
    )

    /**
     * One world dealt at random and, in it, the start of the hand for each of the calls to size up: the first lead is
     * that of the seat after the dealer. All the states share the same deal.
     */
    fun forCalls(random: Random, caller: Int, calls: List<Card>, bid: Int): List<ChiamataState> {
        val hands = hands(random)
        val lead = observation.config.nextSeat(observation.dealer)
        return calls.map { stateOf(hands, caller, it, bid, lead) }
    }
}
