package io.github.lwb89dev.circolo.table

import io.github.lwb89dev.circolo.ai.Agent
import io.github.lwb89dev.circolo.ai.Difficulty
import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.engine.GameRules
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** The human player always sits at seat 0, at the bottom. */
const val HUMAN_SEAT = 0

/**
 * What a game must tell in order to be played at the shared table: rules, saving, opponents and result. Presentation
 * stays in the game's UI.
 */
interface TableGame<S : Any, A : Any, E : Any, O : Any> {
    val gameId: String
    val rules: GameRules<S, A, E, O>
    val actionSerializer: KSerializer<A>

    /** Completes the configuration of a new game (for example by drawing the dealer). */
    fun prepareConfig(config: JsonElement, random: Long): JsonElement = config

    /** The same for a game among people: nothing in it favours the first seat. */
    fun prepareSharedConfig(config: JsonElement, random: Long): JsonElement = prepareConfig(config, random)

    /** From the saved configuration to the initial state. */
    fun initialState(config: JsonElement): S

    fun agent(difficulty: Difficulty): Agent<O, A>

    /** The opponent of the chosen level. Poker has seven, beyond the five shared ones. */
    fun opponent(level: Int): Agent<O, A> = agent(Difficulty.ofLevel(level))

    /** Who gives advice: normally the strongest level. */
    fun adviser(): Agent<O, A> = agent(Difficulty.CHAMPION)

    /** After these events we wait for the player to continue (end of a hand). */
    fun pauses(events: List<E>): Boolean

    /** How long to keep a move on screen, relative to the normal pace. */
    fun holdFactor(events: List<E>): Float = 1f

    /**
     * `true` if the table moves to the new state at once and then pauses to show it (cards move as soon as you tap).
     * `false` if the move must be shown before its effect, like a trick about to be collected.
     */
    val instant: Boolean get() = false

    /** The hands of all seats: shown only in the open-card game. */
    fun hands(state: S): List<List<Card>>

    /** Result for the statistics, once the game is over, seen from seat [HUMAN_SEAT]. */
    fun outcome(state: S, log: List<A>): TableOutcome
}

data class TableOutcome(
    /** `win`, `loss` or `draw`. */
    val result: String,
    val score: Int,
    val opponentScore: Int,
    /** Game-specific data, in JSON. */
    val details: String = "{}",
)

/** How a game was set up. */
@Serializable
data class TableSetup(
    val difficulty: Int,
    val deckId: String,
    val players: Int,
    /** Game configuration. */
    val config: JsonElement,
    /** Practice game with open cards: it does not count in the statistics. */
    val openCards: Boolean = false,
)

/** What ends up in the database next to the move log. */
@Serializable
data class SavedTable(val config: JsonElement, val players: Int, val openCards: Boolean = false)
