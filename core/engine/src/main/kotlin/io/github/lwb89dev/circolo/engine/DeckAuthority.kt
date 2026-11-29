package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId

/**
 * Chi decide l'ordine del mazzo. È separato dalle regole perché nel multiplayer
 * cambierà il modello di fiducia (host mazziere, poi eventualmente mescolata
 * verificabile) senza toccare il motore.
 */
fun interface DeckAuthority {
    fun order(shuffleIndex: Int, deck: List<Card>): List<CardId>
}

/** Mescolata riproducibile per le partite locali: stesso seme, stesse smazzate. */
class SeededDeckAuthority(private val seed: Long) : DeckAuthority {
    override fun order(shuffleIndex: Int, deck: List<Card>): List<CardId> {
        // Un generatore nuovo per ogni smazzata: ripristinare una partita
        // non richiede di rigenerare le smazzate precedenti.
        val mixed = SplitMix64(seed + shuffleIndex * -0x61c8864680b583ebL).nextLong()
        return SplitMix64(mixed).shuffled(deck.map(Card::id))
    }
}

/** Smazzate prestabilite, per tutorial e test. */
class ScriptedDeckAuthority(private val orders: List<List<CardId>>) : DeckAuthority {
    override fun order(shuffleIndex: Int, deck: List<Card>): List<CardId> =
        orders.getOrNull(shuffleIndex) ?: error("Nessuna smazzata prevista all'indice $shuffleIndex")
}
