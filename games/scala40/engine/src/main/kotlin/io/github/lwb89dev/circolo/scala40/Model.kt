package io.github.lwb89dev.circolo.scala40

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ScalaConfig(
    /** Da 2 a 4 giocatori. */
    val players: Int = 2,
    /** Chi raggiunge questo punteggio esce: 101 di norma, 201 per partite lunghe. */
    val targetScore: Int = 101,
    val firstDealer: Int = 0,
    /** La partita finisce se questo posto viene eliminato (di solito il giocatore umano). */
    val stopWhenOut: Int? = null,
    val compositionId: String = DeckCompositions.FRENCH_DOUBLE_108.id,
) {
    init {
        require(players in 2..4) { "Scala Quaranta da 2 a 4 giocatori" }
        require(targetScore in 1..501) { "Punteggio limite fuori scala" }
        require(firstDealer in 0 until players) { "Mazziere inesistente" }
        require(compositionId == DeckCompositions.FRENCH_DOUBLE_108.id) { "Servono due mazzi francesi con i jolly" }
    }

    companion object {
        const val HAND_SIZE = 13
        const val OPENING = 40

        /** Al quarto esaurimento del mazzo la mano si annulla: evita gli stalli senza fine. */
        const val MAX_RESHUFFLES = 3
    }
}

@Serializable
enum class ScalaPhase {
    AWAITING_DEAL,

    /** Il mazzo è finito: si rimescolano gli scarti. */
    AWAITING_RESHUFFLE,

    /** Chi è di turno deve pescare. */
    DRAW,

    /** Ha pescato: può calare, attaccare, sostituire, poi scarta. */
    PLAY,
    MATCH_OVER,
}

@Serializable
enum class MeldKind {
    /** Tris o poker: stesso valore, semi diversi. */
    SET,

    /** Scala: stesso seme in ordine. */
    RUN,
}

/**
 * Una combinazione sul tavolo.
 *
 * @param cards per le scale, in ordine dal basso
 * @param low scala: posizione della prima carta (1 = asso basso, 14 = asso alto);
 *            tris: il valore (1 = asso, 11 = fante, 12 = donna, 13 = re)
 * @param jokerSuit tris con jolly: il seme che il jolly sostituisce
 */
@Serializable
data class Meld(
    val id: Int,
    val owner: Int,
    val kind: MeldKind,
    val cards: List<Card>,
    val low: Int,
    val jokerSuit: Suit? = null,
) {
    val hasJoker: Boolean get() = cards.any { it.isJoker }

    val suit: Suit? get() = if (kind == MeldKind.RUN) cards.first { !it.isJoker }.suit else null

    /** Scala: la posizione dell'ultima carta. */
    val high: Int get() = low + cards.size - 1

    val points: Int get() = Melds.points(this)
}

/** Le carte (in ordine, per le scale) di una combinazione da calare. */
@Serializable
data class MeldSpec(val cards: List<CardId>, val jokerSuit: Suit? = null)

@Serializable
data class ScalaHandResult(
    /** Chi ha chiuso; `null` se la mano è stata annullata (nessuno prende punti). */
    val closer: Int?,
    /** Punti presi in questa mano da ciascun posto. */
    val points: List<Int>,
    val eliminated: List<Int>,
)

/** Stato completo di una partita. Contiene segreti: non va mai passato all'IA. */
@Serializable
data class ScalaState(
    val config: ScalaConfig,
    val phase: ScalaPhase = ScalaPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = (config.firstDealer + 1) % config.players,
    /** Il mazzo coperto; la prima carta è in cima. */
    val stock: List<Card> = emptyList(),
    /** Il pozzo degli scarti; l'ultima carta è in cima. */
    val discard: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val melds: List<Meld> = emptyList(),
    val opened: List<Boolean> = List(config.players) { false },
    /** Carte che devono finire in una combinazione prima di scartare. */
    val obligations: List<CardId> = emptyList(),
    /** Carte pescate dal pozzo e ancora in mano: le hanno viste tutti. */
    val shown: List<List<CardId>> = List(config.players) { emptyList() },
    val turnsCompleted: Int = 0,
    /** Quante volte in questa mano si sono rimescolati gli scarti. */
    val reshuffles: Int = 0,
    val scores: List<Int> = List(config.players) { 0 },
    val active: List<Boolean> = List(config.players) { true },
    val lastHand: ScalaHandResult? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface ScalaAction {
    /** Distribuzione o rimescolamento degli scarti. */
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : ScalaAction

    @Serializable
    @SerialName("draw-stock")
    data class DrawStock(val seat: Int) : ScalaAction

    @Serializable
    @SerialName("draw-discard")
    data class DrawDiscard(val seat: Int) : ScalaAction

    /** Cala combinazioni nuove; per aprire devono valere insieme almeno 40. */
    @Serializable
    @SerialName("lay")
    data class Lay(val seat: Int, val melds: List<MeldSpec>) : ScalaAction

    /** @param high per il jolly in una scala: in cima anziché in fondo */
    @Serializable
    @SerialName("attach")
    data class Attach(val seat: Int, val meld: Int, val card: CardId, val high: Boolean = true) : ScalaAction

    /** Mette [card] al posto del jolly di [meld] e riprende il jolly. */
    @Serializable
    @SerialName("swap")
    data class Swap(val seat: Int, val meld: Int, val card: CardId) : ScalaAction

    @Serializable
    @SerialName("discard")
    data class Discard(val seat: Int, val card: CardId) : ScalaAction
}

sealed interface ScalaEvent {
    data class Dealt(val dealer: Int) : ScalaEvent

    data object Reshuffled : ScalaEvent

    data class DrewStock(val seat: Int) : ScalaEvent

    data class DrewDiscard(val seat: Int, val card: Card) : ScalaEvent

    data class Laid(val seat: Int, val melds: List<Meld>, val opening: Boolean) : ScalaEvent

    data class Attached(val seat: Int, val meld: Int, val card: Card) : ScalaEvent

    data class Swapped(val seat: Int, val meld: Int, val card: Card, val joker: Card) : ScalaEvent

    data class Discarded(val seat: Int, val card: Card) : ScalaEvent

    data class HandEnded(val result: ScalaHandResult, val scores: List<Int>) : ScalaEvent

    data class MatchEnded(val winner: Int?, val scores: List<Int>) : ScalaEvent
}

object ScalaViolations {
    const val WRONG_PHASE = "scala.wrong-phase"
    const val INVALID_DECK = "scala.invalid-deck"
    const val NOT_YOUR_TURN = "scala.not-your-turn"
    const val CARD_NOT_IN_HAND = "scala.card-not-in-hand"
    const val NOT_OPENED = "scala.not-opened"
    const val OPENING_TOO_LOW = "scala.opening-below-40"
    const val INVALID_MELD = "scala.invalid-meld"
    const val CANNOT_ATTACH = "scala.cannot-attach"
    const val CANNOT_SWAP = "scala.cannot-swap"
    const val MUST_KEEP_CARD = "scala.must-keep-card"
    const val UNUSABLE = "scala.taken-card-unusable"
    const val MUST_USE_TAKEN = "scala.must-use-taken-card"
    const val CARD_FITS_TABLE = "scala.discard-fits-table"
    const val CANNOT_DISCARD_JOKER = "scala.discard-joker-before-opening"
    const val NO_CLOSING_FIRST_ROUND = "scala.no-closing-first-round"
    const val NOTHING_TO_DRAW = "scala.nothing-to-draw"
}
