package io.github.lwb89dev.circolo.cards

/** Games planned by the project. Not all are implemented: see PROJECT_STATUS. */
enum class GameId(val key: String) {
    SCOPA("scopa"),
    BRISCOLA("briscola"),
    BRISCOLA_CHIAMATA("chiamata"),
    SCALA_QUARANTA("scala40"),
    TRESSETTE("tressette"),
    SETTE_E_MEZZO("setteemezzo"),
    BURRACO("burraco"),
    TEXAS("texas"),
    POKER_ITALIANO("poker-italiano"),
}

enum class CompatibilityLevel {
    /** The game is traditionally played with this deck (or with this deck shape). */
    AUTHENTIC,

    /** Possible by removing or adding cards: the user must be told it is an adaptation. */
    ADAPTED,

    /** What is known about the deck is not enough to decide. */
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
    /** Composition to use in the game, when the deck is usable. */
    val playComposition: DeckComposition? = null,
) {
    val isPlayable: Boolean
        get() = level == CompatibilityLevel.AUTHENTIC || level == CompatibilityLevel.ADAPTED
}

object Compatibility {

    fun of(game: GameId, deck: DeckManifest): DeckCompatibility = when (game) {
        GameId.SCOPA, GameId.BRISCOLA, GameId.BRISCOLA_CHIAMATA, GameId.TRESSETTE, GameId.SETTE_E_MEZZO ->
            fortyCardGame(deck)
        GameId.SCALA_QUARANTA, GameId.BURRACO -> doubleDeckGame(deck)
        GameId.TEXAS, GameId.POKER_ITALIANO -> pokerGame(deck)
    }

    /** Poker is played with the 52-card French deck (the Italian variant uses part of it). */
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
        // Eights, nines and tens are removed: pagat gives this as a fallback for Scopa.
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
