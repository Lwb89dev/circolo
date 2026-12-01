package io.github.lwb89dev.circolo.scala40

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ScalaConfig(
    /** From 2 to 4 players. */
    val players: Int = 2,
    /** Whoever reaches this score is out: 101 normally, 201 for long games. */
    val targetScore: Int = 101,
    val firstDealer: Int = 0,
    /** The game ends if this seat is eliminated (usually the human player). */
    val stopWhenOut: Int? = null,
    val compositionId: String = DeckCompositions.FRENCH_DOUBLE_108.id,
) {
    init {
        require(players in 2..4) { "Scala Quaranta is for 2 to 4 players" }
        require(targetScore in 1..501) { "Score limit out of range" }
        require(firstDealer in 0 until players) { "No such dealer" }
        require(compositionId == DeckCompositions.FRENCH_DOUBLE_108.id) { "Two French decks with jokers are required" }
    }

    companion object {
        const val HAND_SIZE = 13
        const val OPENING = 40

        /** At the fourth time the stock runs out the hand is void: it avoids endless stalemates. */
        const val MAX_RESHUFFLES = 3
    }
}

@Serializable
enum class ScalaPhase {
    AWAITING_DEAL,

    /** The stock is finished: the discards are reshuffled. */
    AWAITING_RESHUFFLE,

    /** The player to move must draw. */
    DRAW,

    /** Has drawn: may lay down, lay off, swap, then discards. */
    PLAY,
    MATCH_OVER,
}

@Serializable
enum class MeldKind {
    /** Set of three or four: same rank, different suits. */
    SET,

    /** Run: same suit in order. */
    RUN,
}

/**
 * A meld on the table.
 *
 * @param cards for runs, in order from the bottom
 * @param low run: position of the first card (1 = low ace, 14 = high ace); set: the rank (1 = ace, 11 = jack, 12 =
 *   queen, 13 = king)
 * @param jokerSuit set with a joker: the suit the joker stands for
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

    /** Run: the position of the last card. */
    val high: Int get() = low + cards.size - 1

    val points: Int get() = Melds.points(this)
}

/** The cards (in order, for runs) of a meld to be laid. */
@Serializable
data class MeldSpec(val cards: List<CardId>, val jokerSuit: Suit? = null)

@Serializable
data class ScalaHandResult(
    /** Who went out; `null` if the hand was void (nobody scores). */
    val closer: Int?,
    /** Points taken in this hand by each seat. */
    val points: List<Int>,
    val eliminated: List<Int>,
)

/** Complete state of a game. It contains secrets: it must never be passed to the AI. */
@Serializable
data class ScalaState(
    val config: ScalaConfig,
    val phase: ScalaPhase = ScalaPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = (config.firstDealer + 1) % config.players,
    /** The face-down stock; the first card is on top. */
    val stock: List<Card> = emptyList(),
    /** The discard pile; the last card is on top. */
    val discard: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    val melds: List<Meld> = emptyList(),
    val opened: List<Boolean> = List(config.players) { false },
    /** Cards that must end up in a meld before discarding. */
    val obligations: List<CardId> = emptyList(),
    /** Cards drawn from the pile and still in hand: everyone saw them. */
    val shown: List<List<CardId>> = List(config.players) { emptyList() },
    val turnsCompleted: Int = 0,
    /** How many times the discards have been reshuffled in this hand. */
    val reshuffles: Int = 0,
    val scores: List<Int> = List(config.players) { 0 },
    val active: List<Boolean> = List(config.players) { true },
    val lastHand: ScalaHandResult? = null,
    val winner: Int? = null,
)

@Serializable
sealed interface ScalaAction {
    /** Deal or reshuffle of the discards. */
    @Serializable
    @SerialName("deal")
    data class Deal(val order: List<CardId>) : ScalaAction

    @Serializable
    @SerialName("draw-stock")
    data class DrawStock(val seat: Int) : ScalaAction

    @Serializable
    @SerialName("draw-discard")
    data class DrawDiscard(val seat: Int) : ScalaAction

    /** Lays new melds; to open they must be worth at least 40 together. */
    @Serializable
    @SerialName("lay")
    data class Lay(val seat: Int, val melds: List<MeldSpec>) : ScalaAction

    /** @param high for the joker in a run: at the top instead of the bottom */
    @Serializable
    @SerialName("attach")
    data class Attach(val seat: Int, val meld: Int, val card: CardId, val high: Boolean = true) : ScalaAction

    /** Puts [card] in place of the joker of [meld] and takes the joker back. */
    @Serializable
    @SerialName("swap")
    data class Swap(val seat: Int, val meld: Int, val card: CardId) : ScalaAction

    @Serializable
    @SerialName("discard")
    data class Discard(val seat: Int, val card: CardId) : ScalaAction
}

@Serializable
sealed interface ScalaEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val dealer: Int) : ScalaEvent

    @Serializable
    @SerialName("reshuffled")
    data object Reshuffled : ScalaEvent

    @Serializable
    @SerialName("drew-stock")
    data class DrewStock(val seat: Int) : ScalaEvent

    @Serializable
    @SerialName("drew-discard")
    data class DrewDiscard(val seat: Int, val card: Card) : ScalaEvent

    @Serializable
    @SerialName("laid")
    data class Laid(val seat: Int, val melds: List<Meld>, val opening: Boolean) : ScalaEvent

    @Serializable
    @SerialName("attached")
    data class Attached(val seat: Int, val meld: Int, val card: Card) : ScalaEvent

    @Serializable
    @SerialName("swapped")
    data class Swapped(val seat: Int, val meld: Int, val card: Card, val joker: Card) : ScalaEvent

    @Serializable
    @SerialName("discarded")
    data class Discarded(val seat: Int, val card: Card) : ScalaEvent

    @Serializable
    @SerialName("hand-ended")
    data class HandEnded(val result: ScalaHandResult, val scores: List<Int>) : ScalaEvent

    @Serializable
    @SerialName("match-ended")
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
