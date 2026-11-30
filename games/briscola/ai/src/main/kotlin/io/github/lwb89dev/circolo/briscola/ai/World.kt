package io.github.lwb89dev.circolo.briscola.ai

import io.github.lwb89dev.circolo.ai.WorldModel
import io.github.lwb89dev.circolo.briscola.BriscolaAction
import io.github.lwb89dev.circolo.briscola.BriscolaObservation
import io.github.lwb89dev.circolo.briscola.BriscolaPhase
import io.github.lwb89dev.circolo.briscola.BriscolaRules
import io.github.lwb89dev.circolo.briscola.BriscolaState
import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.Outcome
import kotlin.math.sign
import kotlin.random.Random

internal fun situationOf(observation: BriscolaObservation): Situation = Situation(
    seat = observation.seat,
    players = observation.config.players,
    hand = observation.hand,
    current = observation.current,
    trumpSuit = observation.trump!!.suit!!,
    unseen = observation.unseen(),
    handSizes = observation.handSizes,
    stockSize = observation.stockSize,
)

/** La stessa situazione vista da chi muove in un mondo ipotizzato. */
private fun situationOf(state: BriscolaState): Situation {
    val seat = state.turn
    val unseen = ArrayList<Card>()
    state.hands.forEachIndexed { other, hand -> if (other != seat) unseen.addAll(hand) }
    unseen.addAll(state.stock)
    return Situation(
        seat = seat,
        players = state.config.players,
        hand = state.hands[seat],
        current = state.current,
        trumpSuit = state.trump!!.suit!!,
        unseen = unseen,
        handSizes = state.hands.map { it.size },
        stockSize = state.stock.size,
    )
}

/** Le simulazioni passano dalle stesse regole della partita vera. */
internal class BriscolaWorld(private val careful: Boolean) : WorldModel<BriscolaState, BriscolaAction> {

    override fun player(state: BriscolaState): Int = if (state.phase == BriscolaPhase.PLAYING) state.turn else -1

    override fun actions(state: BriscolaState): List<BriscolaAction> = BriscolaRules.legalActions(state)

    override fun next(state: BriscolaState, action: BriscolaAction): BriscolaState =
        when (val outcome = BriscolaRules.apply(state, action)) {
            is Outcome.Accepted -> outcome.state
            is Outcome.Rejected -> error("mossa illegale in simulazione: ${outcome.violation.code}")
        }

    /** Conta soprattutto vincere la mano; il margine serve a distinguere il resto. */
    override fun value(state: BriscolaState, seat: Int): Double {
        val points = requireNotNull(state.lastHand).points[state.config.teamOf(seat)]
        val margin = points - BriscolaValues.TOTAL_POINTS / 2
        return margin.sign.toDouble() + margin / BriscolaValues.TOTAL_POINTS.toDouble()
    }

    override fun sameSide(a: Int, b: Int): Boolean = a % 2 == b % 2

    override fun policy(state: BriscolaState, random: Random): BriscolaAction {
        val situation = situationOf(state)
        val card = when {
            situation.hand.size == 1 -> situation.hand[0]
            careful -> expertChoice(situation, random)
            // Un poco di rumore evita simulazioni tutte uguali.
            random.nextDouble() < 0.1 -> situation.hand[random.nextInt(situation.hand.size)]
            else -> casualChoice(situation)
        }
        return BriscolaAction.Play(state.turn, card.id)
    }
}

/**
 * Costruisce mondi plausibili dalla sola osservazione. Chi, potendolo, ha
 * lasciato una presa ricca probabilmente ha poche briscole.
 */
internal class Determinizer(private val observation: BriscolaObservation) {

    private val unseen: List<Card> = observation.unseen()
    private val trumpSuit = observation.trump!!.suit!!
    private val fewTrumps: Set<Int> = (0 until observation.config.players)
        .filter { it != observation.seat && declinedRichTrick(it) }
        .toSet()

    fun sample(random: Random): BriscolaState {
        var world = deal(random)
        var attempts = 0
        while (attempts++ < MAX_ATTEMPTS && implausible(world.hands, random)) world = deal(random)
        return world
    }

    private fun deal(random: Random): BriscolaState {
        val cards = unseen.shuffled(random)
        var index = 0
        fun take(count: Int): List<Card> = cards.subList(index, index + count).also { index += count }
        val trump = observation.trump!!
        val hands = List(observation.config.players) { seat ->
            when {
                seat == observation.seat -> observation.hand
                seat == observation.trumpHolder -> take(observation.handSizes[seat] - 1) + trump
                else -> take(observation.handSizes[seat]).toList()
            }
        }
        val stock = if (observation.trumpInStock) take(observation.stockSize - 1) + trump else emptyList()
        return BriscolaState(
            config = observation.config,
            phase = BriscolaPhase.PLAYING,
            handIndex = observation.handIndex,
            dealer = observation.dealer,
            turn = observation.turn,
            stock = stock,
            trump = trump,
            trumpDrawnBy = observation.trumpDrawnBy,
            hands = hands,
            current = observation.current,
            tricks = observation.tricks,
            handsWon = observation.handsWon,
        )
    }

    private fun implausible(hands: List<List<Card>>, random: Random): Boolean =
        fewTrumps.any { seat -> hands[seat].count { it.suit == trumpSuit } >= 2 && random.nextDouble() < 0.7 }

    private fun declinedRichTrick(seat: Int): Boolean = observation.tricks.takeLast(2).any { trick ->
        val index = trick.plays.indexOfFirst { it.seat == seat }
        if (index <= 0) return@any false
        val before = trick.plays.take(index)
        val leading = BriscolaValues.winning(before, trumpSuit)
        before.sumOf { BriscolaValues.points(it.card) } >= 10 &&
            observation.config.teamOf(leading.seat) != observation.config.teamOf(seat) &&
            !BriscolaValues.beats(trick.plays[index].card, leading.card, trumpSuit)
    }

    private companion object {
        const val MAX_ATTEMPTS = 10
    }
}
