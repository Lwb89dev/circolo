package io.github.lwb89dev.circolo.scala40

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Cerca le combinazioni che si possono calare con una mano. */
object MeldFinder {

    private val RANK_AT: Map<Int, Rank> = Rank.entries
        .filter { it != Rank.KNIGHT }
        .associateBy { Melds.position(it) } + (Melds.ACE_HIGH to Rank.ACE)

    /**
     * Tutte le combinazioni distinte per facce: tris e poker, scale di ogni
     * lunghezza, con al massimo un jolly. Le copie uguali di una carta contano una volta.
     */
    fun candidates(hand: List<Card>): List<Meld> {
        val jokers = hand.filter { it.isJoker }
        val joker = jokers.firstOrNull()
        val byFace = hand.filterNot { it.isJoker }.groupBy { it.suit!! to it.rank!! }.mapValues { it.value.first() }
        val result = ArrayList<Meld>()
        sets(byFace, joker, result)
        runs(byFace, joker, result)
        return result
    }

    private fun sets(byFace: Map<Pair<Suit, Rank>, Card>, joker: Card?, result: MutableList<Meld>) {
        for (rank in Rank.entries) {
            if (rank == Rank.KNIGHT) continue
            val cards = Suit.entries.mapNotNull { byFace[it to rank] }
            val n = cards.size
            for (mask in 1 until (1 shl n)) {
                val subset = cards.filterIndexed { i, _ -> mask and (1 shl i) != 0 }
                if (subset.size >= 3) Melds.of(subset)?.let(result::add)
                if (joker != null && subset.size in 2..3) Melds.of(subset + joker)?.let(result::add)
            }
        }
    }

    private fun runs(byFace: Map<Pair<Suit, Rank>, Card>, joker: Card?, result: MutableList<Meld>) {
        for (suit in Suit.entries) {
            for (start in Melds.ACE_LOW..Melds.ACE_HIGH - 2) {
                val cards = ArrayList<Card>()
                var usedJoker = false
                var usedAce = false
                var position = start
                while (position <= Melds.ACE_HIGH) {
                    val rank = RANK_AT.getValue(position)
                    var card = byFace[suit to rank]
                    // Con un solo asso non si possono coprire entrambe le estremità.
                    if (rank == Rank.ACE && usedAce) card = null
                    if (card != null) {
                        cards.add(card)
                        if (rank == Rank.ACE) usedAce = true
                    } else if (joker != null && !usedJoker) {
                        cards.add(joker)
                        usedJoker = true
                    } else {
                        break
                    }
                    if (cards.size >= 3 && cards.count { !it.isJoker } >= 2) Melds.of(cards.toList())?.let(result::add)
                    position++
                }
            }
        }
    }

    /**
     * Le combinazioni disgiunte con il maggior valore, lasciando in mano almeno
     * [keep] carte. Vuoto se non se ne possono calare.
     */
    fun best(hand: List<Card>, keep: Int = 1, score: (Meld) -> Int = Meld::points): List<Meld> {
        val candidates = candidates(hand).sortedByDescending(score)
        if (candidates.isEmpty()) return emptyList()
        var best = emptyList<Meld>()
        var bestScore = 0
        val chosen = ArrayList<Meld>()
        val used = HashSet<Int>()
        // Il tetto di ciò che resta da aggiungere permette di potare presto.
        val suffix = IntArray(candidates.size + 1)
        for (i in candidates.indices.reversed()) suffix[i] = suffix[i + 1] + score(candidates[i])
        var visits = 0

        fun search(from: Int, total: Int) {
            if (total > bestScore) {
                bestScore = total
                best = chosen.toList()
            }
            for (i in from until candidates.size) {
                if (total + suffix[i] <= bestScore || visits > MAX_VISITS) return
                val meld = candidates[i]
                if (meld.cards.any { it.id.value in used } || hand.size - used.size - meld.cards.size < keep) continue
                visits++
                chosen.add(meld)
                meld.cards.forEach { used.add(it.id.value) }
                search(i + 1, total + score(meld))
                meld.cards.forEach { used.remove(it.id.value) }
                chosen.removeAt(chosen.lastIndex)
            }
        }
        search(0, 0)
        return best
    }

    fun spec(meld: Meld): MeldSpec = MeldSpec(meld.cards.map { it.id }, meld.jokerSuit)

    private const val MAX_VISITS = 20_000
}
