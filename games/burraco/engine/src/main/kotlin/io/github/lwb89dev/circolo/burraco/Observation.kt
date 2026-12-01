package io.github.lwb89dev.circolo.burraco

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.CardId
import kotlinx.serialization.Serializable

/**
 * All and only what seat [seat] can know: its own hand, the table, the discard pile and the cards others picked up
 * from it.
 */
@Serializable
data class BurracoObservation(
    val config: BurracoConfig,
    val seat: Int,
    val phase: BurracoPhase,
    val handIndex: Int,
    val dealer: Int,
    val turn: Int,
    val hand: List<Card>,
    val handSizes: List<Int>,
    val stockSize: Int,
    val discard: List<Card>,
    val melds: List<Meld>,
    val taken: List<Boolean>,
    /** For each seat, the cards known to be in hand. */
    val known: List<List<Card>>,
    val lockedDiscard: CardId?,
    val meldedThisTurn: Boolean,
    val idleSwaps: Int,
    val lastTurn: Boolean,
    val scores: List<Int>,
    val lastHand: BurracoHandResult?,
    val winner: Int?,
) {
    val side: Int get() = config.side(seat)

    /**
     * The same situation as a rules state, with placeholder cards where nothing can be seen: enough to check the
     * moves of one's own turn.
     */
    fun asState(): BurracoState = BurracoState(
        config = config,
        phase = phase,
        handIndex = handIndex,
        dealer = dealer,
        turn = turn,
        discard = discard,
        hands = List(config.players) { if (it == seat) hand else emptyList() },
        stock = placeholders(stockSize, 0),
        pozzetti = List(taken.count { !it }) { placeholders(BurracoConfig.POZZETTO_SIZE, 200 + 20 * it) },
        taken = taken,
        melds = melds,
        shown = known.map { cards -> cards.map { it.id } },
        lockedDiscard = lockedDiscard,
        meldedThisTurn = meldedThisTurn,
        idleSwaps = idleSwaps,
        lastTurn = lastTurn,
        scores = scores,
    )

    fun topDiscard(): Card? = discard.lastOrNull()

    /** Cards whose position is unknown. */
    fun unseen(): List<Card> {
        val visible = HashSet<Int>()
        hand.forEach { visible.add(it.id.value) }
        discard.forEach { visible.add(it.id.value) }
        melds.forEach { meld -> meld.cards.forEach { visible.add(it.id.value) } }
        known.forEach { cards -> cards.forEach { visible.add(it.id.value) } }
        return BurracoRules.deck(config).filterNot { it.id.value in visible }
    }

    companion object {
        /** Fake cards, with negative ids, for what cannot be seen. */
        private fun placeholders(count: Int, from: Int): List<Card> =
            List(count) { Card(CardId(-1 - from - it), CardFace.Joker(0)) }

        fun of(state: BurracoState, seat: Int): BurracoObservation {
            val byId = BurracoRules.deck(state.config).associateBy { it.id }
            return BurracoObservation(
                config = state.config,
                seat = seat,
                phase = state.phase,
                handIndex = state.handIndex,
                dealer = state.dealer,
                turn = state.turn,
                hand = state.hands[seat],
                handSizes = state.hands.map { it.size },
                stockSize = state.stock.size,
                discard = state.discard,
                melds = state.melds,
                taken = state.taken,
                known = state.shown.mapIndexed { owner, ids ->
                    if (owner == seat) emptyList() else ids.map { byId.getValue(it) }
                },
                lockedDiscard = if (seat == state.turn) state.lockedDiscard else null,
                meldedThisTurn = state.meldedThisTurn,
                idleSwaps = state.idleSwaps,
                lastTurn = state.lastTurn,
                scores = state.scores,
                lastHand = state.lastHand,
                winner = state.winner,
            )
        }
    }
}
