package io.github.lwb89dev.circolo.scala40.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.scala40.Meld
import io.github.lwb89dev.circolo.scala40.Melds

enum class SortMode { BY_SUIT, BY_RANK }

private fun rankOrder(card: Card): Int = card.rank?.let(Melds::position) ?: 99

fun sortHand(cards: List<Card>, mode: SortMode): List<Card> = cards.sortedWith(
    when (mode) {
        SortMode.BY_SUIT -> compareBy<Card>({ it.suit?.ordinal ?: 9 }, ::rankOrder)
        SortMode.BY_RANK -> compareBy<Card>(::rankOrder, { it.suit?.ordinal ?: 9 })
    },
)

/**
 * La mano nell'ordine scelto dal giocatore: le carte già disposte restano dove
 * sono, quelle nuove si aggiungono in fondo.
 */
fun ordered(hand: List<Card>, order: List<CardId>): List<Card> {
    // Finché il giocatore non sposta nulla, la mano è ordinata per seme.
    if (order.isEmpty()) return sortHand(hand, SortMode.BY_SUIT)
    val byId = hand.associateBy { it.id }
    val known = order.mapNotNull { byId[it] }
    return known + hand.filterNot { it.id in order }
}

/**
 * La combinazione più alta formabile con **tutte** le carte [cards], in
 * qualsiasi ordine, oppure `null`.
 */
fun arrange(cards: List<Card>): Meld? {
    if (cards.size < 3) return null
    val jokers = cards.filter { it.isJoker }
    if (jokers.size > 1) return null
    val real = cards.filterNot { it.isJoker }
    val orders = ArrayList<List<Card>>()
    orders.add(real)
    // L'asso può stare in testa o in coda.
    val low = real.sortedBy(::rankOrder)
    orders.add(low)
    orders.add(real.sortedBy { if (it.rank == Rank.ACE) Melds.ACE_HIGH else rankOrder(it) })
    val joker = jokers.firstOrNull()
    val candidates = orders.flatMap { order ->
        if (joker == null) {
            listOf(order)
        } else {
            (0..order.size).map { index -> order.toMutableList().also { it.add(index, joker) } }
        }
    }
    return candidates.mapNotNull { Melds.of(it) }.maxByOrNull { it.points }
}
