package io.github.lwb89dev.circolo.chiamata

import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.briscola.Trick
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.Serializable

/**
 * All and only what a player at seat [seat] can know: their own hand, the auction and the call, the cards played
 * and, once the called card is out, who the partner is. Other hands are missing, and so is who holds the called card.
 */
@Serializable
data class ChiamataObservation(
    val config: ChiamataConfig,
    val seat: Int,
    val phase: ChiamataPhase,
    val handIndex: Int,
    val dealer: Int,
    val turn: Int,
    val hand: List<Card>,
    val handSizes: List<Int>,
    val passed: List<Boolean>,
    val highBid: Int?,
    val highBidder: Int?,
    val caller: Int?,
    val called: Card?,
    /** The partner, known to all once the called card has been played. */
    val revealedPartner: Int?,
    val current: List<PlayedCard>,
    val tricks: List<Trick>,
    val scores: List<Int>,
    val lastHand: ChiamataResult?,
    val winner: Int?,
) {
    val trumpSuit: Suit? get() = called?.suit

    val isCaller: Boolean get() = caller == seat

    /** This player holds the called card: the partner, or the caller playing alone. Known only to them. */
    val holdsCalled: Boolean get() = called != null && hand.any { it.id == called.id }

    /** Partner of the caller (not the caller), as far as this player knows. */
    val isPartner: Boolean get() = !isCaller && (holdsCalled || revealedPartner == seat)

    /** The player is alone against four: the caller holding the called card. */
    val isAlone: Boolean get() = isCaller && (holdsCalled || revealedPartner == seat)

    /** The lowest bid the player to move may make. */
    val lowestBid: Int get() = (highBid ?: (ChiamataConfig.MIN_BID - 1)) + 1

    /** Everyone else has passed and nobody has bid: the player to move has to bid. */
    val mustBid: Boolean get() = phase == ChiamataPhase.BIDDING && highBid == null && passed.count { !it } == 1

    fun legalPlays(): List<ChiamataAction.Play> =
        if (phase == ChiamataPhase.PLAYING && turn == seat) hand.map { ChiamataAction.Play(seat, it.id) } else emptyList()

    /** Points taken by a seat in this hand. */
    fun points(seat: Int): Int = tricks.filter { it.winner == seat }.sumOf { it.points }

    /** Cards whose position is unknown: other hands (the called card, too, until it is played). */
    fun unseen(): List<Card> {
        val known = HashSet<Int>()
        hand.forEach { known.add(it.id.value) }
        current.forEach { known.add(it.card.id.value) }
        tricks.forEach { trick -> trick.plays.forEach { known.add(it.card.id.value) } }
        return ChiamataRules.deck(config).filterNot { it.id.value in known }
    }

    companion object {
        fun of(state: ChiamataState, seat: Int): ChiamataObservation = ChiamataObservation(
            config = state.config,
            seat = seat,
            phase = state.phase,
            handIndex = state.handIndex,
            dealer = state.dealer,
            turn = state.turn,
            hand = state.hands[seat],
            handSizes = state.hands.map { it.size },
            passed = state.passed,
            highBid = state.highBid,
            highBidder = state.highBidder,
            caller = state.caller,
            called = state.called,
            revealedPartner = state.partner.takeIf { state.revealed },
            current = state.current,
            tricks = state.tricks,
            scores = state.scores,
            lastHand = state.lastHand,
            winner = state.winner,
        )
    }
}
