package io.github.lwb89dev.circolo.tressette

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Rank
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TressetteConfig(
    /** 4 a coppie (posti 0+2 contro 1+3), oppure 2 con il mazzo da pescare. */
    val players: Int = 4,
    val targetScore: Int = 21,
    /** Accuse (buon gioco): napoletana e tris o poker di tre, due e assi. */
    val declarations: Boolean = true,
    val firstDealer: Int = 0,
    val compositionId: String = DeckCompositions.LATIN_40.id,
) {
    init {
        require(players == 2 || players == 4) { "Il Tressette si gioca in 2 o in 4" }
        require(targetScore in 1..101) { "Punteggio obiettivo fuori scala" }
        require(firstDealer in 0 until players) { "Mazziere inesistente" }
        require(compositionId == DeckCompositions.LATIN_40.id || compositionId == DeckCompositions.FRENCH_40.id) {
            "Il Tressette usa un mazzo da 40 carte"
        }
    }

    fun teamOf(seat: Int): Int = seat % TEAMS

    fun nextSeat(seat: Int): Int = (seat + 1) % players

    companion object {
        const val TEAMS = 2
        const val HAND_SIZE = 10
    }
}

@Serializable
enum class TressettePhase {
    AWAITING_DEAL,
    PLAYING,
    MATCH_OVER,
}

/**
 * Le comunicazioni ammesse a chi esce, in quattro. Si possono dire solo se vere.
 */
@Serializable
enum class Signal {
    /** «Busso»: ho la carta più alta rimasta di questo seme; giocami la tua più alta. */
    BUSSO,

    /** «Striscio»: ho ancora altre carte basse (dal re in giù) di questo seme. */
    STRISCIO,

    /** «Volo»: di questo seme non ne ho più. */
    VOLO,
}

@Serializable
data class TrickPlay(val seat: Int, val card: Card, val signal: Signal? = null)

/** Una presa conclusa; [thirds] sono i terzi di punto delle carte raccolte. */
@Serializable
data class Trick(val plays: List<TrickPlay>, val winner: Int, val thirds: Int) {
    val leader: Int get() = plays.first().seat
    val suit: Suit get() = plays.first().card.suit!!
}

@Serializable
enum class DeclarationKind {
    NAPOLETANA,
    THREE_OF_A_KIND,
    FOUR_OF_A_KIND,
}

/** Un'accusa: rende pubbliche le carte che la compongono. */
@Serializable
data class Declaration(
    val seat: Int,
    val kind: DeclarationKind,
    val cards: List<Card>,
    val points: Int,
) {
    /** Per la napoletana il seme, per tris e poker il valore. */
    val suit: Suit? get() = if (kind == DeclarationKind.NAPOLETANA) cards.first().suit else null
    val rank: Rank? get() = if (kind == DeclarationKind.NAPOLETANA) null else cards.first().rank
}

/** Una carta pescata e mostrata, nella variante in due. */
@Serializable
data class DrawnCard(val seat: Int, val card: Card)

@Serializable
data class HandResult(
    /** Terzi di punto raccolti con le prese, compreso il punto dell'ultima. */
    val thirds: List<Int>,
    /** Punti da accuse. */
    val declared: List<Int>,
    /** Punti della mano: prese (frazioni scartate) più accuse. */
    val points: List<Int>,
    val lastTrickTeam: Int,
)

@Serializable
data class TressetteState(
    val config: TressetteConfig,
    val phase: TressettePhase = TressettePhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = config.nextSeat(config.firstDealer),
    /** Solo in due: la prima carta è in cima. */
    val stock: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val current: List<TrickPlay> = emptyList(),
    val tricks: List<Trick> = emptyList(),
    val declarations: List<Declaration> = emptyList(),
    val draws: List<DrawnCard> = emptyList(),
    val totals: List<Int> = List(TressetteConfig.TEAMS) { 0 },
    val lastHand: HandResult? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface TressetteAction {
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : TressetteAction

    @Serializable
    @SerialName("play")
    data class Play(val seat: Int, val card: CardId, val signal: Signal? = null) : TressetteAction
}

sealed interface TressetteEvent {
    data class Dealt(val dealer: Int) : TressetteEvent

    data class Played(val play: TrickPlay) : TressetteEvent

    data class TrickTaken(val trick: Trick) : TressetteEvent

    data class Declared(val declarations: List<Declaration>) : TressetteEvent

    data class Drawn(val cards: List<DrawnCard>) : TressetteEvent

    data class HandScored(val result: HandResult, val totals: List<Int>) : TressetteEvent

    data class MatchEnded(val winner: Int, val totals: List<Int>) : TressetteEvent
}

object TressetteViolations {
    const val WRONG_PHASE = "tressette.wrong-phase"
    const val INVALID_DECK = "tressette.invalid-deck"
    const val NOT_YOUR_TURN = "tressette.not-your-turn"
    const val CARD_NOT_IN_HAND = "tressette.card-not-in-hand"
    const val MUST_FOLLOW = "tressette.must-follow-suit"
    const val SIGNAL_NOT_ALLOWED = "tressette.signal-not-allowed"
}
