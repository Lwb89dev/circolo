package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.scala40.Meld
import io.github.lwb89dev.circolo.scala40.MeldFinder
import io.github.lwb89dev.circolo.scala40.Melds
import io.github.lwb89dev.circolo.scala40.ScalaConfig

/** Quanto è lontana una mano dalla chiusura: più basso è meglio. */
internal object HandValue {

    /**
     * Con l'apertura contano le carte rimaste fuori (punti e numero); senza, conta
     * soprattutto quanto manca per arrivare a 40.
     *
     * @param table combinazioni a cui si può attaccare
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
        // Senza apertura: ciò che manca ai 40, poi le carte che non partecipano a nulla.
        val inMelds = melds.sumOf { it.cards.size }
        val pairs = hand.indices.sumOf { i ->
            (i + 1 until hand.size).count { j -> related(hand[i], hand[j]) }
        }
        val high = hand.sumOf(Melds::handPoints)
        return (ScalaConfig.OPENING - total) * 1.5 + (hand.size - inMelds) * 3.0 - pairs * 1.5 - high * 0.15
    }
}
