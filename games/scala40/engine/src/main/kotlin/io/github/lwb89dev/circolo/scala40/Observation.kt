package io.github.lwb89dev.circolo.scala40

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import kotlinx.serialization.Serializable

/**
 * Tutto e solo ciò che il posto [seat] può sapere: la propria mano, il tavolo,
 * il pozzo degli scarti e le carte che gli altri hanno preso dal pozzo.
 */
@Serializable
data class ScalaObservation(
    val config: ScalaConfig,
    val seat: Int,
    val phase: ScalaPhase,
    val handIndex: Int,
    val dealer: Int,
    val turn: Int,
    val hand: List<Card>,
    val handSizes: List<Int>,
    val stockSize: Int,
    val discard: List<Card>,
    val melds: List<Meld>,
    val opened: List<Boolean>,
    val obligations: List<CardId>,
    /** Per ogni posto, le carte che si sa avere in mano. */
    val known: List<List<Card>>,
    val turnsCompleted: Int,
    val reshuffles: Int,
    val scores: List<Int>,
    val active: List<Boolean>,
    val lastHand: ScalaHandResult?,
    val winner: Int?,
) {
    /**
     * La stessa situazione come stato delle regole, con le carte nascoste lasciate
     * vuote: basta a controllare le mosse del proprio turno senza vedere nulla.
     */
    fun asState(): ScalaState = ScalaState(
        config = config,
        phase = phase,
        handIndex = handIndex,
        dealer = dealer,
        turn = turn,
        discard = discard,
        hands = List(config.players) { if (it == seat) hand else emptyList() },
        melds = melds,
        opened = opened,
        obligations = obligations,
        shown = known.map { cards -> cards.map { it.id } },
        turnsCompleted = turnsCompleted,
        reshuffles = reshuffles,
        scores = scores,
        active = active,
        // Un mazzo segnaposto: conta solo che non sia vuoto per poter pescare.
        stock = if (stockSize > 0) listOf(PLACEHOLDER) else emptyList(),
    )

    fun topDiscard(): Card? = discard.lastOrNull()

    /** Le carte di cui non si conosce la posizione. */
    fun unseen(): List<Card> {
        val visible = HashSet<Int>()
        hand.forEach { visible.add(it.id.value) }
        discard.forEach { visible.add(it.id.value) }
        melds.forEach { meld -> meld.cards.forEach { visible.add(it.id.value) } }
        known.forEach { cards -> cards.forEach { visible.add(it.id.value) } }
        return ScalaRules.deck(config).filterNot { it.id.value in visible }
    }

    companion object {
        private val PLACEHOLDER = Card(CardId(-1), io.github.lwb89dev.circolo.cards.CardFace.Joker(0))

        fun of(state: ScalaState, seat: Int): ScalaObservation {
            val byId = ScalaRules.deck(state.config).associateBy { it.id }
            return ScalaObservation(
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
                opened = state.opened,
                obligations = if (seat == state.turn) state.obligations else emptyList(),
                known = state.shown.mapIndexed { owner, ids ->
                    if (owner == seat) emptyList() else ids.map { byId.getValue(it) }
                },
                turnsCompleted = state.turnsCompleted,
                reshuffles = state.reshuffles,
                scores = state.scores,
                active = state.active,
                lastHand = state.lastHand,
                winner = state.winner,
            )
        }
    }
}
