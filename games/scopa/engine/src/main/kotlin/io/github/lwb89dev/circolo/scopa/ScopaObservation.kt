package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import kotlinx.serialization.Serializable

/**
 * Tutto e solo ciò che un giocatore seduto al posto [seat] può sapere: la propria
 * mano e le informazioni che sono state pubbliche. Mancano le mani altrui e
 * l'ordine del mazzo.
 */
@Serializable
data class ScopaObservation(
    val config: ScopaConfig,
    val seat: Int,
    val phase: ScopaPhase,
    val roundIndex: Int,
    val dealer: Int,
    val turn: Int,
    val deal: Int,
    val hand: List<Card>,
    val handSizes: List<Int>,
    val stockSize: Int,
    val table: List<Card>,
    val openingTable: List<Card>,
    /** Le giocate di questa smazzata, in ordine. */
    val moves: List<PlayedMove>,
    val captured: List<List<Card>>,
    val sweeps: List<Int>,
    val lastCapturingTeam: Int?,
    val totals: List<Int>,
    val lastRound: RoundScore?,
    val winner: Int?,
) {
    val team: Int get() = config.teamOf(seat)

    fun legalPlays(): List<ScopaAction.Play> =
        if (phase == ScopaPhase.PLAYING && turn == seat) ScopaRules.legalPlays(seat, hand, table) else emptyList()

    /** Le carte la cui posizione è ignota: mani altrui e mazzo coperto. */
    fun unseen(): List<Card> {
        val known = HashSet<Int>()
        hand.forEach { known.add(it.id.value) }
        table.forEach { known.add(it.id.value) }
        captured.forEach { pile -> pile.forEach { known.add(it.id.value) } }
        return ScopaRules.deck(config).filterNot { it.id.value in known }
    }

    companion object {
        fun of(state: ScopaState, seat: Int): ScopaObservation = ScopaObservation(
            config = state.config,
            seat = seat,
            phase = state.phase,
            roundIndex = state.roundIndex,
            dealer = state.dealer,
            turn = state.turn,
            deal = state.deal,
            hand = state.hands[seat],
            handSizes = state.hands.map { it.size },
            stockSize = state.stock.size,
            table = state.table,
            openingTable = state.openingTable,
            moves = state.moves,
            captured = state.captured,
            sweeps = state.sweeps,
            lastCapturingTeam = state.lastCapturingTeam,
            totals = state.totals,
            lastRound = state.lastRound,
            winner = state.winner,
        )
    }
}
