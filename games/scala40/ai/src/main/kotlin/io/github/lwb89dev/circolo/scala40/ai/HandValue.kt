package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scala40.Meld
import io.github.lwb89dev.circolo.scala40.MeldFinder
import io.github.lwb89dev.circolo.scala40.Melds
import io.github.lwb89dev.circolo.scala40.ScalaConfig

/** How far a hand is from going out: lower is better. */
internal object HandValue {

    /**
     * After opening, the cards left out count (points and number); before, what mostly counts is how far one is from
     * 40.
     *
     * @param table melds one can lay off on
     */
    fun distance(hand: List<Card>, table: List<Meld>, opened: Boolean): Double {
        val melds = MeldFinder.best(hand, keep = 0) { meld -> meld.cards.sumOf(Melds::handPoints) }
        val total = melds.sumOf { it.points }
        val canOpen = opened || total >= ScalaConfig.OPENING
        val used = if (canOpen) {
            melds.flatMapTo(HashSet()) { meld -> meld.cards.map { it.id.value } }
        } else {
            HashSet()
        }
        val left = hand.filter { card ->
            card.id.value !in used && !(canOpen && !card.isJoker && Melds.fits(card, table + melds))
        }
        val points = left.sumOf(Melds::handPoints)
        if (canOpen) return left.size * 6.0 + points * 0.5
        // Not yet open: what is missing to 40, then the cards that take part in nothing.
        val inMelds = melds.sumOf { it.cards.size }
        val pairs = hand.indices.sumOf { i ->
            (i + 1 until hand.size).count { j -> related(hand[i], hand[j]) }
        }
        val high = hand.sumOf(Melds::handPoints)
        return (ScalaConfig.OPENING - total) * 1.5 + (hand.size - inMelds) * 3.0 - pairs * 1.5 - high * 0.15
    }
}
