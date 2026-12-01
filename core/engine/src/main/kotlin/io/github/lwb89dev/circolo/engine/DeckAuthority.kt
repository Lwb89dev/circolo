package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId

/**
 * Who decides the order of the deck. It is separate from the rules because multiplayer will change the trust model
 * (dealer host, then possibly a verifiable shuffle) without touching the engine.
 */
fun interface DeckAuthority {
    fun order(shuffleIndex: Int, deck: List<Card>): List<CardId>
}

/** Reproducible shuffle for local games: same seed, same deals. */
class SeededDeckAuthority(private val seed: Long) : DeckAuthority {
    override fun order(shuffleIndex: Int, deck: List<Card>): List<CardId> {
        // A new generator for each deal: restoring a game does not require regenerating the earlier deals.
        val mixed = SplitMix64(seed + shuffleIndex * -0x61c8864680b583ebL).nextLong()
        return SplitMix64(mixed).shuffled(deck.map(Card::id))
    }
}

/** Preset deals, for tutorials and tests. */
class ScriptedDeckAuthority(private val orders: List<List<CardId>>) : DeckAuthority {
    override fun order(shuffleIndex: Int, deck: List<Card>): List<CardId> =
        orders.getOrNull(shuffleIndex) ?: error("No deal planned at index $shuffleIndex")
}
