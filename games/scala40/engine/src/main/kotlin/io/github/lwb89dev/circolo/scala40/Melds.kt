package io.github.lwb89dev.circolo.scala40

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Validity, value and extension of melds. */
object Melds {

    const val ACE_LOW = 1
    const val ACE_HIGH = 14
    private const val MIN_SIZE = 3
    private const val SET_MAX = 4

    /** The position of a card in a run, with the ace low. */
    fun position(rank: Rank): Int = when (rank) {
        Rank.ACE -> 1
        Rank.TWO -> 2
        Rank.THREE -> 3
        Rank.FOUR -> 4
        Rank.FIVE -> 5
        Rank.SIX -> 6
        Rank.SEVEN -> 7
        Rank.EIGHT -> 8
        Rank.NINE -> 9
        Rank.TEN -> 10
        Rank.JACK -> 11
        Rank.QUEEN -> 12
        Rank.KING -> 13
        Rank.KNIGHT -> error("the knight is not in the French deck")
    }

    /** Value in a run: the ace is worth 1 below the two and 11 above the king. */
    fun runPoints(position: Int): Int = when (position) {
        ACE_LOW -> 1
        ACE_HIGH -> 11
        in 11..13 -> 10
        else -> position
    }

    /** Value in a set: ace 11, court cards 10. */
    fun setPoints(rankPosition: Int): Int = when (rankPosition) {
        ACE_LOW, ACE_HIGH -> 11
        in 11..13 -> 10
        else -> rankPosition
    }

    /** Penalty of a card left in hand. */
    fun handPoints(card: Card): Int {
        val rank = card.rank ?: return 25
        return if (rank == Rank.ACE) 11 else minOf(position(rank), 10)
    }

    fun points(meld: Meld): Int = when (meld.kind) {
        MeldKind.SET -> meld.cards.size * setPoints(meld.low)
        MeldKind.RUN -> (meld.low..meld.high).sumOf(::runPoints)
    }

    /**
     * The meld formed by [cards] **in this order**, or `null` if invalid. For a set with a joker, [jokerSuit] is the
     * declared suit (if missing, the first free one).
     */
    fun of(cards: List<Card>, jokerSuit: Suit? = null, id: Int = 0, owner: Int = 0): Meld? {
        if (cards.size < MIN_SIZE || cards.count { it.isJoker } > 1) return null
        if (cards.map { it.id }.toSet().size != cards.size) return null
        val real = cards.filterNot { it.isJoker }
        asSet(cards, real, jokerSuit)?.let { (rank, suit) -> return Meld(id, owner, MeldKind.SET, cards, rank, suit) }
        val low = runStart(cards) ?: return null
        return Meld(id, owner, MeldKind.RUN, cards, low)
    }

    private fun asSet(cards: List<Card>, real: List<Card>, jokerSuit: Suit?): Pair<Int, Suit?>? {
        if (cards.size > SET_MAX) return null
        val rank = real.first().rank!!
        if (real.any { it.rank != rank }) return null
        val suits = real.map { it.suit!! }
        if (suits.toSet().size != suits.size) return null
        if (cards.size == real.size) return position(rank) to null
        val free = Suit.entries - suits.toSet()
        val announced = jokerSuit ?: free.firstOrNull() ?: return null
        return if (announced in free) position(rank) to announced else null
    }

    private fun runStart(cards: List<Card>): Int? {
        val real = cards.withIndex().filterNot { it.value.isJoker }
        val suit = real.first().value.suit
        if (real.any { it.value.suit != suit }) return null
        // The ace can be low or high: both readings of the first constraint are tried.
        val starts = real.first().let { (index, card) ->
            positions(card.rank!!).map { it - index }
        }
        return starts.firstOrNull { start ->
            start >= ACE_LOW && start + cards.size - 1 <= ACE_HIGH &&
                real.all { (index, card) -> start + index in positions(card.rank!!) }
        }
    }

    private fun positions(rank: Rank): List<Int> =
        if (rank == Rank.ACE) listOf(ACE_LOW, ACE_HIGH) else listOf(position(rank))

    /** [meld] with [card] added, or `null` if impossible. */
    fun attach(meld: Meld, card: Card, high: Boolean = true): Meld? {
        if (meld.cards.any { it.id == card.id }) return null
        if (card.isJoker && meld.hasJoker) return null
        return when (meld.kind) {
            MeldKind.SET -> attachToSet(meld, card)
            MeldKind.RUN -> attachToRun(meld, card, high)
        }
    }

    private fun attachToSet(meld: Meld, card: Card): Meld? {
        if (meld.cards.size >= SET_MAX) return null
        val suits = meld.cards.filterNot { it.isJoker }.map { it.suit!! }.toSet()
        if (card.isJoker) {
            val free = (Suit.entries - suits).firstOrNull() ?: return null
            return meld.copy(cards = meld.cards + card, jokerSuit = free)
        }
        val matches = position(card.rank!!) == meld.low && card.suit !in suits && card.suit != meld.jokerSuit
        return if (matches) meld.copy(cards = meld.cards + card) else null
    }

    private fun attachToRun(meld: Meld, card: Card, high: Boolean): Meld? {
        val canHigh = meld.high < ACE_HIGH
        val canLow = meld.low > ACE_LOW
        if (card.isJoker) {
            return when {
                high && canHigh -> meld.copy(cards = meld.cards + card)
                canLow -> meld.copy(cards = listOf(card) + meld.cards, low = meld.low - 1)
                canHigh -> meld.copy(cards = meld.cards + card)
                else -> null
            }
        }
        if (card.suit != meld.suit) return null
        val positions = positions(card.rank!!)
        return when {
            canHigh && meld.high + 1 in positions -> meld.copy(cards = meld.cards + card)
            canLow && meld.low - 1 in positions -> meld.copy(cards = listOf(card) + meld.cards, low = meld.low - 1)
            else -> null
        }
    }

    /** [meld] with [card] in place of the joker, and the joker free again. */
    fun swap(meld: Meld, card: Card): Pair<Meld, Card>? {
        if (card.isJoker) return null
        val index = meld.cards.indexOfFirst { it.isJoker }
        if (index < 0) return null
        val matches = when (meld.kind) {
            MeldKind.SET -> position(card.rank!!) == meld.low && card.suit == meld.jokerSuit
            MeldKind.RUN -> card.suit == meld.suit && meld.low + index in positions(card.rank!!)
        }
        if (!matches) return null
        val joker = meld.cards[index]
        val cards = meld.cards.toMutableList().also { it[index] = card }
        return meld.copy(cards = cards, jokerSuit = null) to joker
    }

    /** `true` if the card can be added to at least one meld on the table. */
    fun fits(card: Card, melds: List<Meld>): Boolean =
        melds.any { attach(it, card, true) != null || attach(it, card, false) != null }
}
