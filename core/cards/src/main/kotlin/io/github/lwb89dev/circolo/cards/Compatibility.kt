package io.github.lwb89dev.circolo.cards

/** Giochi previsti dal progetto. Non tutti sono implementati: vedi PROJECT_STATUS. */
enum class GameId(val key: String) {
    SCOPA("scopa"),
    BRISCOLA("briscola"),
    SCALA_QUARANTA("scala40"),
    TRESSETTE("tressette"),
    SETTE_E_MEZZO("setteemezzo"),
    BURRACO("burraco"),
    TEXAS("texas"),
    POKER_ITALIANO("poker-italiano"),
}

enum class CompatibilityLevel {
    /** Il gioco si gioca tradizionalmente con questo mazzo (o con questa forma di mazzo). */
    AUTHENTIC,

    /** Possibile togliendo o aggiungendo carte: va segnalato all'utente come adattamento. */
    ADAPTED,

    /** Le informazioni sul mazzo non bastano per decidere. */
    UNVERIFIED,

    INCOMPATIBLE,
}

enum class CompatibilityReason {
    NATIVE_FORTY,
    SUBSET_OF_FIFTY_TWO,
    NEEDS_TWO_FRENCH_DECKS,
    NEEDS_FRENCH_52,
    COMPOSITION_NOT_VERIFIED,
}

data class DeckCompatibility(
    val level: CompatibilityLevel,
    val reason: CompatibilityReason,
    /** Composizione da usare in partita, quando il mazzo è utilizzabile. */
    val playComposition: DeckComposition? = null,
) {
    val isPlayable: Boolean
        get() = level == CompatibilityLevel.AUTHENTIC || level == CompatibilityLevel.ADAPTED
}

object Compatibility {

    fun of(game: GameId, deck: DeckManifest): DeckCompatibility = when (game) {
        GameId.SCOPA, GameId.BRISCOLA, GameId.TRESSETTE, GameId.SETTE_E_MEZZO -> fortyCardGame(deck)
        GameId.SCALA_QUARANTA, GameId.BURRACO -> doubleDeckGame(deck)
        GameId.TEXAS, GameId.POKER_ITALIANO -> pokerGame(deck)
    }

    /** Il poker si gioca col mazzo francese da 52 (l'italiano ne usa una parte). */
    private fun pokerGame(deck: DeckManifest): DeckCompatibility =
        if (deck.composition == DeckCompositions.FRENCH_52.id) {
            DeckCompatibility(CompatibilityLevel.AUTHENTIC, CompatibilityReason.NEEDS_FRENCH_52, DeckCompositions.FRENCH_52)
        } else {
            DeckCompatibility(CompatibilityLevel.INCOMPATIBLE, CompatibilityReason.NEEDS_FRENCH_52)
        }

    private fun fortyCardGame(deck: DeckManifest): DeckCompatibility = when (deck.composition) {
        DeckCompositions.LATIN_40.id ->
            DeckCompatibility(CompatibilityLevel.AUTHENTIC, CompatibilityReason.NATIVE_FORTY, DeckCompositions.LATIN_40)
        DeckCompositions.FRENCH_40.id ->
            DeckCompatibility(CompatibilityLevel.AUTHENTIC, CompatibilityReason.NATIVE_FORTY, DeckCompositions.FRENCH_40)
        DeckCompositions.LATIN_52.id ->
            DeckCompatibility(CompatibilityLevel.ADAPTED, CompatibilityReason.SUBSET_OF_FIFTY_TWO, DeckCompositions.LATIN_40)
        // Si tolgono 8, 9 e 10: pagat lo indica come ripiego per la Scopa.
        DeckCompositions.FRENCH_52.id ->
            DeckCompatibility(CompatibilityLevel.ADAPTED, CompatibilityReason.SUBSET_OF_FIFTY_TWO, DeckCompositions.FRENCH_40)
        else ->
            DeckCompatibility(CompatibilityLevel.UNVERIFIED, CompatibilityReason.COMPOSITION_NOT_VERIFIED)
    }

    private fun doubleDeckGame(deck: DeckManifest): DeckCompatibility =
        if (deck.composition == DeckCompositions.FRENCH_52.id) {
            DeckCompatibility(
                CompatibilityLevel.AUTHENTIC,
                CompatibilityReason.NEEDS_TWO_FRENCH_DECKS,
                DeckCompositions.FRENCH_DOUBLE_108,
            )
        } else {
            DeckCompatibility(CompatibilityLevel.INCOMPATIBLE, CompatibilityReason.NEEDS_TWO_FRENCH_DECKS)
        }
}
