package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import kotlinx.serialization.Serializable

/** Ciò che si vede di un posto: la carta coperta solo se è stata mostrata o è la propria. */
@Serializable
data class SeenHand(
    val hidden: Card?,
    val open: List<Card>,
    val status: SeatStatus,
) {
    val visible: List<Card> get() = listOfNotNull(hidden) + open

    /** Carte in mano, compresa quella coperta non vista. */
    val size: Int get() = open.size + 1
}

/** Tutto e solo ciò che il posto [seat] può sapere. */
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

    /** Le carte che questo posto non ha visto: mazzo e carte coperte altrui. */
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
