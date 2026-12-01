package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.Card

object Invariants {
    /**
     * Every card of the deck must be in exactly one place. Returns the description of the problems found (empty if
     * all is well).
     */
    fun cardConservation(deck: List<Card>, zones: Map<String, List<Card>>): List<String> = buildList {
        val seen = HashMap<Int, String>()
        val byId = deck.associateBy { it.id.value }
        zones.forEach { (zone, cards) ->
            cards.forEach { card ->
                val expected = byId[card.id.value]
                if (expected == null) add("card foreign to the deck in $zone: $card")
                else if (expected != card) add("altered face in $zone: $card instead of $expected")
                val previous = seen.put(card.id.value, zone)
                if (previous != null) add("duplicated card: $card in $previous and in $zone")
            }
        }
        deck.filterNot { it.id.value in seen }.forEach { add("missing card: $it") }
    }
}
