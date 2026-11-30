package io.github.lwb89dev.circolo.burraco

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BurracoConfig(
    /** 2 (uno contro uno) o 4 (a coppie). */
    val players: Int = 4,
    /** 2005 per la partita normale, 1005 per quella breve. */
    val targetScore: Int = 2005,
    val firstDealer: Int = 0,
    val compositionId: String = DeckCompositions.FRENCH_DOUBLE_108.id,
) {
    init {
        require(players == 2 || players == 4) { "Burraco in due o in quattro" }
        require(targetScore in 1..10_000) { "Punteggio finale fuori scala" }
        require(firstDealer in 0 until players) { "Mazziere inesistente" }
        require(compositionId == DeckCompositions.FRENCH_DOUBLE_108.id) { "Servono due mazzi francesi con i jolly" }
    }

    /** La coppia (o, in due, il giocatore) di un posto: 0 o 1. */
    fun side(seat: Int): Int = seat % 2

    companion object {
        const val SIDES = 2
        const val HAND_SIZE = 11
        const val POZZETTO_SIZE = 11
        const val BURRACO_SIZE = 7

        /** Le carte del tallone che non si giocano. */
        const val DEAD_STOCK = 2

        /** Turni di fila di solo cambio carta che fermano la mano. */
        const val STALEMATE_TURNS = 4

        const val CLOSING_BONUS = 100
        const val MISSING_POZZETTO = 100
    }
}

@Serializable
enum class BurracoPhase {
    AWAITING_DEAL,

    /** Chi è di turno pesca o raccoglie. */
    DRAW,

    /** Cala, lega, scarta. */
    PLAY,
    MATCH_OVER,
}

@Serializable
enum class MeldKind {
    /** Combinazione: stesso valore. */
    SET,

    /** Sequenza: stesso seme in ordine. */
    SEQUENCE,
}

@Serializable
enum class Burraco(val points: Int) {
    CLEAN(200),
    SEMI(150),
    DIRTY(100),
}

/**
 * Un gioco sul tavolo.
 *
 * @param cards per le sequenze dal basso all'alto; per le combinazioni la matta è in fondo
 * @param low sequenza: posizione della prima carta (1 = asso basso, 14 = asso alto);
 *            combinazione: il valore (1 = asso, 11 = fante, 12 = donna, 13 = re)
 * @param wild indice della matta in [cards], se c'è
 */
@Serializable
data class Meld(
    val id: Int,
    val side: Int,
    val kind: MeldKind,
    val cards: List<Card>,
    val low: Int,
    val wild: Int? = null,
) {
    val suit: Suit? get() = if (kind == MeldKind.SEQUENCE) cards.filterIndexed { i, _ -> i != wild }.first().suit else null

    /** Sequenza: la posizione dell'ultima carta. */
    val high: Int get() = low + cards.size - 1

    val burraco: Burraco? get() = Melds.burraco(this)

    val points: Int get() = cards.sumOf(Melds::cardPoints)
}

@Serializable
enum class HandEnd { CLOSED, STOCK, STALEMATE }

/** Il conto di una coppia in una mano. */
@Serializable
data class SideScore(
    val table: Int,
    val burraco: Int,
    val closing: Int,
    val hand: Int,
    val pozzetto: Int,
) {
    val total: Int get() = table + burraco + closing - hand - pozzetto
}

@Serializable
data class BurracoHandResult(
    val end: HandEnd,
    /** Il posto che ha chiuso, se la mano è finita con una chiusura. */
    val closer: Int?,
    val sides: List<SideScore>,
)

/** Stato completo di una partita. Contiene segreti: non va mai passato all'IA. */
@Serializable
data class BurracoState(
    val config: BurracoConfig,
    val phase: BurracoPhase = BurracoPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = (config.firstDealer + 1) % config.players,
    /** Il tallone coperto; la prima carta è in cima. */
    val stock: List<Card> = emptyList(),
    /** Il monte degli scarti; l'ultima carta è in cima. Sono tutte visibili. */
    val discard: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    /** I pozzetti ancora da prendere. */
    val pozzetti: List<List<Card>> = emptyList(),
    /** Per coppia: ha preso il pozzetto? */
    val taken: List<Boolean> = List(BurracoConfig.SIDES) { false },
    val melds: List<Meld> = emptyList(),
    /** Carte raccolte dal monte e ancora in mano: le hanno viste tutti. */
    val shown: List<List<CardId>> = List(config.players) { emptyList() },
    /** L'unica carta raccolta dal monte in questo turno: non si può riscartare. */
    val lockedDiscard: CardId? = null,
    val meldedThisTurn: Boolean = false,
    /** Turni di fila di solo cambio carta. */
    val idleSwaps: Int = 0,
    /** È stata pescata la terzultima carta: la mano finisce con questo turno. */
    val lastTurn: Boolean = false,
    val scores: List<Int> = List(BurracoConfig.SIDES) { 0 },
    val lastHand: BurracoHandResult? = null,
    /** La coppia vincitrice. */
    val winner: Int? = null,
)

@Serializable
sealed interface BurracoAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : BurracoAction

    @Serializable
    @SerialName("draw-stock")
    data class DrawStock(val seat: Int) : BurracoAction

    /** Raccoglie tutto il monte degli scarti. */
    @Serializable
    @SerialName("take-discard")
    data class TakeDiscard(val seat: Int) : BurracoAction

    /** Apre un gioco nuovo con queste carte. */
    @Serializable
    @SerialName("lay")
    data class Lay(val seat: Int, val cards: List<CardId>) : BurracoAction

    /** Lega una o più carte insieme a un gioco della propria coppia. */
    @Serializable
    @SerialName("attach")
    data class Attach(val seat: Int, val meld: Int, val cards: List<CardId>) : BurracoAction

    @Serializable
    @SerialName("discard")
    data class Discard(val seat: Int, val card: CardId) : BurracoAction
}

sealed interface BurracoEvent {
    data class Dealt(val dealer: Int) : BurracoEvent

    data class DrewStock(val seat: Int, val lastTurn: Boolean) : BurracoEvent

    data class TookDiscard(val seat: Int, val cards: List<Card>) : BurracoEvent

    data class Laid(val seat: Int, val meld: Meld) : BurracoEvent

    data class Attached(val seat: Int, val meld: Meld, val cards: List<Card>) : BurracoEvent

    data class TookPozzetto(val seat: Int, val direct: Boolean) : BurracoEvent

    data class Discarded(val seat: Int, val card: Card) : BurracoEvent

    data class HandEnded(val result: BurracoHandResult, val scores: List<Int>) : BurracoEvent

    data class MatchEnded(val winner: Int, val scores: List<Int>) : BurracoEvent
}

object BurracoViolations {
    const val WRONG_PHASE = "burraco.wrong-phase"
    const val INVALID_DECK = "burraco.invalid-deck"
    const val NOT_YOUR_TURN = "burraco.not-your-turn"
    const val CARD_NOT_IN_HAND = "burraco.card-not-in-hand"
    const val NOTHING_TO_DRAW = "burraco.nothing-to-draw"
    const val INVALID_MELD = "burraco.invalid-meld"
    const val CANNOT_ATTACH = "burraco.cannot-attach"
    const val DUPLICATE_SET = "burraco.duplicate-set"
    const val MUST_KEEP_CARD = "burraco.must-keep-card"
    const val DISCARD_TAKEN = "burraco.discard-taken-card"
    const val NO_BURRACO = "burraco.no-burraco"
    const val CLOSE_WITH_WILD = "burraco.close-with-wild"
}
