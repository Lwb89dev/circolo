package io.github.lwb89dev.circolo.tressette

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.Serializable

/**
 * Tutto e solo ciò che il posto [seat] può sapere: la propria mano e quanto è
 * stato pubblico (carte giocate, segni, accuse, carte pescate e mostrate).
 */
@Serializable
data class TressetteObservation(
    val config: TressetteConfig,
    val seat: Int,
    val phase: TressettePhase,
    val handIndex: Int,
    val dealer: Int,
    val turn: Int,
    val hand: List<Card>,
    val handSizes: List<Int>,
    val stockSize: Int,
    val current: List<TrickPlay>,
    val tricks: List<Trick>,
    val declarations: List<Declaration>,
    val draws: List<DrawnCard>,
    val totals: List<Int>,
    val lastHand: HandResult?,
    val winner: Int?,
) {
    val team: Int get() = config.teamOf(seat)

    fun legalPlays(): List<TressetteAction.Play> {
        if (phase != TressettePhase.PLAYING || turn != seat) return emptyList()
        return TressetteRules.playable(hand, current).flatMap { card ->
            val signals = if (current.isEmpty()) TressetteRules.signals(config, tricks, hand, card) else emptyList()
            listOf(TressetteAction.Play(seat, card.id)) + signals.map { TressetteAction.Play(seat, card.id, it) }
        }
    }

    private fun allPlays(): List<TrickPlay> = tricks.flatMap { it.plays } + current

    private fun playedCards(): Set<Card> = allPlays().mapTo(HashSet()) { it.card }

    /**
     * Le carte che si sa essere in mano a ciascun altro posto: quelle accusate o
     * pescate e mostrate, finché non vengono giocate.
     */
    fun knownCards(): Map<Int, List<Card>> {
        val played = playedCards()
        val known = HashMap<Int, MutableSet<Card>>()
        declarations.forEach { known.getOrPut(it.seat) { LinkedHashSet() }.addAll(it.cards) }
        draws.forEach { known.getOrPut(it.seat) { LinkedHashSet() }.add(it.card) }
        bussedCards().forEach { (owner, card) -> known.getOrPut(owner) { LinkedHashSet() }.add(card) }
        return known.filterKeys { it != seat }.mapValues { (_, cards) -> cards.filterNot { it in played } }
    }

    /**
     * Chi ha «bussato» ha per certo la carta più alta di quel seme che restava
     * in quel momento: il segno si può dire solo se vero.
     */
    private fun bussedCards(): List<Pair<Int, Card>> {
        val deck = TressetteRules.deck(config)
        val before = HashSet<Card>()
        val result = ArrayList<Pair<Int, Card>>()
        (tricks.map { it.plays } + listOf(current)).forEach { plays ->
            val lead = plays.firstOrNull()
            if (lead != null && lead.signal == Signal.BUSSO) {
                val top = deck.filter { it.suit == lead.card.suit && it != lead.card && it !in before }
                    .maxBy(TressetteValues::strength)
                result.add(lead.seat to top)
            }
            plays.forEach { before.add(it.card) }
        }
        return result
    }

    /**
     * I semi che un posto sicuramente non ha: non ha risposto, oppure ha detto
     * «volo». In due le carte pescate sono mostrate: se dopo ne ha pescata una di
     * quel seme, l'informazione non vale più.
     */
    fun voids(): List<Set<Suit>> {
        val result = List(config.players) { HashSet<Suit>() }
        (tricks.map { it.plays } + listOf(current)).forEachIndexed { index, plays ->
            val led = plays.firstOrNull()?.card?.suit ?: return@forEachIndexed
            plays.forEach { play ->
                if (play.card.suit == led && play.signal != Signal.VOLO) return@forEach
                // Il giro di pesca numero k segue la presa numero k.
                val refilled = draws.drop(index * config.players).any { it.seat == play.seat && it.card.suit == led }
                if (!refilled) result[play.seat].add(led)
            }
        }
        return result
    }

    /** Le carte la cui posizione è ignota: mani altrui (non mostrate) e mazzo. */
    fun unseen(): List<Card> {
        val hidden = HashSet<Card>()
        hidden.addAll(hand)
        hidden.addAll(playedCards())
        knownCards().values.forEach { hidden.addAll(it) }
        return TressetteRules.deck(config).filterNot { it in hidden }
    }

    /** Terzi di punto raccolti finora in questa mano da una squadra. */
    fun thirds(team: Int): Int = tricks.filter { config.teamOf(it.winner) == team }.sumOf { it.thirds }

    companion object {
        fun of(state: TressetteState, seat: Int): TressetteObservation = TressetteObservation(
            config = state.config,
            seat = seat,
            phase = state.phase,
            handIndex = state.handIndex,
            dealer = state.dealer,
            turn = state.turn,
            hand = state.hands[seat],
            handSizes = state.hands.map { it.size },
            stockSize = state.stock.size,
            current = state.current,
            tricks = state.tricks,
            declarations = state.declarations,
            draws = state.draws,
            totals = state.totals,
            lastHand = state.lastHand,
            winner = state.winner,
        )
    }
}
