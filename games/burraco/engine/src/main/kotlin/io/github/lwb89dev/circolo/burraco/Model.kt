package io.github.lwb89dev.circolo.burraco

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.cards.DeckCompositions
import io.github.lwb89dev.circolo.cards.Suit
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class BurracoConfig(
    /** 2 (one against one) or 4 (in pairs). */
    val players: Int = 4,
    /** 2005 for the normal game, 1005 for the short one. */
    val targetScore: Int = 2005,
    val firstDealer: Int = 0,
    val compositionId: String = DeckCompositions.FRENCH_DOUBLE_108.id,
) {
    init {
        require(players == 2 || players == 4) { "Burraco is for two or four" }
        require(targetScore in 1..10_000) { "Final score out of range" }
        require(firstDealer in 0 until players) { "No such dealer" }
        require(compositionId == DeckCompositions.FRENCH_DOUBLE_108.id) { "Two French decks with jokers are required" }
    }

    /** The pair (or, with two players, the player) of a seat: 0 or 1. */
    fun side(seat: Int): Int = seat % 2

    companion object {
        const val SIDES = 2
        const val HAND_SIZE = 11
        const val POZZETTO_SIZE = 11
        const val BURRACO_SIZE = 7

        /** The stock cards that are not played. */
        const val DEAD_STOCK = 2

        /** Consecutive card-swap-only turns that stop the hand. */
        const val STALEMATE_TURNS = 4

        const val CLOSING_BONUS = 100
        const val MISSING_POZZETTO = 100
    }
}

@Serializable
enum class BurracoPhase {
    AWAITING_DEAL,

    /** The player to move draws or picks up. */
    DRAW,

    /** Lay down, lay off, discard. */
    PLAY,
    MATCH_OVER,
}

@Serializable
enum class MeldKind {
    /** Set: same rank. */
    SET,

    /** Run: same suit in order. */
    SEQUENCE,
}

@Serializable
enum class Burraco(val points: Int) {
    CLEAN(200),
    SEMI(150),
    DIRTY(100),
}

/**
 * A meld on the table.
 *
 * @param cards for runs from bottom to top; for sets the wild is at the end
 * @param low run: position of the first card (1 = low ace, 14 = high ace); set: the rank (1 = ace, 11 = jack, 12 =
 *   queen, 13 = king)
 * @param wild index of the wild in [cards], if there is one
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

    /** Run: the position of the last card. */
    val high: Int get() = low + cards.size - 1

    val burraco: Burraco? get() = Melds.burraco(this)

    val points: Int get() = cards.sumOf(Melds::cardPoints)
}

@Serializable
enum class HandEnd { CLOSED, STOCK, STALEMATE }

/** A pair's score in one hand. */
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
    /** The seat that went out, if the hand ended that way. */
    val closer: Int?,
    val sides: List<SideScore>,
)

/** Complete state of a game. It contains secrets: it must never be passed to the AI. */
@Serializable
data class BurracoState(
    val config: BurracoConfig,
    val phase: BurracoPhase = BurracoPhase.AWAITING_DEAL,
    val handIndex: Int = 0,
    val shuffleCount: Int = 0,
    val dealer: Int = config.firstDealer,
    val turn: Int = (config.firstDealer + 1) % config.players,
    /** The face-down stock; the first card is on top. */
    val stock: List<Card> = emptyList(),
    /** The discard pile; the last card is on top. All are visible. */
    val discard: List<Card> = emptyList(),
    val hands: List<List<Card>> = List(config.players) { emptyList() },
    /** The pozzetti still to be taken. */
    val pozzetti: List<List<Card>> = emptyList(),
    /** Per pair: has it taken the pozzetto? */
    val taken: List<Boolean> = List(BurracoConfig.SIDES) { false },
    val melds: List<Meld> = emptyList(),
    /** Cards picked up from the pile and still in hand: everyone saw them. */
    val shown: List<List<CardId>> = List(config.players) { emptyList() },
    /** The only card picked up from the pile this turn: it cannot be discarded again. */
    val lockedDiscard: CardId? = null,
    val meldedThisTurn: Boolean = false,
    /** Consecutive card-swap-only turns. */
    val idleSwaps: Int = 0,
    /** The third-from-last card has been drawn: the hand ends with this turn. */
    val lastTurn: Boolean = false,
    val scores: List<Int> = List(BurracoConfig.SIDES) { 0 },
    val lastHand: BurracoHandResult? = null,
    /** The winning pair. */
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

    /** Picks up the whole discard pile. */
    @Serializable
    @SerialName("take-discard")
    data class TakeDiscard(val seat: Int) : BurracoAction

    /** Opens a new meld with these cards. */
    @Serializable
    @SerialName("lay")
    data class Lay(val seat: Int, val cards: List<CardId>) : BurracoAction

    /** Adds one or more cards together to a meld of one's own pair. */
    @Serializable
    @SerialName("attach")
    data class Attach(val seat: Int, val meld: Int, val cards: List<CardId>) : BurracoAction

    @Serializable
    @SerialName("discard")
    data class Discard(val seat: Int, val card: CardId) : BurracoAction
}

@Serializable
sealed interface BurracoEvent {
    @Serializable
    @SerialName("dealt")
    data class Dealt(val dealer: Int) : BurracoEvent

    @Serializable
    @SerialName("drew-stock")
    data class DrewStock(val seat: Int, val lastTurn: Boolean) : BurracoEvent

    @Serializable
    @SerialName("took-discard")
    data class TookDiscard(val seat: Int, val cards: List<Card>) : BurracoEvent

    @Serializable
    @SerialName("laid")
    data class Laid(val seat: Int, val meld: Meld) : BurracoEvent

    @Serializable
    @SerialName("attached")
    data class Attached(val seat: Int, val meld: Meld, val cards: List<Card>) : BurracoEvent

    @Serializable
    @SerialName("took-pozzetto")
    data class TookPozzetto(val seat: Int, val direct: Boolean) : BurracoEvent

    @Serializable
    @SerialName("discarded")
    data class Discarded(val seat: Int, val card: Card) : BurracoEvent

    @Serializable
    @SerialName("hand-ended")
    data class HandEnded(val result: BurracoHandResult, val scores: List<Int>) : BurracoEvent

    @Serializable
    @SerialName("match-ended")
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
