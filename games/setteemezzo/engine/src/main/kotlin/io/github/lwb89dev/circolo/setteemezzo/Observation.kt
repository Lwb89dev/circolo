package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import kotlinx.serialization.Serializable

/** What is visible of a seat: the face-down card only if it has been shown or is one's own. */
@Serializable
data class SeenHand(
    val hidden: Card?,
    val open: List<Card>,
    val status: SeatStatus,
) {
    val visible: List<Card> get() = listOfNotNull(hidden) + open

    /** Cards in hand, including the unseen face-down one. */
    val size: Int get() = open.size + 1
}

/** All and only what seat [seat] can know. */
@Serializable
data class SetteObservation(
    val config: SetteConfig,
    val seat: Int,
    val phase: SettePhase,
    val handIndex: Int,
    val banker: Int,
    val turn: Int,
    val seats: List<SeenHand>,
    val stockSize: Int,
    val scores: List<Int>,
    val lastHand: SetteHandResult?,
    val winner: Int?,
) {
    val own: List<Card> get() = seats[seat].visible

    val isBanker: Boolean get() = seat == banker

    fun total(): Int = SetteValues.total(own, config.matta)

    fun legalActions(): List<SetteAction> =
        if (phase == SettePhase.PLAYING && turn == seat) {
            listOf(SetteAction.Stand(seat), SetteAction.Hit(seat))
        } else {
            emptyList()
        }

    /** The cards this seat has not seen: deck and others' face-down cards. */
    fun unseen(): List<Card> {
        val known = seats.flatMapTo(HashSet()) { it.visible }
        return SetteRules.deck(config).filterNot { it in known }
    }

    companion object {
        fun of(state: SetteState, seat: Int): SetteObservation = SetteObservation(
            config = state.config,
            seat = seat,
            phase = state.phase,
            handIndex = state.handIndex,
            banker = state.banker,
            turn = state.turn,
            seats = state.seats.mapIndexed { index, hand ->
                SeenHand(
                    hidden = hand.hidden.takeIf { index == seat || hand.revealed },
                    open = hand.open,
                    status = hand.status,
                )
            },
            stockSize = state.stock.size,
            scores = state.scores,
            lastHand = state.lastHand,
            winner = state.winner,
        )
    }
}
