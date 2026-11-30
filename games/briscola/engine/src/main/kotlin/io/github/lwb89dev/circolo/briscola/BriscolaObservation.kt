package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.cards.Card
import kotlinx.serialization.Serializable

/**
 * Tutto e solo ciò che un giocatore seduto al posto [seat] può sapere: la propria
 * mano e quanto è stato pubblico. Mancano le mani altrui e l'ordine del mazzo.
 *
 * Nella Briscola a quattro non sono previsti segni o parole tra compagni.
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
    /** Carte ancora da pescare, compresa la briscola scoperta. */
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

    /** La briscola scoperta è ancora in fondo al mazzo. */
    val trumpInStock: Boolean get() = stockSize > 0

    /** Chi ha ora in mano la briscola scoperta, se tutti l'hanno vista pescare. */
    val trumpHolder: Int?
        get() = trumpDrawnBy?.takeIf { holder ->
            trump != null && tricks.none { t -> t.plays.any { it.card == trump } } &&
                current.none { it.card == trump } && handSizes[holder] > 0
        }

    /** Punti presi finora da una squadra in questa mano. */
    fun points(team: Int): Int = tricks.filter { config.teamOf(it.winner) == team }.sumOf { it.points }

    /** Le carte la cui posizione è ignota: mani altrui e mazzo coperto. */
    fun unseen(): List<Card> {
        val known = HashSet<Int>()
        hand.forEach { known.add(it.id.value) }
        current.forEach { known.add(it.card.id.value) }
        tricks.forEach { trick -> trick.plays.forEach { known.add(it.card.id.value) } }
        // La briscola scoperta è nota finché sta sotto il mazzo o nella mano di chi l'ha presa.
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
