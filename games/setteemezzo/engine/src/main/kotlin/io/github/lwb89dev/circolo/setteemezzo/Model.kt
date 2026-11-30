package io.github.lwb89dev.circolo.setteemezzo

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Come il banco cambia mano. */
@Serializable
enum class BankRule {
    /** Passa a chi fa sette e mezzo reale (con due carte) battendo il banco. */
    TRADITIONAL,

    /** Passa a ogni mano al giocatore successivo: tutti fanno il banco. */
    ROTATING,
}

@Serializable
data class SetteConfig(
    /** Giocatori al tavolo, banco compreso. */
    val players: Int = 2,
    /** Quante mani si giocano. */
    val hands: Int = 10,
    val bankRule: BankRule = BankRule.TRADITIONAL,
    /** Il re di denari è la matta. */
    val matta: Boolean = true,
    val firstBanker: Int = 1,
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players in 2..6) { "Sette e mezzo: da 2 a 6 giocatori" }
        require(hands in 1..200) { "Numero di mani fuori scala" }
        require(firstBanker in 0 until players) { "Banco inesistente" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "Sette e mezzo usa un mazzo da 40 carte"
        }
    }

    fun nextSeat(seat: Int): Int = (seat + 1) % players
}

@Serializable
enum class SettePhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

@Serializable
enum class SeatStatus {
    /** Deve ancora decidere (o sta pescando). */
    PLAYING,
    STOOD,
    BUSTED,
}

/** Le carte di un posto: la prima è coperta, le altre scoperte. */
@Serializable
data class SetteHand(
    val hidden: Card? = null,
    val open: List<Card> = emptyList(),
    val status: SeatStatus = SeatStatus.PLAYING,
    /** La carta coperta è stata mostrata a tutti. */
    val revealed: Boolean = false,
) {
    val cards: List<Card> get() = listOfNotNull(hidden) + open
}

/** Esito di un giocatore contro il banco in una mano. */
@Serializable
data class PunterResult(
    val seat: Int,
    /** Punti guadagnati (positivi) o persi (negativi) dal giocatore. */
    val points: Int,
    /** Sette e mezzo reale: con due carte. */
    val reale: Boolean,
)

@Serializable
data class SetteHandResult(
    val banker: Int,
    val bankerPoints: Int,
    val punters: List<PunterResult>,
    val nextBanker: Int,
)

/** Stato completo di una partita. Contiene segreti: non va mai passato all'IA. */
@Serializable
data class SetteState(
    val config: SetteConfig,
    val phase: SettePhase = SettePhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val banker: Int = config.firstBanker,
    val turn: Int = config.nextSeat(config.firstBanker),
    /** Il mazzo coperto; la prima carta è in cima. */
    val stock: List<Card> = emptyList(),
    val seats: List<SetteHand> = List(config.players) { SetteHand() },
    val scores: List<Int> = List(config.players) { 0 },
    val lastHand: SetteHandResult? = null,
    /** A partita finita, `null` significa parità al primo posto. */
    val winner: Int? = null,
)

@Serializable
sealed interface SetteAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : SetteAction

    /** «Carta!»: pescare una carta scoperta. */
    @Serializable
    @SerialName("hit")
    data class Hit(val seat: Int) : SetteAction

    /** «Sto». */
    @Serializable
    @SerialName("stand")
    data class Stand(val seat: Int) : SetteAction
}

sealed interface SetteEvent {
    data class Dealt(val banker: Int) : SetteEvent

    data class Drew(val seat: Int, val card: Card) : SetteEvent

    data class Stood(val seat: Int) : SetteEvent

    data class Busted(val seat: Int, val hidden: Card) : SetteEvent

    data class SevenAndHalf(val seat: Int, val reale: Boolean) : SetteEvent

    data class HandScored(val result: SetteHandResult, val scores: List<Int>) : SetteEvent

    data class BankPassed(val from: Int, val to: Int) : SetteEvent

    data class MatchEnded(val winner: Int?, val scores: List<Int>) : SetteEvent
}

object SetteViolations {
    const val WRONG_PHASE = "sette.wrong-phase"
    const val INVALID_DECK = "sette.invalid-deck"
    const val NOT_YOUR_TURN = "sette.not-your-turn"
}
