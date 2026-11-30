package io.github.lwb89dev.circolo.burraco

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Cerca i giochi che si possono aprire con le carte in mano. */
object MeldFinder {

    /**
     * Combinazioni e sequenze apribili, senza doppioni di facce: con due copie
     * uguali si propone sempre la prima nell'ordine di [hand].
     */
    fun candidates(hand: List<Card>): List<Meld> {
        val found = LinkedHashMap<String, Meld>()
        // Un solo tipo di matta per faccia: scegliere tra copie uguali non cambia nulla.
        val wilds = hand.filter(Melds::isWild).distinctBy { it.face.key }

        fun offer(cards: List<Card>) {
            val meld = Melds.of(cards) ?: return
            found.getOrPut(meld.cards.joinToString(",") { it.face.key }) { meld }
        }

        hand.filterNot(Melds::isWild).groupBy { it.rank!! }.forEach { (_, same) ->
            val naturals = same.take(8)
            if (naturals.size >= 3) offer(naturals)
            if (naturals.size >= 2) wilds.forEach { offer(naturals + it) }
        }
        Suit.entries.forEach { suit -> sequences(hand, suit, wilds, ::offer) }
        return found.values.toList()
    }

    private fun sequences(hand: List<Card>, suit: Suit, wilds: List<Card>, offer: (List<Card>) -> Unit) {
        val own = hand.filter { it.suit == suit }
        if (own.none { !Melds.isWild(it) }) return
        val byPosition = HashMap<Int, Card>()
        own.forEach { card -> byPosition.putIfAbsent(Melds.position(card.rank!!), card) }
        own.firstOrNull { it.rank == Rank.ACE }?.let { byPosition[Melds.ACE_HIGH] = it }
        for (start in Melds.ACE_LOW..Melds.ACE_HIGH - 2) {
            for (end in start + 2..Melds.ACE_HIGH) {
                val cards = ArrayList<Card>()
                var missing = 0
                for (position in start..end) {
                    val card = byPosition[position]
                    if (card == null || cards.any { it.id == card.id }) missing++ else cards.add(card)
                    if (missing > 1) break
                }
                if (missing > 1 || cards.size < 2) continue
                if (missing == 0) {
                    offer(cards)
                } else {
                    wilds.forEach { wild ->
                        // La matta dev'essere una carta non già usata nella finestra.
                        val free = hand.firstOrNull { it.face == wild.face && cards.none { used -> used.id == it.id } }
                        if (free != null) offer(cards + free)
                    }
                }
            }
        }
    }
}
