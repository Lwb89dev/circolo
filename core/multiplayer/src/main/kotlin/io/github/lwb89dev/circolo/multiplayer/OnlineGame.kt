package io.github.lwb89dev.circolo.multiplayer

import io.github.lwb89dev.circolo.cards.Card
import io.github.lwb89dev.circolo.cards.CardId
import io.github.lwb89dev.circolo.engine.DeckAuthority
import io.github.lwb89dev.circolo.engine.GameRules
import java.security.SecureRandom
import java.util.Collections
import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

/**
 * A game as a table needs it: its rules, and how its actions, events and observations travel. Events go to every
 * seat: a game's events must only say what everybody at the table may know.
 */
class OnlineGame<S : Any, A : Any, E : Any, O : Any>(
    val rules: GameRules<S, A, E, O>,
    val actionSerializer: KSerializer<A>,
    val eventSerializer: KSerializer<E>,
    val observationSerializer: KSerializer<O>,
    /** Games with implicit turns authorize the action using the authenticated seat and the current actor. */
    val actionsNameSeat: Boolean = true,
)

/** A state as a table shows it, with what led there. */
class TableStep<E, O>(
    /** Which game of the table, from zero. */
    val match: Int,
    /** Actions applied since the start of that game. */
    val seq: Int,
    /** Who made the last action; `null` for a deal, or for the first state. */
    val by: Int?,
    val events: List<E>,
    val observation: O,
    /** The seat that has to move, or `null`. */
    val turn: Int?,
    val over: Boolean,
)

/** Shuffles with a cryptographically secure generator: a seed that could be guessed would give away every hand. */
class SecureDeckAuthority(private val random: SecureRandom = SecureRandom()) : DeckAuthority {
    override fun order(shuffleIndex: Int, deck: List<Card>): List<CardId> =
        deck.map(Card::id).toMutableList().also { Collections.shuffle(it, random) }
}

/** Every action of a player names its seat; the deal does not, so it can never pass for a player's. */
internal fun seatOf(action: JsonElement): Int? = ((action as? JsonObject)?.get("seat") as? JsonPrimitive)?.intOrNull
