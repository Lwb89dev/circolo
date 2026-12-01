package io.github.lwb89dev.circolo.cards

/** List of the faces of a deck, in "factory" order (never the playing order). */
data class DeckComposition(val id: String, val faces: List<CardFace>) {

    val size: Int get() = faces.size

    /** Creates the physical cards. The id is the factory index, so it is stable. */
    fun instantiate(): List<Card> = faces.mapIndexed { index, face -> Card(CardId(index), face) }
}

object DeckCompositions {

    private val PIPS_TO_SEVEN = listOf(
        Rank.ACE, Rank.TWO, Rank.THREE, Rank.FOUR, Rank.FIVE, Rank.SIX, Rank.SEVEN,
    )
    private val PIPS_TO_TEN = PIPS_TO_SEVEN + listOf(Rank.EIGHT, Rank.NINE, Rank.TEN)

    private fun suited(ranks: List<Rank>): List<CardFace> =
        Suit.entries.flatMap { suit -> ranks.map { CardFace.Suited(suit, it) } }

    /** 40 cards: ace to 7, jack, knight, king (Italian and Spanish decks). */
    val LATIN_40 = DeckComposition("latin-40", suited(PIPS_TO_SEVEN + listOf(Rank.JACK, Rank.KNIGHT, Rank.KING)))

    /** 40 French-suited cards: ace to 7, jack, queen, king. */
    val FRENCH_40 = DeckComposition("french-40", suited(PIPS_TO_SEVEN + listOf(Rank.JACK, Rank.QUEEN, Rank.KING)))

    /** 52 Italian cards (the Bresciane, for example): ace to 10, jack, knight, king. */
    val LATIN_52 = DeckComposition("latin-52", suited(PIPS_TO_TEN + listOf(Rank.JACK, Rank.KNIGHT, Rank.KING)))

    /** 52 French-suited cards, without jokers. */
    val FRENCH_52 = DeckComposition("french-52", suited(PIPS_TO_TEN + listOf(Rank.JACK, Rank.QUEEN, Rank.KING)))

    /** Two 52-card decks plus four jokers: 108 cards (Scala Quaranta, Burraco). */
    val FRENCH_DOUBLE_108 = DeckComposition(
        "french-108",
        FRENCH_52.faces + FRENCH_52.faces +
            listOf(CardFace.Joker(0), CardFace.Joker(1), CardFace.Joker(0), CardFace.Joker(1)),
    )

    val all: List<DeckComposition> = listOf(LATIN_40, FRENCH_40, LATIN_52, FRENCH_52, FRENCH_DOUBLE_108)

    fun byId(id: String): DeckComposition =
        all.firstOrNull { it.id == id } ?: error("Unknown composition: $id")
}
