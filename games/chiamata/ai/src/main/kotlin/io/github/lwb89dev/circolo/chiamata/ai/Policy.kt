package io.github.lwb89dev.circolo.chiamata.ai

import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.briscola.PlayedCard
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit

/** How much a card is worth keeping: low means it can be thrown away. Trumps and points are worth keeping. */
internal fun keepValue(card: Card, trump: Suit): Int =
    BriscolaValues.points(card) * 3 + BriscolaValues.strength(card) + if (card.suit == trump) TRUMP_BONUS else 0

/** What to give an ally who is safely taking the trick: highest non-trump points, never wasting a trump. */
private fun dumpCard(hand: List<Card>, trump: Suit, throwAway: Card): Card =
    hand.filter { it.suit != trump && BriscolaValues.points(it) > 0 }
        .maxWithOrNull(compareBy<Card> { BriscolaValues.points(it) }.thenBy { -BriscolaValues.strength(it) })
        ?: throwAway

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
        // An ally is winning: if nobody can take it back, put non-trump points on it.
        val safe = last || (unseen.isNotEmpty() && isBoss(winning.card, unseen) &&
            (winning.card.suit == trump || unseen.none { it.suit == trump }))
        return if (safe) dumpCard(hand, trump, throwAway) else throwAway
    }
    val cheapest = hand.filter { BriscolaValues.beats(it, winning.card, trump) }.minByOrNull { keepValue(it, trump) }
        ?: return throwAway
    val cheapestPoints = BriscolaValues.points(cheapest)
    val safeBeat = last || (unseen.isNotEmpty() && isBoss(cheapest, unseen) &&
        (cheapest.suit == trump || unseen.none { it.suit == trump }))
    val worthTaking = when {
        cheapest.suit == trump ->
            // Do not spend a trump on an empty trick or waste a point-bearing trump on scraps.
            onTable >= WORTH || (cheapestPoints == 0 && onTable >= 2)
        safeBeat ->
            // Nobody can beat it after us: take whenever it secures points or costs nothing.
            onTable + cheapestPoints >= WORTH || cheapestPoints == 0
        else ->
            // Others still play after us and trumps may be out: do not risk a carico on a cheap trick.
            (!BriscolaValues.isCarico(cheapest) && (onTable + cheapestPoints >= WORTH || cheapestPoints == 0)) ||
                onTable >= 10
    }
    return if (worthTaking) cheapest else throwAway
}

/**
 * Tiny tie-breaking preference for Monte Carlo search: strictly smaller than a single Briscola point, so it never
 * overrides a real gain, yet ensures equivalent endgames never dump points onto an enemy trick when a liscio exists.
 */
internal fun playPrior(
    card: Card,
    current: List<PlayedCard>,
    trump: Suit,
    allies: Set<Int>,
    players: Int,
    unseen: List<Card>,
): Double {
    val keep = keepValue(card, trump)
    if (current.isEmpty()) return -keep * PRIOR_STEP
    val winning = BriscolaValues.winning(current, trump)
    val last = current.size == players - 1
    val safeAlly = winning.seat in allies && (last || (unseen.isNotEmpty() && isBoss(winning.card, unseen) &&
        (winning.card.suit == trump || unseen.none { it.suit == trump })))
    if (safeAlly) {
        return if (card.suit != trump && BriscolaValues.points(card) > 0) {
            BriscolaValues.points(card) * 4 * PRIOR_STEP
        } else {
            -keep * PRIOR_STEP
        }
    }
    if (winning.seat !in allies && !BriscolaValues.beats(card, winning.card, trump)) {
        // Losing the trick to a non-ally: strongly prefer throwing low-value lisci over points or trumps.
        return -(BriscolaValues.points(card) * 4 + keep) * PRIOR_STEP
    }
    return -keep * PRIOR_STEP
}

private fun lead(hand: List<Card>, trump: Suit, unseen: List<Card>): Card {
    val trumpsLeft = unseen.any { it.suit == trump }
    // A card nobody can beat takes whatever the others put on it.
    val sure = hand.filter { it.suit != trump && unseen.isNotEmpty() && !trumpsLeft && isBoss(it, unseen) }
    return sure.maxByOrNull { BriscolaValues.points(it) } ?: hand.minBy { keepValue(it, trump) }
}

private const val TRUMP_BONUS = 25
private const val WORTH = 5
private const val PRIOR_STEP = 1e-5
