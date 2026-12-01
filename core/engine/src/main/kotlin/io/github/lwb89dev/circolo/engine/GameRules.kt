package io.github.lwb89dev.circolo.engine

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId

/** Who has to act now. */
sealed interface Actor {
    data class Player(val seat: Int) : Actor

    /** Chance: a shuffled deck is needed, supplied by a [DeckAuthority]. */
    data object Dealer : Actor

    /** Game over. */
    data object Nobody : Actor
}

/** Why an action was rejected. The engine exposes only a stable code: the text shown to the user is the UI's job. */
data class RuleViolation(val code: String)

sealed interface Outcome<out S, out E> {
    data class Accepted<S, E>(val state: S, val events: List<E>) : Outcome<S, E>
    data class Rejected(val violation: RuleViolation) : Outcome<Nothing, Nothing>
}

/**
 * The rules of a game as a deterministic state machine.
 *
 * [apply] is the only way to advance a game, both for local actions and (in the future) for those received from the
 * network. It is a pure function: same state and same action always give the same result. Randomness enters only as a
 * deal action ([dealAction]).
 *
 * @param S complete state (it contains secret information)
 * @param A action
 * @param E event produced by an action, useful for animations and statistics
 * @param O what a single seat may know: it is all the AI receives
 */
interface GameRules<S : Any, A : Any, E : Any, O : Any> {
    /** Identifies rule set and version, for example `scopa-classica/1`. */
    val rulesId: String

    fun actor(state: S): Actor

    fun apply(state: S, action: A): Outcome<S, E>

    /** Legal actions of the player to move; empty if it is the dealer's turn or nobody's. */
    fun legalActions(state: S): List<A>

    /** The physical cards of the game, in factory order. */
    fun deck(state: S): List<Card>

    /** How many deals have already happened (misdeals included). */
    fun shuffleCount(state: S): Int

    fun dealAction(order: List<CardId>): A

    fun observe(state: S, seat: Int): O

    /** Where each card is: used to check that none is duplicated or disappears. */
    fun zones(state: S): Map<String, List<Card>>
}
