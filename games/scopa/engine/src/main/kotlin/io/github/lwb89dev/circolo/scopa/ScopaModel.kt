package io.github.lwb89dev.circolo.scopa

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ScopaConfig(
    /** 2 giocatori, oppure 4 a coppie (posti 0+2 contro 1+3). */
    val players: Int = 2,
    val targetScore: Int = 11,
    val firstDealer: Int = 0,
    /** `latin-40` o `french-40`: cambia solo l'identità delle figure. */
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players == 2 || players == 4) { "La Scopa si gioca in 2 o in 4" }
        require(targetScore in 1..101) { "Punteggio obiettivo fuori scala" }
        require(firstDealer in 0 until players) { "Mazziere inesistente" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "La Scopa usa un mazzo da 40 carte"
        }
    }

    fun teamOf(seat: Int): Int = seat % TEAMS

    fun nextSeat(seat: Int): Int = (seat + 1) % players

    companion object {
        const val TEAMS = 2
        const val HAND_SIZE = 3
        const val TABLE_SIZE = 4
    }
}

@Serializable
enum class ScopaPhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

/** Una giocata, informazione pubblica per tutti i posti. */
@Serializable
data class PlayedMove(
    val seat: Int,
    val card: Card,
    val taken: List<Card>,
    val sweep: Boolean,
    /** Quale distribuzione di tre carte (0 = la prima). */
    val deal: Int,
)

@Serializable
data class TeamRoundScore(
    val cards: Int,
    val coins: Int,
    val settebello: Boolean,
    /** Totale della primiera, `null` se manca almeno un seme. */
    val primiera: Int?,
    val primieraCards: List<Card>,
    val sweeps: Int,
    val points: Int,
)

@Serializable
data class RoundScore(
    val teams: List<TeamRoundScore>,
    val cardsWinner: Int?,
    val coinsWinner: Int?,
    val settebelloWinner: Int?,
    val primieraWinner: Int?,
)

/** Stato completo di una partita. Contiene segreti: non va mai passato all'IA. */
@Serializable
data class ScopaState(
    val config: ScopaConfig,
    val phase: ScopaPhase = ScopaPhase.AWAITING_DEAL,
    val roundIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = config.nextSeat(config.firstDealer),
    val deal: Int = 0,
    /** Mazzo coperto; la prima carta è in cima. */
    val stock: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val table: List<Card> = emptyList(),
    /** Carte prese, per squadra. */
    val captured: List<List<Card>> = List(ScopaConfig.TEAMS) { emptyList() },
    val sweeps: List<Int> = List(ScopaConfig.TEAMS) { 0 },
    val lastCapturingTeam: Int? = null,
    val moves: List<PlayedMove> = emptyList(),
    val openingTable: List<Card> = emptyList(),
    val totals: List<Int> = List(ScopaConfig.TEAMS) { 0 },
    val lastRound: RoundScore? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface ScopaAction {
    /** Il mazziere distribuisce: l'ordine viene da una `DeckAuthority`. */
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : ScopaAction

    /**
     * Un giocatore cala [card] prendendo [take] (vuoto se la carta resta sul tavolo).
     * [take] è sempre ordinato per id, così due azioni uguali sono `equals`.
     */
    @Serializable
    @SerialName("play")
    data class Play(val seat: Int, val card: CardId, val take: List<CardId> = emptyList()) : ScopaAction {
        companion object {
            fun of(seat: Int, card: Card, take: Collection<Card> = emptyList()): Play =
                Play(seat, card.id, take.map(Card::id).sortedBy(CardId::value))
        }
    }
}

sealed interface ScopaEvent {
    data class Dealt(val dealer: Int, val table: List<Card>) : ScopaEvent

    /** Troppi re sul tavolo: si rimescola e distribuisce di nuovo lo stesso mazziere. */
    data class Misdeal(val table: List<Card>) : ScopaEvent

    data class Played(val move: PlayedMove) : ScopaEvent

    data class HandsRefilled(val deal: Int) : ScopaEvent

    /** A fine smazzata le carte rimaste vanno a chi ha preso per ultimo. */
    data class TableAwarded(val team: Int, val cards: List<Card>) : ScopaEvent

    data class RoundScored(val score: RoundScore, val totals: List<Int>) : ScopaEvent

    data class MatchEnded(val winner: Int, val totals: List<Int>) : ScopaEvent
}

/** Codici di rifiuto: la UI e il tutorial li traducono in spiegazioni. */
object ScopaViolations {
    const val WRONG_PHASE = "scopa.wrong-phase"
    const val INVALID_DECK = "scopa.invalid-deck"
    const val NOT_YOUR_TURN = "scopa.not-your-turn"
    const val CARD_NOT_IN_HAND = "scopa.card-not-in-hand"
    const val CARD_NOT_ON_TABLE = "scopa.card-not-on-table"
    const val MUST_CAPTURE = "scopa.must-capture"
    const val MUST_TAKE_SINGLE = "scopa.must-take-single"
    const val TAKE_ONLY_ONE = "scopa.take-only-one"
    const val SUM_MISMATCH = "scopa.sum-mismatch"
}
