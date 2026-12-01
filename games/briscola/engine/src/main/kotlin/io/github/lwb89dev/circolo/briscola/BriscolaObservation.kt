package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.cards.Card
import kotlinx.serialization.Serializable

/**
 * All and only what a player at seat [seat] can know: their own hand and what has been made public. Other hands and
 * the order of the deck are missing.
 *
 * In four-player Briscola no signals or words between partners are provided.
 */
@Serializable
data class BriscolaObservation(
    val config: BriscolaConfig,
    val seat: Int,
    val phase: BriscolaPhase,
    val handIndex: Int,
    val dealer: Int,
    val turn: Int,
    val hand: List<Card>,
    val handSizes: List<Int>,
    /** Cards still to be drawn, the face-up trump included. */
    val stockSize: Int,
    val trump: Card?,
    val trumpDrawnBy: Int?,
    val current: List<PlayedCard>,
    val tricks: List<Trick>,
    val handsWon: List<Int>,
    val lastHand: HandResult?,
    val winner: Int?,
) {
    val team: Int get() = config.teamOf(seat)

    fun legalPlays(): List<BriscolaAction.Play> =
        if (phase == BriscolaPhase.PLAYING && turn == seat) hand.map { BriscolaAction.Play(seat, it.id) } else emptyList()

    /** The face-up trump is still at the bottom of the deck. */
    val trumpInStock: Boolean get() = stockSize > 0

    /** Who now holds the face-up trump, if everyone saw it being drawn. */
    val trumpHolder: Int?
        get() = trumpDrawnBy?.takeIf { holder ->
            trump != null && tricks.none { t -> t.plays.any { it.card == trump } } &&
                current.none { it.card == trump } && handSizes[holder] > 0
        }

    /** Points taken so far by a team in this hand. */
    fun points(team: Int): Int = tricks.filter { config.teamOf(it.winner) == team }.sumOf { it.points }

    /** Cards whose position is unknown: other hands and the face-down deck. */
    fun unseen(): List<Card> {
        val known = HashSet<Int>()
        hand.forEach { known.add(it.id.value) }
        current.forEach { known.add(it.card.id.value) }
        tricks.forEach { trick -> trick.plays.forEach { known.add(it.card.id.value) } }
        // The face-up trump is known while it is under the deck or in the hand of whoever took it.
        val knownTrump = trump != null && (trumpInStock || trumpHolder != null)
        if (knownTrump) known.add(trump.id.value)
        return BriscolaRules.deck(config).filterNot { it.id.value in known }
    }

    companion object {
        fun of(state: BriscolaState, seat: Int): BriscolaObservation = BriscolaObservation(
            config = state.config,
            seat = seat,
            phase = state.phase,
            handIndex = state.handIndex,
            dealer = state.dealer,
            turn = state.turn,
            hand = state.hands[seat],
            handSizes = state.hands.map { it.size },
            stockSize = state.stock.size,
            trump = state.trump,
            trumpDrawnBy = state.trumpDrawnBy,
            current = state.current,
            tricks = state.tricks,
            handsWon = state.handsWon,
            lastHand = state.lastHand,
            winner = state.winner,
        )
    }
}
