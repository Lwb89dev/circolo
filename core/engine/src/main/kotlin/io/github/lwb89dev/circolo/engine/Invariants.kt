package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.Card

object Invariants {
    /**
     * Ogni carta del mazzo deve stare in esattamente un posto.
     * Restituisce la descrizione dei problemi trovati (vuota se è tutto in regola).
     */
    fun cardConservation(deck: List<Card>, zones: Map<String, List<Card>>): List<String> = buildList {
        val seen = HashMap<Int, String>()
        val byId = deck.associateBy { it.id.value }
        zones.forEach { (zone, cards) ->
            cards.forEach { card ->
                val expected = byId[card.id.value]
                if (expected == null) add("carta estranea al mazzo in $zone: $card")
                else if (expected != card) add("faccia alterata in $zone: $card invece di $expected")
                val previous = seen.put(card.id.value, zone)
                if (previous != null) add("carta duplicata: $card in $previous e in $zone")
            }
        }
        deck.filterNot { it.id.value in seen }.forEach { add("carta scomparsa: $it") }
    }
}
