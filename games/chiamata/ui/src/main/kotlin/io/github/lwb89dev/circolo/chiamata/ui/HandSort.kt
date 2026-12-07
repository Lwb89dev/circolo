package io.github.lwb89dev.circolo.chiamata.ui

import androidx.compose.runtime.compositionLocalOf
import io.github.lwb89dev.circolo.briscola.BriscolaValues
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Suit

/** How the player chooses to arrange cards in hand in Briscola chiamata (Briscola in 5). */
enum class ChiamataHandSort {
    /** Grouped by suit (with trumps first once called), strongest card first within each suit. */
    BY_SUIT,

    /** Ordered by point value descending (Ace, Three, King, Knight/Queen, Jack, then 7 down to 2). */
    BY_POINTS,

    /** Kept in the exact order in which the cards were dealt. */
    AS_DEALT,
    ;

    companion object {
        fun ofKey(key: String?): ChiamataHandSort = entries.firstOrNull { it.name == key } ?: BY_SUIT
    }
}

/** Arranges [cards] according to [mode]; [trumpSuit] places trumps first when sorting by suit or breaking ties. */
fun sortChiamataHand(cards: List<Card>, mode: ChiamataHandSort, trumpSuit: Suit? = null): List<Card> {
    fun suitOrder(card: Card): Int = when {
        trumpSuit != null && card.suit == trumpSuit -> -1
        else -> card.suit?.ordinal ?: 9
    }
    return when (mode) {
        ChiamataHandSort.AS_DEALT -> cards
        ChiamataHandSort.BY_SUIT -> cards.sortedWith(compareBy(::suitOrder, { -BriscolaValues.strength(it) }))
        ChiamataHandSort.BY_POINTS -> cards.sortedWith(
            compareByDescending<Card>(BriscolaValues::points)
                .thenByDescending(BriscolaValues::strength)
                .thenBy(::suitOrder),
        )
    }
}

/** Current hand sort preference and updater, provided to the setup screen without altering shared game config. */
data class ChiamataHandSortState(
    val sort: ChiamataHandSort = ChiamataHandSort.BY_SUIT,
    val onChange: (ChiamataHandSort) -> Unit = {},
)

val LocalChiamataHandSort = compositionLocalOf { ChiamataHandSortState() }
