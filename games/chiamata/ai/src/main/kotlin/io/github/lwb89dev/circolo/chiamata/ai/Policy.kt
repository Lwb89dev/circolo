package io.github.lwb89dev.circolo.chiamata.ai

import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit

/** How much a card is worth keeping: low means it can be thrown away. Trumps and points are worth keeping. */
internal fun keepValue(card: Card, trump: Suit): Int =
    BriscolaValues.points(card) * 3 + BriscolaValues.strength(card) + if (card.suit == trump) TRUMP_BONUS else 0

/** What to give an ally who is taking the trick: points, but never trumps if there is another way. */
private fun dumpValue(card: Card, trump: Suit): Int =
    BriscolaValues.points(card) * 10 - (if (card.suit == trump) TRUMP_BONUS * 10 else 0) - BriscolaValues.strength(card)

/** Nobody still hidden holds a higher card of the same suit. */
internal fun isBoss(card: Card, unseen: List<Card>): Boolean =
    unseen.none { it.suit == card.suit && BriscolaValues.strength(it) > BriscolaValues.strength(card) }

/**
 * The move of a player who knows who is on their side: [allies] are the seats known to play for the same side. With
 * [unseen] (the cards not yet in view) it also counts what is left.
 */
internal fun choose(
    hand: List<Card>,
    current: List<PlayedCard>,
    trump: Suit,
    allies: Set<Int>,
    players: Int,
    unseen: List<Card> = emptyList(),
): Card {
    if (hand.size == 1) return hand[0]
    if (current.isEmpty()) return lead(hand, trump, unseen)
    val winning = BriscolaValues.winning(current, trump)
    val last = current.size == players - 1
    val onTable = current.sumOf { BriscolaValues.points(it.card) }
    val throwAway = hand.minBy { keepValue(it, trump) }
    if (winning.seat in allies) {
        // An ally is winning: if nobody can take it back, put points on it.
        val safe = last || (unseen.isNotEmpty() && isBoss(winning.card, unseen) &&
            (winning.card.suit == trump || unseen.none { it.suit == trump }))
        return if (safe) hand.maxBy { dumpValue(it, trump) } else throwAway
    }
    val cheapest = hand.filter { BriscolaValues.beats(it, winning.card, trump) }.minByOrNull { keepValue(it, trump) }
        ?: return throwAway
    // Worth taking when there are points on the table, or when it costs almost nothing.
    return if (onTable + BriscolaValues.points(cheapest) >= WORTH || BriscolaValues.points(cheapest) == 0) {
        cheapest
    } else {
        throwAway
    }
}

private fun lead(hand: List<Card>, trump: Suit, unseen: List<Card>): Card {
    val trumpsLeft = unseen.any { it.suit == trump }
    // A card nobody can beat takes whatever the others put on it.
    val sure = hand.filter { it.suit != trump && unseen.isNotEmpty() && !trumpsLeft && isBoss(it, unseen) }
    return sure.maxByOrNull { BriscolaValues.points(it) } ?: hand.minBy { keepValue(it, trump) }
}

private const val TRUMP_BONUS = 25
private const val WORTH = 5
