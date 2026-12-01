package io.github.lwb89dev.circolo.scala40.ai

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.scala40.Melds
import kotlin.math.abs

/** Two cards that can be in the same meld with a third one. */
internal fun related(a: Card, b: Card): Boolean {
    if (a.isJoker || b.isJoker) return false
    if (a.rank == b.rank) return a.suit != b.suit
    if (a.suit != b.suit) return false
    val pa = Melds.position(a.rank!!)
    val pb = Melds.position(b.rank!!)
    // The ace also goes above the king.
    val high = if (a.rank == Rank.ACE) abs(Melds.ACE_HIGH - pb) else if (b.rank == Rank.ACE) abs(Melds.ACE_HIGH - pa) else 99
    return minOf(abs(pa - pb), high) in 1..2
}
