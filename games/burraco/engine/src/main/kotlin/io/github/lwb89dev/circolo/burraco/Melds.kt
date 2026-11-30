package io.github.lwb89dev.circolo.burraco

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit

/** Come si formano, si allungano e si valutano i giochi del Burraco. */
object Melds {

    const val ACE_LOW = 1
    const val TWO = 2
    const val ACE_HIGH = 14

    /** Naturali massime in una combinazione. */
    private const val SET_NATURALS = 8

    /** Jolly e 2 sono matte. */
    fun isWild(card: Card): Boolean = card.isJoker || card.rank == Rank.TWO

    /** La posizione di un valore in una sequenza, con l'asso basso. */
    fun position(rank: Rank): Int = when (rank) {
        Rank.ACE -> ACE_LOW
        Rank.TWO -> TWO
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
        Rank.KNIGHT -> error("Il cavallo non è nel mazzo francese")
    }

    fun cardPoints(card: Card): Int = when (card.rank) {
        null -> 30
        Rank.TWO -> 20
        Rank.ACE -> 15
        Rank.THREE, Rank.FOUR, Rank.FIVE, Rank.SIX, Rank.SEVEN -> 5
        else -> 10
    }

    fun burraco(meld: Meld): Burraco? {
        if (meld.cards.size < BurracoConfig.BURRACO_SIZE) return null
        val wild = meld.wild ?: return Burraco.CLEAN
        val straight = when (meld.kind) {
            MeldKind.SET -> meld.cards.size - 1
            MeldKind.SEQUENCE -> maxOf(wild, meld.cards.size - wild - 1)
        }
        return if (straight >= BurracoConfig.BURRACO_SIZE) Burraco.SEMI else Burraco.DIRTY
    }

    /** Il gioco formato da **tutte** le carte [cards], o `null`. */
    fun of(cards: List<Card>, id: Int = 0, side: Int = 0): Meld? =
        set(cards, id, side) ?: sequence(cards, id, side)

    private fun set(cards: List<Card>, id: Int, side: Int): Meld? {
        val naturals = cards.filterNot(::isWild)
        val wilds = cards.filter(::isWild)
        val rank = naturals.firstOrNull()?.rank ?: return null
        if (cards.size < 3 || wilds.size > 1 || naturals.size !in 2..SET_NATURALS) return null
        if (naturals.any { it.rank != rank }) return null
        return Meld(id, side, MeldKind.SET, naturals + wilds, position(rank), naturals.size.takeIf { wilds.isNotEmpty() })
    }

    private fun sequence(cards: List<Card>, id: Int, side: Int): Meld? {
        if (cards.size !in 3..ACE_HIGH) return null
        val plain = cards.filterNot(::isWild)
        val suit = plain.firstOrNull()?.suit ?: return null
        if (plain.any { it.suit != suit }) return null
        // Prima si prova la pinella del seme come 2 naturale, poi tutto come matte.
        val ownTwo = cards.firstOrNull { it.rank == Rank.TWO && it.suit == suit }
        for (two in listOfNotNull(ownTwo) + listOf(null)) {
            val naturals = plain + listOfNotNull(two)
            val wilds = cards.filterNot { card -> naturals.any { it.id == card.id } }
            val aces = naturals.count { it.rank == Rank.ACE }
            if (wilds.size > 1 || aces > 1) continue
            for (acePosition in if (aces == 0) listOf(ACE_LOW) else listOf(ACE_LOW, ACE_HIGH)) {
                val placed = naturals.associateBy { card ->
                    if (card.rank == Rank.ACE) acePosition else position(card.rank!!)
                }
                if (placed.size != naturals.size) continue
                arrange(placed, wilds.firstOrNull(), suit, id, side)?.let { return it }
            }
        }
        return null
    }

    private fun arrange(naturals: Map<Int, Card>, wild: Card?, suit: Suit, id: Int, side: Int): Meld? {
        val low = naturals.keys.min()
        val high = naturals.keys.max()
        val gaps = high - low + 1 - naturals.size
        if (wild == null) return if (gaps == 0) build(naturals, null, suit, id, side) else null
        val at = when {
            gaps == 1 -> (low..high).first { it !in naturals }
            gaps == 0 -> freePosition(low, high) ?: return null
            else -> return null
        }
        return build(naturals, at to wild, suit, id, side)
    }

    /** Dove va una matta libera: in basso, o in alto se in basso c'è l'asso. */
    private fun freePosition(low: Int, high: Int): Int? = when {
        low > ACE_LOW -> low - 1
        high < ACE_HIGH -> high + 1
        else -> null
    }

    private fun build(naturals: Map<Int, Card>, wild: Pair<Int, Card>?, suit: Suit, id: Int, side: Int): Meld {
        val all = if (wild == null) naturals else naturals + wild
        val low = all.keys.min()
        // La pinella del seme che finisce al posto del 2 torna naturale.
        val stillWild = wild != null && !(wild.first == TWO && wild.second.rank == Rank.TWO && wild.second.suit == suit)
        return Meld(
            id, side, MeldKind.SEQUENCE,
            (low until low + all.size).map { all.getValue(it) },
            low,
            if (stillWild) wild.first - low else null,
        )
    }

    /** Il gioco con [card] legata, o `null` se non si può. */
    fun attach(meld: Meld, card: Card): Meld? = when (meld.kind) {
        MeldKind.SET -> attachToSet(meld, card)
        MeldKind.SEQUENCE -> attachToSequence(meld, card)
    }

    /**
     * Il gioco con tutte le [cards] legate insieme, o `null`. Una matta calata
     * insieme a una carta oltre un buco lo riempie (es. jolly e 7 sopra 3-4-5).
     */
    fun attachAll(meld: Meld, cards: List<Card>): Meld? {
        if (cards.isEmpty()) return null
        // Una alla volta, in qualsiasi ordine riesca: prima le naturali.
        var grown = meld
        val pending = cards.sortedBy(::isWild).toMutableList()
        while (pending.isNotEmpty()) {
            val next = pending.firstOrNull { attach(grown, it) != null } ?: break
            grown = attach(grown, next)!!
            pending.remove(next)
        }
        return if (pending.isEmpty()) grown else bridge(meld, cards)
    }

    /** La matta nuova copre l'unico buco tra il gioco e le nuove naturali. */
    private fun bridge(meld: Meld, cards: List<Card>): Meld? {
        if (meld.kind != MeldKind.SEQUENCE || meld.wild != null) return null
        val suit = meld.suit!!
        val naturals = meld.cards.indices.associate { (meld.low + it) to meld.cards[it] }
        for (wild in cards.filter(::isWild)) {
            val placed = HashMap(naturals)
            val fits = (cards - wild).all { card ->
                if (card.suit != suit) return@all false
                val at = when {
                    card.rank != Rank.ACE -> position(card.rank!!)
                    placed.values.any { it.rank == Rank.ACE } -> return@all false
                    ACE_HIGH - 2 in placed || ACE_HIGH - 1 in placed -> ACE_HIGH
                    else -> ACE_LOW
                }
                placed.put(at, card) == null
            }
            if (!fits) continue
            val low = placed.keys.min()
            val gap = (low..placed.keys.max()).filter { it !in placed }
            if (gap.size == 1) return build(placed, gap.single() to wild, suit, meld.id, meld.side)
        }
        return null
    }

    private fun attachToSet(meld: Meld, card: Card): Meld? {
        val naturals = meld.cards.filterIndexed { i, _ -> i != meld.wild }
        val wild = meld.wild?.let { meld.cards[it] }
        return when {
            isWild(card) ->
                if (wild != null) null else meld.copy(cards = naturals + card, wild = naturals.size)
            position(card.rank!!) != meld.low || naturals.size >= SET_NATURALS -> null
            else -> meld.copy(
                cards = naturals + card + listOfNotNull(wild),
                wild = (naturals.size + 1).takeIf { wild != null },
            )
        }
    }

    private fun attachToSequence(meld: Meld, card: Card): Meld? {
        val suit = meld.suit!!
        val wildAt = meld.wild?.let { meld.low + it }
        val wildCard = meld.wild?.let { meld.cards[it] }
        val wild = if (wildAt != null) wildAt to wildCard!! else null
        val naturals = meld.cards.indices.filter { it != meld.wild }.associate { (meld.low + it) to meld.cards[it] }

        fun make(updated: Map<Int, Card>, matta: Pair<Int, Card>?) = build(updated, matta, suit, meld.id, meld.side)

        fun asNatural(at: Int): Meld? {
            if (at in naturals) return null
            if (at == wildAt) {
                // La carta sostituisce la matta, che va nel posto libero.
                val updated = naturals + (at to card)
                val free = freePosition(updated.keys.min(), updated.keys.max()) ?: return null
                return make(updated, free to wildCard!!)
            }
            if (at == meld.low - 1 && at >= ACE_LOW || at == meld.high + 1 && at <= ACE_HIGH) {
                return make(naturals + (at to card), wild)
            }
            // La pinella naturale in fondo si sposta a coprire il buco.
            val two = naturals[TWO]
            if (wild == null && meld.low == TWO && two?.rank == Rank.TWO && at == meld.high + 2 && at <= ACE_HIGH) {
                return make(naturals - TWO + (at to card), (meld.high + 1) to two)
            }
            return null
        }

        fun asWild(): Meld? {
            if (wild != null) return null
            val free = freePosition(meld.low, meld.high) ?: return null
            return make(naturals, free to card)
        }

        return when {
            card.isJoker -> asWild()
            card.rank == Rank.TWO -> (if (card.suit == suit) asNatural(TWO) else null) ?: asWild()
            card.suit != suit -> null
            card.rank == Rank.ACE ->
                if (naturals.values.any { it.rank == Rank.ACE }) null else asNatural(ACE_HIGH) ?: asNatural(ACE_LOW)
            else -> asNatural(position(card.rank!!))
        }
    }

    /**
     * Una nuova combinazione [fresh] è ammessa accanto a [existing] solo se queste
     * non possono accoglierne le carte.
     */
    fun duplicates(fresh: Meld, existing: List<Meld>): Boolean = fresh.kind == MeldKind.SET &&
        existing.any { old ->
            old.kind == MeldKind.SET && old.side == fresh.side && old.low == fresh.low &&
                fresh.cards.fold(old as Meld?) { grown, card -> grown?.let { attachToSet(it, card) } } != null
        }
}
