package io.github.lwb89dev.circolo.poker

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class PokerVariant { TEXAS, ITALIAN }

@Serializable
data class PokerConfig(
    val variant: PokerVariant,
    /** Da 2 a 6. */
    val players: Int = 2,
    val startingStack: Int = 1_000,
    /** Texas: il grande buio. Italiano: l'invito. */
    val stake: Int = 10,
    /** I bui (o l'invito) salgono ogni [handsPerLevel] mani. */
    val rising: Boolean = false,
    val handsPerLevel: Int = 8,
    /** Dopo queste mani la partita finisce; 0 = fino all'ultimo. */
    val handLimit: Int = 0,
    val firstButton: Int = 0,
    /** La partita finisce se questo posto resta senza fiches. */
    val stopWhenOut: Int? = null,
    /** Dopo ogni mano tutti tornano alle fiches iniziali (partite libere, misure). */
    val refill: Boolean = false,
) {
    init {
        require(players in 2..6) { "Poker da 2 a 6 giocatori" }
        require(stake >= 2) { "Posta troppo bassa" }
        require(startingStack >= stake * 2) { "Fiches insufficienti" }
        require(handsPerLevel >= 1) { "Livelli senza mani" }
        require(handLimit >= 0) { "Limite di mani negativo" }
        require(firstButton in 0 until players) { "Mazziere inesistente" }
    }

    /** La carta più bassa del mazzo: nel poker all'italiana 11 meno i giocatori. */
    val lowestValue: Int get() = if (variant == PokerVariant.ITALIAN) 11 - players else 2

    val cardsEach: Int get() = if (variant == PokerVariant.TEXAS) 2 else 5

    /** La posta della mano [hand], salita di livello se serve. */
    fun stakeAt(hand: Int): Int {
        if (!rising) return stake
        val level = minOf(hand / handsPerLevel, LEVELS.lastIndex)
        return stake * LEVELS[level]
    }

    companion object {
        private val LEVELS = intArrayOf(1, 2, 3, 4, 6, 8, 10, 15, 20, 30)
    }
}

@Serializable
enum class Street {
    /** Texas: prima del flop. Italiano: primo giro. */
    FIRST,
    FLOP,
    TURN,
    RIVER,

    /** Italiano: il cambio delle carte. */
    DRAW,

    /** Italiano: il giro dopo il cambio. */
    SECOND,
}

@Serializable
enum class PokerPhase {
    AWAITING_DEAL,
    BETTING,
    DRAWING,

    /** Italiano: il mazzo non basta per il cambio, si rimescolano gli scarti. */
    AWAITING_RESHUFFLE,
    MATCH_OVER,
}

/** Una mossa già fatta in questa mano, pubblica. */
@Serializable
data class PokerMove(
    val seat: Int,
    val street: Street,
    val kind: MoveKind,
    /** Le fiches del posto in questo giro dopo la mossa. */
    val to: Int = 0,
    /** Il piatto prima della mossa. */
    val pot: Int = 0,
    /** Cambio: quante carte. */
    val cards: Int = 0,
)

@Serializable
enum class MoveKind { BLIND, FOLD, CHECK, CALL, BET, RAISE, DRAW }

/** Le abitudini di un giocatore, ricavate da ciò che tutti hanno visto. */
@Serializable
data class SeatStats(
    val hands: Int = 0,
    /** Mani in cui ha messo fiches di sua volontà al primo giro. */
    val voluntary: Int = 0,
    /** Mani in cui ha rilanciato (o aperto) al primo giro. */
    val raisedFirst: Int = 0,
    /** Puntate e rilanci. */
    val aggressive: Int = 0,
    val calls: Int = 0,
    /** Volte che ha lasciato davanti a una puntata dopo il primo giro. */
    val foldsLater: Int = 0,
    /** Volte che si è trovato davanti a una puntata dopo il primo giro. */
    val facedLater: Int = 0,
    val showdowns: Int = 0,
)

/** Un piatto assegnato. */
@Serializable
data class PotResult(val amount: Int, val winners: List<Int>, val eligible: List<Int>)

@Serializable
data class PokerHandResult(
    val pots: List<PotResult>,
    /** Le carte mostrate (vuoto se tutti hanno lasciato). */
    val shown: Map<Int, List<Card>>,
    /** Quanto ha vinto o perso ogni posto. */
    val delta: List<Int>,
    /** I punti mostrati, per posto. */
    val categories: Map<Int, HandCategory> = emptyMap(),
    /** Il mazziere di questa mano (lo stato è già passato al successivo). */
    val button: Int = 0,
)

/** Stato completo di una partita. Contiene segreti: non va mai passato all'IA. */
@Serializable
data class PokerState(
    val config: PokerConfig,
    val phase: PokerPhase = PokerPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val button: Int = config.firstButton,
    val turn: Int = 0,
    val street: Street = Street.FIRST,
    val stacks: List<Int> = List(config.players) { config.startingStack },
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val board: List<Card> = emptyList(),
    val stock: List<Card> = emptyList(),
    /** Carte lasciate o cambiate. */
    val muck: List<Card> = emptyList(),
    /** Fiches messe in questo giro. */
    val bets: List<Int> = List(config.players) { 0 },
    /** Fiches messe in tutta la mano. */
    val committed: List<Int> = List(config.players) { 0 },
    val folded: List<Boolean> = List(config.players) { false },
    val out: List<Boolean> = List(config.players) { false },
    /** Ha già parlato dopo l'ultimo rilancio pieno. */
    val acted: List<Boolean> = List(config.players) { false },
    val currentBet: Int = 0,
    /** L'ampiezza dell'ultima puntata o rilancio pieno. */
    val minRaise: Int = config.stake,
    val lastAggressor: Int? = null,
    /** La posta di questa mano (grande buio o invito). */
    val stake: Int = config.stake,
    /** Italiano: fiches rimaste dalle mani in cui nessuno ha aperto. */
    val carried: Int = 0,
    /** Italiano: quante volte di fila nessuno ha aperto. */
    val passedOut: Int = 0,
    val opener: Int? = null,
    /** Italiano: quante carte ha cambiato ciascuno (`null` se non ancora). */
    val drawn: List<Int?> = List(config.players) { null },
    /** Italiano: le carte scartate da ciascuno (le ricorda solo lui). */
    val discards: List<List<Card>> = List(config.players) { emptyList() },
    /** Italiano: il cambio che aspetta il rimescolamento. */
    val pendingDraw: List<CardId> = emptyList(),
    val history: List<PokerMove> = emptyList(),
    val stats: List<SeatStats> = List(config.players) { SeatStats() },
    val lastHand: PokerHandResult? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface PokerAction {
    /** Distribuzione, o rimescolamento degli scarti nel cambio. */
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : PokerAction

    @Serializable
    @SerialName("fold")
    data class Fold(val seat: Int) : PokerAction

    /** «Busso», o «passo» prima dell'apertura. */
    @Serializable
    @SerialName("check")
    data class Check(val seat: Int) : PokerAction

    @Serializable
    @SerialName("call")
    data class Call(val seat: Int) : PokerAction

    /** Puntata, apertura o rilancio: [to] è il totale del posto in questo giro. */
    @Serializable
    @SerialName("raise")
    data class Raise(val seat: Int, val to: Int) : PokerAction

    @Serializable
    @SerialName("draw")
    data class Draw(val seat: Int, val discards: List<CardId>) : PokerAction
}

sealed interface PokerEvent {
    data class Dealt(val button: Int, val stake: Int) : PokerEvent
    data class Posted(val seat: Int, val amount: Int, val big: Boolean?) : PokerEvent
    data class Folded(val seat: Int) : PokerEvent
    data class Checked(val seat: Int) : PokerEvent
    data class Called(val seat: Int, val amount: Int, val allIn: Boolean) : PokerEvent
    data class Raised(val seat: Int, val to: Int, val bet: Boolean, val allIn: Boolean) : PokerEvent
    data class Board(val street: Street, val cards: List<Card>) : PokerEvent
    data class Drew(val seat: Int, val count: Int) : PokerEvent
    data object Reshuffled : PokerEvent

    /** Nessuno ha aperto: il piatto resta per la prossima. */
    data class PassedOut(val carried: Int, val requirement: Int) : PokerEvent

    data class HandEnded(val result: PokerHandResult, val stacks: List<Int>) : PokerEvent
    data class PlayerOut(val seat: Int) : PokerEvent
    data class MatchEnded(val winner: Int?, val stacks: List<Int>) : PokerEvent
}

object PokerViolations {
    const val WRONG_PHASE = "poker.wrong-phase"
    const val INVALID_DECK = "poker.invalid-deck"
    const val NOT_YOUR_TURN = "poker.not-your-turn"
    const val CANNOT_CHECK = "poker.cannot-check"
    const val NOTHING_TO_CALL = "poker.nothing-to-call"
    const val BET_TOO_SMALL = "poker.bet-too-small"
    const val BET_TOO_BIG = "poker.bet-too-big"
    const val CANNOT_RAISE = "poker.cannot-raise"
    const val CANNOT_OPEN = "poker.cannot-open"
    const val INVALID_DRAW = "poker.invalid-draw"
}
