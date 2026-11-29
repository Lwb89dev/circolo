package io.github.lwb89dev.circolo.cards

/** Elenco delle facce di un mazzo, nell'ordine "di fabbrica" (mai quello di gioco). */
data class DeckComposition(val id: String, val faces: List<CardFace>) {

    val size: Int get() = faces.size

    /** Crea le carte fisiche. L'id è l'indice di fabbrica, quindi è stabile. */
    fun instantiate(): List<Card> = faces.mapIndexed { index, face -> Card(CardId(index), face) }
}

object DeckCompositions {

    private val PIPS_TO_SEVEN = listOf(
        Rank.ACE, Rank.TWO, Rank.THREE, Rank.FOUR, Rank.FIVE, Rank.SIX, Rank.SEVEN,
    )
    private val PIPS_TO_TEN = PIPS_TO_SEVEN + listOf(Rank.EIGHT, Rank.NINE, Rank.TEN)

    private fun suited(ranks: List<Rank>): List<CardFace> =
        Suit.entries.flatMap { suit -> ranks.map { CardFace.Suited(suit, it) } }

    /** 40 carte: asso–7, fante, cavallo, re (mazzi italiani e spagnoli). */
    val LATIN_40 = DeckComposition("latin-40", suited(PIPS_TO_SEVEN + listOf(Rank.JACK, Rank.KNIGHT, Rank.KING)))

    /** 40 carte a semi francesi: asso–7, fante, donna, re. */
    val FRENCH_40 = DeckComposition("french-40", suited(PIPS_TO_SEVEN + listOf(Rank.JACK, Rank.QUEEN, Rank.KING)))

    /** 52 carte italiane (per esempio le Bresciane): asso–10, fante, cavallo, re. */
    val LATIN_52 = DeckComposition("latin-52", suited(PIPS_TO_TEN + listOf(Rank.JACK, Rank.KNIGHT, Rank.KING)))

    /** 52 carte a semi francesi, senza matte. */
    val FRENCH_52 = DeckComposition("french-52", suited(PIPS_TO_TEN + listOf(Rank.JACK, Rank.QUEEN, Rank.KING)))

    /** Due mazzi da 52 più quattro jolly: 108 carte (Scala Quaranta, Burraco). */
    val FRENCH_DOUBLE_108 = DeckComposition(
        "french-108",
        FRENCH_52.faces + FRENCH_52.faces +
            listOf(CardFace.Joker(0), CardFace.Joker(1), CardFace.Joker(0), CardFace.Joker(1)),
    )

    val all: List<DeckComposition> = listOf(LATIN_40, FRENCH_40, LATIN_52, FRENCH_52, FRENCH_DOUBLE_108)

    fun byId(id: String): DeckComposition =
        all.firstOrNull { it.id == id } ?: error("Composizione sconosciuta: $id")
}
