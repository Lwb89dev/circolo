package io.github.lwb89dev.circolo.poker

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** The hand categories, in Texas Hold'em order. In Italian poker flush and full house swap places. */
enum class HandCategory {
    HIGH_CARD,
    PAIR,
    TWO_PAIR,
    TRIPS,
    STRAIGHT,
    FLUSH,
    FULL_HOUSE,
    QUADS,
    STRAIGHT_FLUSH,
}

/** The value of a card in poker: from 2 to 14 (ace). */
fun pokerValue(rank: Rank): Int = when (rank) {
    Rank.ACE -> 14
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
    Rank.KNIGHT -> error("The knight is not in the French deck")
}

/** Suit strength "Come Quando Fuori Piove": hearts 3, diamonds 2, clubs 1, spades 0. */
fun suitStrength(suit: Suit): Int = when (suit) {
    Suit.CUPS -> 3
    Suit.COINS -> 2
    Suit.CLUBS -> 1
    Suit.SWORDS -> 0
}

/** A card in a single integer: rank (2..14) in the high bits, suit (0..3) in the low ones. */
fun encode(card: Card): Int = pokerValue(card.rank!!) * 4 + suitStrength(card.suit!!)

fun valueOf(code: Int): Int = code shr 2

fun suitOf(code: Int): Int = code and 3

private const val ACE_BIT = 1 shl 14

/** The highest card of the straight present in [mask] (one bit per rank), or 0. */
private val STRAIGHT_HIGH = IntArray(1 shl 15) { mask ->
    // The ace also counts as 1.
    val low = if (mask and ACE_BIT != 0) mask or (1 shl 1) else mask
    var high = 14
    while (high >= 5 && low and (0x1F shl (high - 4)) != (0x1F shl (high - 4))) high--
    if (high >= 5) high else 0
}

/** The first [count] highest ranks of [mask], packed in 4 bits each. */
private fun top(mask: Int, count: Int): Int {
    var rest = mask
    var packed = 0
    repeat(count) {
        val highest = 31 - Integer.numberOfLeadingZeros(rest)
        packed = (packed shl 4) or highest
        rest = rest and (1 shl highest).inv()
    }
    return packed
}

private fun highest(mask: Int): Int = 31 - Integer.numberOfLeadingZeros(mask)

/**
 * Strength of the best five-card hand among 5, 6 or 7 (Texas Hold'em): higher numbers beat lower ones, equal means a
 * tie.
 */
object TexasEvaluator {
    private const val CATEGORY_SHIFT = 20

    fun evaluate(codes: IntArray, size: Int = codes.size): Int {
        var s0 = 0
        var s1 = 0
        var s2 = 0
        var s3 = 0
        for (i in 0 until size) {
            val code = codes[i]
            val bit = 1 shl (code shr 2)
            when (code and 3) {
                0 -> s0 = s0 or bit
                1 -> s1 = s1 or bit
                2 -> s2 = s2 or bit
                else -> s3 = s3 or bit
            }
        }
        val flushMask = when {
            Integer.bitCount(s0) >= 5 -> s0
            Integer.bitCount(s1) >= 5 -> s1
            Integer.bitCount(s2) >= 5 -> s2
            Integer.bitCount(s3) >= 5 -> s3
            else -> 0
        }
        if (flushMask != 0) {
            val high = STRAIGHT_HIGH[flushMask]
            if (high != 0) return make(HandCategory.STRAIGHT_FLUSH, high shl 16)
        }
        val present = s0 or s1 or s2 or s3
        val twice = (s0 and s1) or (s0 and s2) or (s0 and s3) or (s1 and s2) or (s1 and s3) or (s2 and s3)
        val thrice = (s0 and s1 and s2) or (s0 and s1 and s3) or (s0 and s2 and s3) or (s1 and s2 and s3)
        val four = s0 and s1 and s2 and s3
        if (four != 0) {
            val quad = highest(four)
            return make(HandCategory.QUADS, (quad shl 16) or (top(present and (1 shl quad).inv(), 1) shl 12))
        }
        if (thrice != 0) {
            val trips = highest(thrice)
            val pairs = twice and (1 shl trips).inv()
            if (pairs != 0) return make(HandCategory.FULL_HOUSE, (trips shl 16) or (highest(pairs) shl 12))
        }
        if (flushMask != 0) return make(HandCategory.FLUSH, top(flushMask, 5))
        val straight = STRAIGHT_HIGH[present]
        if (straight != 0) return make(HandCategory.STRAIGHT, straight shl 16)
        if (thrice != 0) {
            val trips = highest(thrice)
            return make(HandCategory.TRIPS, (trips shl 16) or (top(present and (1 shl trips).inv(), 2) shl 8))
        }
        if (twice != 0) {
            val first = highest(twice)
            val rest = twice and (1 shl first).inv()
            if (rest != 0) {
                val second = highest(rest)
                val kicker = top(present and (1 shl first).inv() and (1 shl second).inv(), 1)
                return make(HandCategory.TWO_PAIR, (first shl 16) or (second shl 12) or (kicker shl 8))
            }
            return make(HandCategory.PAIR, (first shl 16) or (top(present and (1 shl first).inv(), 3) shl 4))
        }
        return make(HandCategory.HIGH_CARD, top(present, 5))
    }

    private fun make(category: HandCategory, ties: Int): Int = (category.ordinal shl CATEGORY_SHIFT) or ties

    fun category(strength: Int): HandCategory = HandCategory.entries[strength shr CATEGORY_SHIFT]
}

/** The class of a straight flush in Italian poker. */
enum class StraightFlushClass { MINIMUM, MEDIUM, MAXIMUM }

/** A five-card hand of Italian poker. */
data class ItalianHand(
    val category: HandCategory,
    /** Full comparison between hands of the same category and class, suits included. */
    val strength: Int,
    val straightFlush: StraightFlushClass?,
)

/**
 * The evaluator of Italian poker: deck cut from [lowest], flush above full house, suits to break ties, and straight
 * flushes that beat each other in a circle.
 */
class ItalianEvaluator(private val lowest: Int) {

    /** Category order: flush above full house. */
    private fun order(category: HandCategory): Int = when (category) {
        HandCategory.FLUSH -> HandCategory.FULL_HOUSE.ordinal
        HandCategory.FULL_HOUSE -> HandCategory.FLUSH.ordinal
        else -> category.ordinal
    }

    fun evaluate(codes: IntArray): ItalianHand {
        require(codes.size == 5)
        val values = IntArray(5) { valueOf(codes[it]) }
        val counts = IntArray(15)
        values.forEach { counts[it]++ }
        val flush = codes.all { suitOf(it) == suitOf(codes[0]) }
        var mask = 0
        values.forEach { mask = mask or (1 shl it) }
        val distinct = Integer.bitCount(mask) == 5
        // The lowest straight: ace and the four lowest cards of the deck.
        val minimum = ACE_BIT or (0xF shl lowest)
        val straightTop = when {
            !distinct -> 0
            mask == minimum -> lowest + 3
            highest(mask) - Integer.numberOfTrailingZeros(mask) == 4 -> highest(mask)
            else -> 0
        }
        // Ranks in order of importance: first the most repeated, then the highest.
        val ranked = (14 downTo 2).filter { counts[it] > 0 }.sortedByDescending { counts[it] }
        var ties = 0
        ranked.forEach { ties = (ties shl 4) or it }
        ties = ties shl (4 * (5 - ranked.size))
        val most = counts[ranked[0]]
        val category = when {
            straightTop != 0 && flush -> HandCategory.STRAIGHT_FLUSH
            most == 4 -> HandCategory.QUADS
            flush -> HandCategory.FLUSH
            most == 3 && counts[ranked[1]] == 2 -> HandCategory.FULL_HOUSE
            straightTop != 0 -> HandCategory.STRAIGHT
            most == 3 -> HandCategory.TRIPS
            most == 2 && counts[ranked[1]] == 2 -> HandCategory.TWO_PAIR
            most == 2 -> HandCategory.PAIR
            else -> HandCategory.HIGH_CARD
        }
        if (straightTop != 0 && (category == HandCategory.STRAIGHT || category == HandCategory.STRAIGHT_FLUSH)) {
            ties = straightTop shl 16
        }
        // The suit that decides between equal hands.
        val deciding = when (category) {
            HandCategory.STRAIGHT -> codes.filter { valueOf(it) == straightTop }.maxOf(::suitOf)
            HandCategory.PAIR, HandCategory.TWO_PAIR -> codes.filter { valueOf(it) == ranked[0] }.maxOf(::suitOf)
            HandCategory.HIGH_CARD -> codes.filter { valueOf(it) == ranked[0] }.maxOf(::suitOf)
            else -> suitOf(codes[0])
        }
        val classOf = when {
            category != HandCategory.STRAIGHT_FLUSH -> null
            mask == minimum -> StraightFlushClass.MINIMUM
            straightTop == 14 -> StraightFlushClass.MAXIMUM
            else -> StraightFlushClass.MEDIUM
        }
        return ItalianHand(category, (order(category) shl 24) or (ties shl 2) or deciding, classOf)
    }

    /**
     * The winners among [hands]. Normally just one; three if the three classes of straight flush meet, which beat
     * each other in a circle.
     */
    fun winners(hands: Map<Int, ItalianHand>): List<Int> {
        val best = hands.values.maxOf { order(it.category) }
        val contenders = hands.filterValues { order(it.category) == best }
        if (contenders.values.first().category != HandCategory.STRAIGHT_FLUSH) {
            return listOf(contenders.maxBy { it.value.strength }.key)
        }
        val classes = contenders.values.mapTo(HashSet()) { it.straightFlush!! }
        fun bestOf(kind: StraightFlushClass): Int =
            contenders.filterValues { it.straightFlush == kind }.maxBy { it.value.strength }.key
        if (classes.size == 3) return StraightFlushClass.entries.map(::bestOf)
        // "The lowest beats the highest, the highest beats the middle one, the middle one beats the lowest".
        val winner = when {
            classes.size == 1 -> classes.first()
            StraightFlushClass.MAXIMUM !in classes -> StraightFlushClass.MEDIUM
            StraightFlushClass.MEDIUM !in classes -> StraightFlushClass.MINIMUM
            else -> StraightFlushClass.MAXIMUM
        }
        return listOf(bestOf(winner))
    }
}
