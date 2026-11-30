package io.github.lwb89dev.circolo.briscola

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BriscolaConfig(
    /** 2 giocatori, oppure 4 a coppie (posti 0+2 contro 1+3). */
    val players: Int = 2,
    /** Mani da vincere: 1 = partita singola, 2 = al meglio di tre, 3 = al meglio di cinque. */
    val handsToWin: Int = 1,
    val firstDealer: Int = 0,
    /** `latin-40` o `french-40`: cambia solo l'identità delle figure. */
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players == 2 || players == 4) { "La Briscola si gioca in 2 o in 4" }
        require(handsToWin in 1..9) { "Numero di mani fuori scala" }
        require(firstDealer in 0 until players) { "Mazziere inesistente" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "La Briscola usa un mazzo da 40 carte"
        }
    }

    fun teamOf(seat: Int): Int = seat % TEAMS

    fun nextSeat(seat: Int): Int = (seat + 1) % players

    companion object {
        const val TEAMS = 2
        const val HAND_SIZE = 3
    }
}

@Serializable
enum class BriscolaPhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

@Serializable
data class PlayedCard(val seat: Int, val card: Card)

/** Una presa conclusa: informazione pubblica. */
@Serializable
data class Trick(val plays: List<PlayedCard>, val winner: Int, val points: Int) {
    val leader: Int get() = plays.first().seat
}

@Serializable
data class HandResult(
    /** Punti delle due squadre: sommano sempre 120. */
    val points: List<Int>,
    /** `null` con 60 pari. */
    val winner: Int?,
)

/** Stato completo di una partita. Contiene segreti: non va mai passato all'IA. */
@Serializable
data class BriscolaState(
    val config: BriscolaConfig,
    val phase: BriscolaPhase = BriscolaPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = config.nextSeat(config.firstDealer),
    /** Mazzo coperto; la prima carta è in cima, l'ultima è la briscola scoperta. */
    val stock: List<Card> = emptyList(),
    /** La carta girata per indicare il seme di briscola. */
    val trump: Card? = null,
    /** Chi ha pescato la carta scoperta, che tutti hanno visto prendere. */
    val trumpDrawnBy: Int? = null,
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    /** La presa in corso. */
    val current: List<PlayedCard> = emptyList(),
    /** Le prese di questa mano. */
    val tricks: List<Trick> = emptyList(),
    /** Mani vinte, per squadra. */
    val handsWon: List<Int> = List(BriscolaConfig.TEAMS) { 0 },
    val lastHand: HandResult? = null,
    /** A partita conclusa, `null` significa pareggio. */
    val winner: Int? = null,
)

@Serializable
sealed interface BriscolaAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : BriscolaAction

    @Serializable
    @SerialName("play")
    data class Play(val seat: Int, val card: CardId) : BriscolaAction
}

sealed interface BriscolaEvent {
    data class Dealt(val dealer: Int, val trump: Card) : BriscolaEvent

    data class Played(val play: PlayedCard) : BriscolaEvent

    data class TrickTaken(val trick: Trick) : BriscolaEvent

    /** Dopo la presa si pesca, cominciando da chi ha vinto. */
    data class Drawn(val seats: List<Int>, val trumpTakenBy: Int?) : BriscolaEvent

    data class HandScored(val result: HandResult, val handsWon: List<Int>) : BriscolaEvent

    data class MatchEnded(val winner: Int?, val handsWon: List<Int>) : BriscolaEvent
}

object BriscolaViolations {
    const val WRONG_PHASE = "briscola.wrong-phase"
    const val INVALID_DECK = "briscola.invalid-deck"
    const val NOT_YOUR_TURN = "briscola.not-your-turn"
    const val CARD_NOT_IN_HAND = "briscola.card-not-in-hand"
}
