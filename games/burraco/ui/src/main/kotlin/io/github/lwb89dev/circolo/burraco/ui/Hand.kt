package io.github.lwb89dev.circolo.burraco.ui

import io.github.lwb89dev.circolo.burraco.Melds
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.Rank

enum class SortMode { BY_SUIT, BY_RANK }

/** Wilds first (jokers, then pinelle), then the rest. */
private fun group(card: Card): Int = when {
    card.isJoker -> 0
    card.rank == Rank.TWO -> 1
    else -> 2
}

private fun rankOrder(card: Card): Int = card.rank?.let { if (it == Rank.ACE) Melds.ACE_HIGH else Melds.position(it) } ?: 0

fun sortHand(cards: List<Card>, mode: SortMode): List<Card> = cards.sortedWith(
    when (mode) {
        SortMode.BY_SUIT -> compareBy(::group, { it.suit?.ordinal ?: 0 }, ::rankOrder)
        SortMode.BY_RANK -> compareBy(::group, ::rankOrder, { it.suit?.ordinal ?: 0 })
    },
)

/**
 * The hand as laid out: according to [mode] until the player moves something, then in the order [custom], with new
 * cards at the end.
 */
fun ordered(hand: List<Card>, mode: SortMode, custom: List<CardId>): List<Card> {
    if (custom.isEmpty()) return sortHand(hand, mode)
    val byId = hand.associateBy { it.id }
    val kept = custom.mapNotNull { byId[it] }
    return kept + sortHand(hand.filterNot { it.id in custom }, mode)
}
