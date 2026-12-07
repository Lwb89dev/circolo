package io.github.lwb89dev.circolo.chiamata.ui

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardFace
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import org.junit.Assert.assertEquals
import org.junit.Test

class HandSortTest {

    private fun card(id: Int, suit: Suit, rank: Rank) = Card(CardId(id), CardFace.Suited(suit, rank))

    private val dealt = listOf(
        card(1, Suit.SWORDS, Rank.FOUR),
        card(2, Suit.COINS, Rank.THREE),
        card(3, Suit.CLUBS, Rank.ACE),
        card(4, Suit.CUPS, Rank.SEVEN),
        card(5, Suit.SWORDS, Rank.KING),
        card(6, Suit.COINS, Rank.JACK),
        card(7, Suit.CUPS, Rank.KNIGHT),
        card(8, Suit.CLUBS, Rank.TWO),
    )

    @Test
    fun `as dealt preserves exact dealt order`() {
        assertEquals(dealt, sortChiamataHand(dealt, ChiamataHandSort.AS_DEALT))
        assertEquals(dealt, sortChiamataHand(dealt, ChiamataHandSort.AS_DEALT, Suit.SWORDS))
    }

    @Test
    fun `by suit groups by suit with strongest first and puts trumps first once called`() {
        val noTrump = sortChiamataHand(dealt, ChiamataHandSort.BY_SUIT)
        assertEquals(
            listOf(
                Suit.COINS to Rank.THREE,
                Suit.COINS to Rank.JACK,
                Suit.CUPS to Rank.KNIGHT,
                Suit.CUPS to Rank.SEVEN,
                Suit.SWORDS to Rank.KING,
                Suit.SWORDS to Rank.FOUR,
                Suit.CLUBS to Rank.ACE,
                Suit.CLUBS to Rank.TWO,
            ),
            noTrump.map { it.suit!! to it.rank!! },
        )

        val swordsTrump = sortChiamataHand(dealt, ChiamataHandSort.BY_SUIT, Suit.SWORDS)
        assertEquals(
            listOf(
                Suit.SWORDS to Rank.KING,
                Suit.SWORDS to Rank.FOUR,
                Suit.COINS to Rank.THREE,
                Suit.COINS to Rank.JACK,
                Suit.CUPS to Rank.KNIGHT,
                Suit.CUPS to Rank.SEVEN,
                Suit.CLUBS to Rank.ACE,
                Suit.CLUBS to Rank.TWO,
            ),
            swordsTrump.map { it.suit!! to it.rank!! },
        )
    }

    @Test
    fun `by points orders from ace and three down to court cards and lisci`() {
        val byPoints = sortChiamataHand(dealt, ChiamataHandSort.BY_POINTS)
        assertEquals(
            listOf(
                Suit.CLUBS to Rank.ACE,
                Suit.COINS to Rank.THREE,
                Suit.SWORDS to Rank.KING,
                Suit.CUPS to Rank.KNIGHT,
                Suit.COINS to Rank.JACK,
                Suit.CUPS to Rank.SEVEN,
                Suit.SWORDS to Rank.FOUR,
                Suit.CLUBS to Rank.TWO,
            ),
            byPoints.map { it.suit!! to it.rank!! },
        )
    }

    @Test
    fun `ofKey decodes known values and falls back to by suit`() {
        assertEquals(ChiamataHandSort.BY_SUIT, ChiamataHandSort.ofKey("BY_SUIT"))
        assertEquals(ChiamataHandSort.BY_POINTS, ChiamataHandSort.ofKey("BY_POINTS"))
        assertEquals(ChiamataHandSort.AS_DEALT, ChiamataHandSort.ofKey("AS_DEALT"))
        assertEquals(ChiamataHandSort.BY_SUIT, ChiamataHandSort.ofKey(null))
        assertEquals(ChiamataHandSort.BY_SUIT, ChiamataHandSort.ofKey("UNKNOWN"))
    }
}
